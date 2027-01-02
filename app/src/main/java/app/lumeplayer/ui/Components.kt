package app.lumeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.CollectionLogic
import app.lumeplayer.data.MediaItem
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.asImageBitmap

/**
 * 海报图统一走这里：allowHardware(false) 兜底，窗口即使落到软件渲染
 * （realme Android 17 实测）也不会因硬件位图崩溃。
 */
@Composable
fun SafeAsyncImage(url: String, contentDescription: String?, modifier: Modifier = Modifier,
                   crossfade: Boolean = true, blurHash: String? = null,
                   placeholderSeed: String? = null) {
    val context = LocalContext.current
    // 海报淡入受「动画增强」开关控制；关时直接显示保流畅。
    // 占位/失败垫 BlurHash 模糊图（服务器给了才有），没给垫按种子
    // 生成的主色渐变：快速滚动不闪白块、加载失败也不塌陷（A10）。
    val enhanced = LocalAnimationEnhanced.current
    val request = androidx.compose.runtime.remember(url, enhanced, crossfade) {
        ImageRequest.Builder(context).data(url).allowHardware(false)
            .crossfade(if (enhanced && crossfade) 300 else 0)
            .build()
    }
    val placeholder = androidx.compose.runtime.remember(
        blurHash, placeholderSeed, url) {
        placeholderPainter(blurHash, placeholderSeed ?: url)
    }
    AsyncImage(request, contentDescription, modifier,
        contentScale = ContentScale.Crop,
        placeholder = placeholder,
        error = placeholder)
}

/** BlurHash 解码小图缓存：滚动回收反复进出不重复解码，限量防内存涨。 */
private val blurHashCache =
    android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(96)

/**
 * 占位画笔：有合法 BlurHash 解码成模糊小图拉满框（与原图同色调），
 * 没有/解码失败用种子主色渐变。两种都不闪白。
 */
private fun placeholderPainter(
    blurHash: String?, seed: String,
): androidx.compose.ui.graphics.painter.Painter {
    if (BlurHashLogic.isValid(blurHash)) {
        val bitmap = blurHashCache.get(blurHash!!) ?: runCatching {
            val size = BlurHashLogic.DECODE_SIZE
            val pixels = BlurHashLogic.decode(blurHash)
                ?: return@runCatching null
            android.graphics.Bitmap.createBitmap(
                pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888)
                .asImageBitmap()
        }.getOrNull()?.also { blurHashCache.put(blurHash, it) }
        if (bitmap != null) return BlurPlaceholderPainter(bitmap)
    }
    val (top, bottom) = BlurHashLogic.placeholderColors(seed)
    return GradientPlaceholderPainter(Color(top), Color(bottom))
}

/** 把 BlurHash 小图拉满绘制区（本来就模糊，拉伸看不出来）。 */
private class BlurPlaceholderPainter(
    private val bitmap: androidx.compose.ui.graphics.ImageBitmap,
) : androidx.compose.ui.graphics.painter.Painter() {
    override val intrinsicSize: androidx.compose.ui.geometry.Size =
        androidx.compose.ui.geometry.Size(
            bitmap.width.toFloat(), bitmap.height.toFloat())

    override fun androidx.compose.ui.graphics.drawscope.DrawScope.onDraw() {
        drawImage(bitmap,
            dstSize = androidx.compose.ui.unit.IntSize(
                size.width.toInt().coerceAtLeast(1),
                size.height.toInt().coerceAtLeast(1)))
    }
}

/** 无 BlurHash 时的主色渐变占位（种子定色，同条目永远同色）。 */
private class GradientPlaceholderPainter(
    private val top: Color, private val bottom: Color,
) : androidx.compose.ui.graphics.painter.Painter() {
    override val intrinsicSize: androidx.compose.ui.geometry.Size =
        androidx.compose.ui.geometry.Size.Unspecified

    override fun androidx.compose.ui.graphics.drawscope.DrawScope.onDraw() {
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(top, bottom)))
    }
}

