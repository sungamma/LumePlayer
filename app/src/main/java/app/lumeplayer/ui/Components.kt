package app.lumeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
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
import app.lumeplayer.data.MediaItem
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
import androidx.compose.ui.graphics.painter.ColorPainter

/**
 * 海报图统一走这里：allowHardware(false) 兜底，窗口即使落到软件渲染
 * （realme Android 17 实测）也不会因硬件位图崩溃。
 */
@Composable
fun SafeAsyncImage(url: String, contentDescription: String?, modifier: Modifier = Modifier,
                   crossfade: Boolean = true) {
    val context = LocalContext.current
    // 海报淡入受「动画增强」开关控制；关时直接显示保流畅。
    // 占位/失败都垫 Surface2 色块，不闪白、不塌陷。
    val enhanced = LocalAnimationEnhanced.current
    val request = androidx.compose.runtime.remember(url, enhanced, crossfade) {
        ImageRequest.Builder(context).data(url).allowHardware(false)
            .crossfade(if (enhanced && crossfade) 300 else 0)
            .build()
    }
    AsyncImage(request, contentDescription, modifier,
        contentScale = ContentScale.Crop,
        placeholder = ColorPainter(Surface2),
        error = ColorPainter(Surface2))
}

/**
 * 骨架屏占位块：动画增强开时呼吸微光，关时静态灰块。
 * 整页加载用它代替转圈，版式先占住、海报回来不跳动。
 */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier) {
    val enhanced = LocalAnimationEnhanced.current
    val alpha = if (enhanced) {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val a by transition.animateFloat(
            initialValue = 0.45f, targetValue = 0.9f,
            animationSpec = infiniteRepeatable(
                tween(700), RepeatMode.Reverse),
            label = "skeletonAlpha")
        a
    } else 0.7f
    Box(modifier.alpha(alpha)
        .clip(RoundedCornerShape(16.dp)).background(Surface2))
}

/** 海报墙骨架：标题条 + 一排海报形状占位，整页加载时显示。 */
@Composable
fun PosterWallSkeleton(isTv: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(18.dp))
        SkeletonBox(Modifier.width(140.dp).height(22.dp))
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(if (isTv) 6 else 3) {
                Column(Modifier.width(if (isTv) 150.dp else 124.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.8f).height(14.dp))
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.5f).height(11.dp))
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        SkeletonBox(Modifier.width(110.dp).height(22.dp))
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(if (isTv) 4 else 2) {
                Column(Modifier.width(if (isTv) 300.dp else 240.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.7f).height(14.dp))
                }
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
    Column(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(if (isTv) 150.dp else 124.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp)).background(Surface2)
                // requester 只挂在要恢复焦点的那张海报上（从详情返回列表时）
                .then(if (requester != null) Modifier.focusRequester(requester)
                      else Modifier)
                .focusableClickable(onLongClick, onFocused, onClick)
        ) {
            if (imageUrl != null) {
                SafeAsyncImage(imageUrl, item.name, Modifier.matchParentSize())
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
                    "未看 ${item.unplayedItemCount} 集",
                    Modifier.align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 8.dp))
            }
        }
        Text(item.displayTitle, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val sub = listOfNotNull(item.productionYear?.toString(),
            item.communityRating?.let { "★ %.1f".format(it) },
            item.unplayedItemCount?.takeIf { it > 0 }?.let { "未看 $it 集" },
        ).joinToString("  ")
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp)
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
            .scale(if (focused) 1.1f else 1f)
            .then(if (focused) Modifier.shadow(10.dp, RoundedCornerShape(20.dp))
                else Modifier)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Accent else Surface2)
            .then(if (focused) Modifier.border(
                3.dp, TextMain, RoundedCornerShape(20.dp)) else Modifier)
            .then(if (requester != null) Modifier.focusRequester(requester)
                else Modifier)
            .onFocusChanged {
                focused = it.isFocused || it.hasFocus
                if (it.isFocused) onFocused?.invoke()
            }
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(text, color = if (selected) Color.White else TextMain,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Bold
                else FontWeight.Normal)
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
                .focusableClickable(onLongClick, onFocused, onClick)
        ) {
            if (imageUrl != null) {
                SafeAsyncImage(imageUrl, item.name, Modifier.matchParentSize())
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
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val sub = listOfNotNull(item.productionYear?.toString(),
            item.communityRating?.let { "★ %.1f".format(it) },
            item.unplayedItemCount?.takeIf { it > 0 }?.let { "未看 $it 集" },
        ).joinToString("  ")
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp)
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
                requester: FocusRequester? = null,
                onLongClick: (() -> Unit)? = null,
                onFocused: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(
        (if (fillWidth) Modifier.fillMaxWidth()
         else Modifier.width(if (isTv) 230.dp else 180.dp))
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp)).background(Surface2)
            .then(if (requester != null) Modifier.focusRequester(requester)
                else Modifier)
            .focusableClickable(onLongClick, onFocused, onClick)
    ) {
        // 占位首字垫底：无封面或封面加载失败时都不至于一片空白
        Text(name.take(1), color = TextDim, fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center))
        if (imageUrl != null) {
            SafeAsyncImage(imageUrl, name, Modifier.matchParentSize())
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
            singleLine = true, colors = lumeTextFieldColors(),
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
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(label) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    draft, { draft = it }, singleLine = true,
                    colors = lumeTextFieldColors(),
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
        .padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(text, color = Color.White, fontSize = 11.sp,
            fontWeight = FontWeight.Bold)
    }
}

/** 简介展开/收起：长简介默认 4 行，点按切换（TV 可聚焦确认）。 */
@Composable
fun ExpandableOverview(text: String) {
    var expanded by remember(text) { mutableStateOf(false) }
    Column(Modifier.focusableClickable { expanded = !expanded }) {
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