/**
 * 骨架屏（wei 反馈修复）：此前每个骨架块各自跑一个无限呼吸动画，
 * 几十个动画同时驱动整页重组，明显卡顿；且骨架形状与真实界面
 * 对不上。现在：
 * - 全屏只有一个共享呼吸状态，经 graphicsLayer 在绘制层改透明度，
 *   不触发重组；动画增强关/低性能设备完全静态；
 * - 延迟 250ms 才显示，加载快时直接出内容不闪骨架；
 * - 每种骨架按对应页面真实排版绘制（尺寸/间距/圆角/标题行一致），
 *   内容回来时版式不跳。
 */
enum class SkeletonKind {
    Home, Libraries, PosterGrid, PosterGridHeader, Detail,
    History, Search, MusicGrid, MusicList,
}

private val LocalSkeletonPulse =
    androidx.compose.runtime.compositionLocalOf<
        androidx.compose.runtime.State<Float>?> { null }

@Composable
fun SkeletonBox(modifier: Modifier = Modifier,
                corner: androidx.compose.ui.unit.Dp = 16.dp) {
    val pulse = LocalSkeletonPulse.current
    Box(modifier
        .then(if (pulse != null) Modifier.graphicsLayer {
            // 在绘制层读动画值：不重组、不重排版
            alpha = SkeletonLogic.pulseAlpha(pulse.value)
        } else Modifier)
        .clip(RoundedCornerShape(corner))
        .background(Surface2.copy(alpha = if (pulse != null) 1f else 0.6f)))
}

/** 延迟显示骨架：250ms 内加载完就什么都不画，直接换真实内容。 */
@Composable
fun DelayedSkeleton(kind: SkeletonKind, isTv: Boolean) {
    var show by remember(kind) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(kind) {
        kotlinx.coroutines.delay(SkeletonLogic.DELAY_MS)
        show = true
    }
    if (!show) return
    val enhanced = LocalAnimationEnhanced.current
    if (enhanced) {
        // 全屏唯一呼吸动画（此前每块一个，是卡顿主因）
        val transition = rememberInfiniteTransition(label = "skeletonPulse")
        val phase = transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(1400), RepeatMode.Restart),
            label = "skeletonPhase")
        androidx.compose.runtime.CompositionLocalProvider(
            LocalSkeletonPulse provides phase) {
            SkeletonContent(kind, isTv)
        }
    } else {
        SkeletonContent(kind, isTv)
    }
}

@Composable
private fun SkeletonContent(kind: SkeletonKind, isTv: Boolean) {
    when (kind) {
        SkeletonKind.Home -> HomeSkeleton(isTv)
        SkeletonKind.Libraries -> LibrariesSkeleton(isTv)
        SkeletonKind.PosterGrid -> PosterGridSkeleton(isTv)
        SkeletonKind.PosterGridHeader -> Column(Modifier.fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)) {
            // 与 ItemGridScreen 头部一致：返回 + 标题 + 计数
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.width(56.dp).height(20.dp), 8.dp)
                Spacer(Modifier.width(12.dp))
                SkeletonBox(Modifier.width(120.dp).height(28.dp), 8.dp)
                Spacer(Modifier.width(12.dp))
                SkeletonBox(Modifier.width(64.dp).height(16.dp), 6.dp)
            }
            Spacer(Modifier.height(12.dp))
            PosterGridSkeleton(isTv)
        }
        SkeletonKind.Detail -> DetailSkeleton(isTv)
        SkeletonKind.History -> HistorySkeleton(isTv)
        SkeletonKind.Search -> SearchSkeleton(isTv)
        SkeletonKind.MusicGrid -> MusicGridSkeleton(isTv)
        SkeletonKind.MusicList -> MusicListSkeleton()
    }
}

/** 板块标题骨架：与 SectionTitle 同 padding（上14下8）同字高。 */
@Composable
private fun SectionTitleSkeleton(widthDp: Int = 110) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp,
            top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        SkeletonBox(Modifier.width(widthDp.dp).height(23.dp), 6.dp)
    }
}

/** 海报卡骨架：与 PosterCard 同宽/2:3/圆角16/标题行间距。 */
@Composable
private fun PosterCardSkeleton(width: androidx.compose.ui.unit.Dp?) {
    Column(if (width != null) Modifier.width(width)
           else Modifier.fillMaxWidth()) {
        SkeletonBox(Modifier.fillMaxWidth().aspectRatio(2f / 3f))
        Spacer(Modifier.height(6.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.8f).height(16.dp), 5.dp)
        Spacer(Modifier.height(3.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.5f).height(13.dp), 4.dp)
    }
}

/** 横版卡骨架：与 WidePosterCard 同宽/16:9/标题行。 */
@Composable
private fun WideCardSkeleton(isTv: Boolean) {
    Column(Modifier.width(if (isTv) 300.dp else 240.dp).focusWholeCard()) {
        SkeletonBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Spacer(Modifier.height(6.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.75f).height(16.dp), 5.dp)
        Spacer(Modifier.height(3.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.45f).height(13.dp), 4.dp)
    }
}

/** 首页骨架：标题/轮播/媒体库行/继续观看行/海报行与真实首页一致。 */
@Composable
private fun HomeSkeleton(isTv: Boolean) {
    Column(Modifier.fillMaxSize().clipToBounds()) {
        // 「首页」标题：26sp，start12 top10
        SkeletonBox(Modifier.padding(start = 12.dp, top = 10.dp)
            .width(72.dp).height(31.dp), 8.dp)
        SectionTitleSkeleton(96)
        // 精选轮播：横 padding12，高 TV220/手机210，圆角16 + 指示点
        Column(Modifier.padding(horizontal = 12.dp)) {
            SkeletonBox(Modifier.fillMaxWidth()
                .height(if (isTv) 220.dp else 210.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center) {
                repeat(5) { index ->
                    SkeletonBox(Modifier.padding(horizontal = 3.dp)
                        .width(if (index == 0) 18.dp else 8.dp)
                        .height(8.dp), 4.dp)
                }
            }
        }
        SectionTitleSkeleton(72)
        // 媒体库行：卡宽 TV230/手机180，16:9，间距12，横 padding12
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp)) {
            repeat(if (isTv) 5 else 3) {
                SkeletonBox(Modifier.width(if (isTv) 230.dp else 180.dp)
                    .aspectRatio(16f / 9f))
            }
        }
        SectionTitleSkeleton(96)
        // 继续观看行：横版卡间距14，横 padding12
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 12.dp)) {
            repeat(if (isTv) 4 else 2) { WideCardSkeleton(isTv) }
        }
        SectionTitleSkeleton(96)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 12.dp)) {
            repeat(if (isTv) 7 else 3) {
                PosterCardSkeleton(if (isTv) 150.dp else 124.dp)
            }
        }
    }
}

/** 媒体库页骨架：标题 + Adaptive 网格（与真实列数/间距一致）。 */
@Composable
private fun LibrariesSkeleton(isTv: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp,
            vertical = 10.dp).clipToBounds()) {
        SkeletonBox(Modifier.width(88.dp).height(31.dp), 8.dp)
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize()) {
            val minCell = if (isTv) 220f else 160f
            val columns = SkeletonLogic.columnsForWidth(
                maxWidth.value, minCell, 14f)
            val cellWidth = (maxWidth - 14.dp * (columns - 1)) / columns
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(columns) {
                            SkeletonBox(Modifier.width(cellWidth)
                                .aspectRatio(16f / 9f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 海报网格骨架：与媒体库/查看全部网格一致——格宽随紧凑密度设置、
 * 列数按 Adaptive 计算、横间距10纵间距14、海报卡同尺寸。
 */
@Composable
private fun PosterGridSkeleton(isTv: Boolean) {
    val context = LocalContext.current
    val compact = remember {
        app.lumeplayer.data.PlayerSettings(context).posterCompact }
    val minCell = when {
        isTv && compact -> 140f
        isTv -> 170f
        compact -> 88f
        else -> 104f
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds()) {
        val columns = SkeletonLogic.columnsForWidth(
            maxWidth.value, minCell, 10f)
        val cellWidth = (maxWidth - 10.dp * (columns - 1)) / columns
        val rowHeight = cellWidth.value * 1.5f + 38f
        val rows = (maxHeight.value / (rowHeight + 14f)).toInt()
            .coerceIn(1, 6)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(columns) {
                        Box(Modifier.width(cellWidth)) {
                            PosterCardSkeleton(null)
                        }
                    }
                }
            }
        }
    }
}

/** 详情骨架：背景图/标题/元信息/类型标签/播放按钮/图标行/简介。 */
@Composable
private fun DetailSkeleton(isTv: Boolean) {
    Column(Modifier.fillMaxSize().clipToBounds()) {
        SkeletonBox(Modifier.fillMaxWidth()
            .then(if (isTv) Modifier.height(300.dp)
                  else Modifier.aspectRatio(16f / 9f)), 0.dp)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            SkeletonBox(Modifier.fillMaxWidth(0.6f).height(31.dp), 8.dp)
            Spacer(Modifier.height(6.dp))
            SkeletonBox(Modifier.fillMaxWidth(0.45f).height(17.dp), 5.dp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    SkeletonBox(Modifier.width(64.dp).height(32.dp), 20.dp)
                }
            }
            Spacer(Modifier.height(20.dp))
            SkeletonBox(Modifier.fillMaxWidth().height(52.dp), 26.dp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(5) {
                    SkeletonBox(Modifier.size(44.dp), 22.dp)
                }
            }
            Spacer(Modifier.height(20.dp))
            SkeletonBox(Modifier.width(56.dp).height(21.dp), 6.dp)
            Spacer(Modifier.height(8.dp))
            repeat(3) {
                SkeletonBox(Modifier.fillMaxWidth(
                    if (it == 2) 0.7f else 1f).height(15.dp), 5.dp)
                Spacer(Modifier.height(7.dp))
            }
        }
    }
}

/** 观看记录骨架：日期分组标题 + 横版缩略图卡行（与真实卡一致）。 */
@Composable
private fun HistorySkeleton(isTv: Boolean) {
    Column(Modifier.fillMaxSize().clipToBounds()) {
        SkeletonBox(Modifier.padding(top = 14.dp, bottom = 8.dp)
            .width(56.dp).height(21.dp), 6.dp)
        repeat(4) {
            Row(Modifier.fillMaxWidth()
                .background(Surface1, RoundedCornerShape(16.dp))
                .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.width(if (isTv) 190.dp else 140.dp)
                    .aspectRatio(16f / 9f), 8.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    SkeletonBox(Modifier.fillMaxWidth(0.55f)
                        .height(20.dp), 6.dp)
                    Spacer(Modifier.height(4.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.4f)
                        .height(16.dp), 5.dp)
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.9f)
                        .height(16.dp), 5.dp)
                    Spacer(Modifier.height(2.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.7f)
                        .height(16.dp), 5.dp)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** 搜索结果骨架：分组标题 + chunked 列数（TV6/手机3）海报行。 */
@Composable
private fun SearchSkeleton(isTv: Boolean) {
    val columns = if (isTv) 6 else 3
    Column(Modifier.fillMaxSize().clipToBounds()) {
        SkeletonBox(Modifier.padding(top = 10.dp, bottom = 10.dp)
            .width(120.dp).height(22.dp), 6.dp)
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 14.dp)) {
                repeat(columns) {
                    Box(Modifier.weight(1f)) { PosterCardSkeleton(null) }
                }
            }
        }
    }
}

/** 音乐网格骨架：方形封面卡，Adaptive 180/140、间距14。 */
@Composable
private fun MusicGridSkeleton(isTv: Boolean) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds()) {
        val minCell = if (isTv) 180f else 140f
        val columns = SkeletonLogic.columnsForWidth(
            maxWidth.value, minCell, 14f)
        val cellWidth = (maxWidth - 14.dp * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(columns) {
                        Column(Modifier.width(cellWidth)) {
                            SkeletonBox(Modifier.fillMaxWidth()
                                .aspectRatio(1f))
                            Spacer(Modifier.height(6.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.8f)
                                .height(17.dp), 5.dp)
                            Spacer(Modifier.height(3.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.5f)
                                .height(13.dp), 4.dp)
                        }
                    }
                }
            }
        }
    }
}

/** 歌曲列表骨架：48dp 方封面 + 歌名/副标题行，行间距4。 */
@Composable
private fun MusicListSkeleton() {
    Column(Modifier.fillMaxSize().clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(8) {
            Row(Modifier.fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.size(48.dp), 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SkeletonBox(Modifier.fillMaxWidth(0.5f)
                        .height(18.dp), 5.dp)
                    Spacer(Modifier.height(3.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.35f)
                        .height(15.dp), 4.dp)
                }
                SkeletonBox(Modifier.width(36.dp).height(15.dp), 4.dp)
            }
        }
    }
}

@Composable
fun PosterCard(item: MediaItem, imageUrl: String?, isTv: Boolean, fillWidth: Boolean = false,
               requester: FocusRequester? = null,
               sourceLabel: String? = null,
               onLongClick: (() -> Unit)? = null,
               onFocused: (() -> Unit)? = null, onClick: () -> Unit) {
    Column((if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(if (isTv) 150.dp else 124.dp)).focusWholeCard()) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp)).background(Surface2)
                // requester 只挂在要恢复焦点的那张海报上（从详情返回列表时）
                .then(if (requester != null) Modifier.focusRequester(requester)
                      else Modifier)
                .focusableClickableNoScale(onLongClick, onFocused, onClick = onClick)
        ) {
            if (imageUrl != null) {
                SafeAsyncImage(imageUrl, item.name, Modifier.matchParentSize(),
                    blurHash = item.primaryBlurHash,
                    placeholderSeed = item.serverKey + "|" + item.id)
            } else {
                Text(item.name, color = TextDim, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (item.progressFraction > 0f) {
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    color = Accent, trackColor = Color.Black.copy(alpha = 0.5f),
                )
            }
            SourceBadge(sourceLabel, Modifier.align(Alignment.TopStart))
            item.communityRating?.takeIf { it > 0 }?.let { rating ->
                PosterBadge("★ %.1f".format(rating),
                    Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
            when {
                item.played -> PosterBadge("✓ 已看",
                    Modifier.align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 8.dp))
                (item.unplayedItemCount ?: 0) > 0 -> PosterBadge(
                    // 合集未看数单位是「部」，剧集是「集」
                    if (item.isCollection)
                        "未看 ${item.unplayedItemCount} 部"
                    else "未看 ${item.unplayedItemCount} 集",
                    Modifier.align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 8.dp))
            }
        }
        Text(item.displayTitle, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp))
        // 合集卡副标题显示「合集 · 共 N 部」，普通条目显示年份/评分
        val sub = CollectionLogic.cardSubtitle(item) ?: listOfNotNull(
            item.productionYear?.toString(),
            item.communityRating?.let { "★ %.1f".format(it) },
            item.unplayedItemCount?.takeIf { it > 0 }?.let { "未看 $it 集" },
        ).joinToString("  ")
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
fun SectionTitle(text: String, onViewAll: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp,
            top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = TextMain, fontSize = 19.sp,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (onViewAll != null) {
            // 板块「查看全部」（参照 Infuse/Plex 行尾入口）：TV 可聚焦
            Box(Modifier.clip(RoundedCornerShape(16.dp))
                .focusableClickable(onClick = onViewAll)
                .padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text("查看全部 ›", color = Accent, fontSize = 13.sp)
            }
        }
    }
}

/**
 * 对话框选择条目（音轨/字幕/版本）：TV 遥控器可聚焦，焦点放大描边；
 * selected 是当前选中态（✓ + 高亮底），与焦点态分开显示、互不冒充。
 * requester 只挂在要初始聚焦的那一条上（一般是当前选中项）。
 */
@Composable
fun DialogChoiceRow(label: String, selected: Boolean,
                    requester: FocusRequester? = null, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .background(
                if (selected) Accent.copy(alpha = 0.15f) else Color.Transparent,
                RoundedCornerShape(8.dp))
            .then(if (requester != null) Modifier.focusRequester(requester)
                  else Modifier)
            .focusableClickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Text(label, fontSize = 16.sp,
            color = if (selected) Accent else TextMain,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

/**
 * 页签/筛选 Chip：选中态=强调色填充+白字加粗，焦点态=主文字色
 * 粗边框+放大+阴影，两者一眼分清（真机反馈焦点在「歌曲」却
 * 看着像「艺术家」选中——此前焦点边框与选中填充同为强调色）。
 */
@Composable
fun Chip(text: String, selected: Boolean,
         requester: FocusRequester? = null,
         onFocused: (() -> Unit)? = null, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .scale(if (focused) 1.12f else 1f)
            .then(if (focused) Modifier.shadow(16.dp, RoundedCornerShape(20.dp))
                else Modifier)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Accent else Surface2)
            .then(if (focused) Modifier
                .background(Accent.copy(alpha = 0.18f),
                    RoundedCornerShape(20.dp))
                .border(4.dp, TextMain, RoundedCornerShape(20.dp))
                else Modifier)
            .then(if (requester != null) Modifier.focusRequester(requester)
                else Modifier)
            .onFocusChanged {
                focused = it.isFocused || it.hasFocus
                if (it.isFocused) onFocused?.invoke()
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(text, color = if (selected) Color.White else TextMain,
            fontSize = 13.sp, maxLines = 1, softWrap = false,
            fontWeight = if (selected || focused) FontWeight.Bold
                else FontWeight.Normal)
    }
}

/**
 * 手动刷新 Chip：点击立即变「刷新中…」给可见反馈（此前点了
 * 数据没变化时像点不动，wei 真机反馈），同时强制重拉绕过缓存。
 */
@Composable
fun RefreshChip(onRefresh: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    Chip(if (busy) "刷新中…" else "刷新", selected = busy) {
        if (!busy) {
            busy = true
            onRefresh()
            scope.launch {
                kotlinx.coroutines.delay(900)
                busy = false
            }
        }
    }
}

/**
 * 横版剧照卡（继续观看/接下来用）：16:9 图 + 底部进度条，
 * 标题下带年份/评分/未看集数。requester 同 PosterCard，只挂恢复焦点那张。
 */
@Composable
fun WidePosterCard(item: MediaItem, imageUrl: String?, isTv: Boolean,
                   requester: FocusRequester? = null,
                   sourceLabel: String? = null,
                   onLongClick: (() -> Unit)? = null,
                   onFocused: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(Modifier.width(if (isTv) 300.dp else 240.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp)).background(Surface2)
                .then(if (requester != null) Modifier.focusRequester(requester)
                      else Modifier)
                .focusableClickableNoScale(onLongClick, onFocused, onClick = onClick)
        ) {
            if (imageUrl != null) {
                SafeAsyncImage(imageUrl, item.name, Modifier.matchParentSize(),
                    blurHash = item.backdropBlurHash
                        ?: item.primaryBlurHash,
                    placeholderSeed = item.serverKey + "|" + item.id)
            } else {
                Text(item.name, color = TextDim, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (item.progressFraction > 0f) {
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    color = Accent, trackColor = Color.Black.copy(alpha = 0.5f),
                )
            }
            SourceBadge(sourceLabel, Modifier.align(Alignment.TopStart))
            val remainMin = ((item.runTimeTicks ?: 0) -
                item.playbackPositionTicks) / 600_000_000L
            if (item.progressFraction > 0f && remainMin > 0) {
                PosterBadge("还剩 $remainMin 分钟",
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 8.dp))
            }
        }
        Text(item.displayTitle, color = TextMain, fontSize = 13.sp,
            fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp))
        val sub = listOfNotNull(item.productionYear?.toString(),
            item.communityRating?.let { "★ %.1f".format(it) },
            item.unplayedItemCount?.takeIf { it > 0 }?.let { "未看 $it 集" },
        ).joinToString("  ")
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/**
 * 媒体库入口卡：服务器封面图（16:9）+ 底部名称/类型/未看数叠字；
 * 服务器没给该库设封面时显示首字占位，不再是纯文字卡。
 * 整卡可聚焦，TV 遥控器可达；fillWidth 时撑满网格格子。
 */
@Composable
fun LibraryCard(name: String, subLabel: String?, imageUrl: String?,
                isTv: Boolean, fillWidth: Boolean = false,
                blurHash: String? = null,
                requester: FocusRequester? = null,
                onLongClick: (() -> Unit)? = null,
                onFocused: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(
        (if (fillWidth) Modifier.fillMaxWidth()
         else Modifier.width(if (isTv) 230.dp else 180.dp))
            .focusWholeCard()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp)).background(Surface2)
            .then(if (requester != null) Modifier.focusRequester(requester)
                else Modifier)
            .focusableClickableNoScale(onLongClick, onFocused, onClick = onClick)
    ) {
        // 占位首字垫底：无封面或封面加载失败时都不至于一片空白
        Text(name.take(1), color = TextDim, fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center))
        if (imageUrl != null) {
            SafeAsyncImage(imageUrl, name, Modifier.matchParentSize(),
                blurHash = blurHash, placeholderSeed = name)
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(name, color = Color.White, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (!subLabel.isNullOrBlank()) {
                Text(subLabel, color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 聚合模式的服务器来源角标（左上角小标签）；单服务器时传 null 不显示。 */
@Composable
fun SourceBadge(label: String?, modifier: Modifier = Modifier) {
    if (label.isNullOrBlank()) return
    Box(modifier.padding(6.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(Color.Black.copy(alpha = 0.65f))
        .padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/**
 * 设置页输入项：手机直接输入；TV 上先是按钮行（显示当前值），
 * 焦点移动不弹输入法，按确认才弹对话框编辑（真机反馈设置页
 * 方向键经过输入框自动弹键盘、很容易误触发）。只用于设置页。
 */
@Composable
fun SettingsEditField(label: String, value: String, isTv: Boolean,
                      isPassword: Boolean = false,
                      requester: FocusRequester? = null,
                      onValueChange: (String) -> Unit) {
    if (!isTv) {
        androidx.compose.material3.OutlinedTextField(
            value, onValueChange, label = { Text(label) },
            singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
            visualTransformation = if (isPassword)
                androidx.compose.ui.text.input.PasswordVisualTransformation()
            else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth()
                .then(if (requester != null)
                    Modifier.focusRequester(requester) else Modifier))
        return
    }
    var editing by remember { mutableStateOf(false) }
    // 弹窗关闭后焦点回本行（TV 不丢焦点到导航）；外部 requester 优先
    val ownFocus = remember { FocusRequester() }
    val rowFocus = requester ?: ownFocus
    var wasEditing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(editing) {
        if (editing) wasEditing = true
        else if (wasEditing) {
            wasEditing = false
            kotlinx.coroutines.delay(60)
            runCatching { rowFocus.requestFocus() }
        }
    }
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Surface2)
            .focusRequester(rowFocus)
            .focusableClickable { editing = true }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column {
            Text(label, color = TextDim, fontSize = 12.sp)
            Text(
                when {
                    value.isEmpty() -> "未填写，按确认键输入"
                    isPassword -> "••••••••"
                    else -> value
                },
                color = if (value.isEmpty()) TextDim else TextMain,
                fontSize = 15.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
    if (editing) {
        var draft by remember { mutableStateOf(value) }
        val fieldFocus = remember { FocusRequester() }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(80)
            runCatching { fieldFocus.requestFocus() }
        }
        GlassAlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(label) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    draft, { draft = it }, singleLine = true,
                    colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                    visualTransformation = if (isPassword)
                        androidx.compose.ui.text.input
                            .PasswordVisualTransformation()
                    else androidx.compose.ui.text.input
                        .VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth()
                        .focusRequester(fieldFocus))
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    modifier = Modifier.tvFocusHighlight(),
                    onClick = { onValueChange(draft); editing = false }) {
                    Text("确定")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    modifier = Modifier.tvFocusHighlight(),
                    onClick = { editing = false }) {
                    Text("取消")
                }
            })
    }
}

/** 海报角标（评分/已看/未看集数）：扫一眼不用进详情。 */
@Composable
fun PosterBadge(text: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(8.dp))
        .background(Color.Black.copy(alpha = 0.65f))
        .padding(horizontal = 7.dp, vertical = 3.dp)) {
        Text(text, color = Color.White, fontSize = 11.sp,
            fontWeight = FontWeight.Bold)
    }
}

/** 简介展开/收起：长简介默认 4 行，点按切换（TV 可聚焦确认）。 */
@Composable
fun ExpandableOverview(text: String) {
    var expanded by remember(text) { mutableStateOf(false) }
    // 文字留圆角内边距：可点击容器的 16dp 圆角裁剪会切掉
    // 左下角「展」字（wei 真机反馈）
    Column(Modifier.focusableClickable { expanded = !expanded }
        .padding(horizontal = 6.dp, vertical = 6.dp)) {
        Text(text, color = TextDim, fontSize = 15.sp, lineHeight = 22.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis)
        if (text.length > 120) {
            Text(if (expanded) "收起" else "展开全文", color = Accent,
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * 详情页取色氛围：用 Coil 解码 64px 小图采样主导色（不重复下载
 * 大图、走同一缓存），按当前主题明暗调整后返回渐变色；
 * 关闭开关/无图/取色失败返回 null，界面保持默认底色。
 * 低性能盒子开销只有一次小图采样，不逐帧计算。
 */
@androidx.compose.runtime.Composable
fun rememberAmbienceColor(imageUrl: String?): Color? {
    val context = LocalContext.current
    val enabled = androidx.compose.runtime.remember {
        app.lumeplayer.data.PlayerSettings(context).detailAmbience
    }
    var color by androidx.compose.runtime.remember(imageUrl, enabled) {
        mutableStateOf<Color?>(null)
    }
    // 暗色主题氛围压暗、亮色提亮：以背景明度判断当前主题
    val dark = (Bg.red + Bg.green + Bg.blue) / 3f < 0.5f
    androidx.compose.runtime.LaunchedEffect(imageUrl, enabled, dark) {
        if (!enabled || imageUrl == null) { color = null; return@LaunchedEffect }
        val argb = kotlinx.coroutines.withContext(
            kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val loader = coil.ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(imageUrl).size(64, 36)
                    .allowHardware(false).build()
                val drawable = loader.execute(request).drawable
                val bitmap = (drawable as?
                    android.graphics.drawable.BitmapDrawable)?.bitmap
                    ?: return@runCatching null
                val scaled = if (bitmap.width > 64 || bitmap.height > 36)
                    android.graphics.Bitmap.createScaledBitmap(
                        bitmap, 64, 36, true) else bitmap
                val pixels = IntArray(scaled.width * scaled.height)
                scaled.getPixels(pixels, 0, scaled.width,
                    0, 0, scaled.width, scaled.height)
                app.lumeplayer.data.DominantColorLogic.fromPixels(pixels)
            }.getOrNull()
        }
        color = argb?.let {
            Color(app.lumeplayer.data.DominantColorLogic
                .ambienceArgb(it, dark))
        }
    }
    return color
}

/** 详情页氛围渐变背景：顶部氛围色向下渐隐到页面底色。 */
@androidx.compose.runtime.Composable
fun Modifier.ambienceBackground(color: Color?): Modifier =
    if (color == null) this.background(Bg)
    else this.background(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(color, Bg),
            startY = 0f, endY = 900f))
