package app.lumeplayer.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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

/**
 * 海报图统一走这里：allowHardware(false) 兜底，窗口即使落到软件渲染
 * （realme Android 17 实测）也不会因硬件位图崩溃。
 */
@Composable
fun SafeAsyncImage(url: String, contentDescription: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val request = androidx.compose.runtime.remember(url) {
        ImageRequest.Builder(context).data(url).allowHardware(false).build()
    }
    AsyncImage(request, contentDescription, modifier, contentScale = ContentScale.Crop)
}

@Composable
fun PosterCard(item: MediaItem, imageUrl: String?, isTv: Boolean, fillWidth: Boolean = false,
               requester: FocusRequester? = null,
               sourceLabel: String? = null, onClick: () -> Unit) {
    Column(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(if (isTv) 150.dp else 124.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp)).background(Surface2)
                // requester 只挂在要恢复焦点的那张海报上（从详情返回列表时）
                .then(if (requester != null) Modifier.focusRequester(requester)
                      else Modifier)
                .focusableClickable(onClick)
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
fun SectionTitle(text: String) {
    Text(text, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 8.dp))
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
            .focusableClickable(onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Text(label, fontSize = 16.sp,
            color = if (selected) Accent else TextMain,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) Accent else Surface2)
            .focusableClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(text, color = if (selected) Color.White else TextMain, fontSize = 13.sp)
    }
}

/**
 * 横版剧照卡（继续观看/接下来用）：16:9 图 + 底部进度条，
 * 标题下带年份/评分/未看集数。requester 同 PosterCard，只挂恢复焦点那张。
 */
@Composable
fun WidePosterCard(item: MediaItem, imageUrl: String?, isTv: Boolean,
                   requester: FocusRequester? = null,
                   sourceLabel: String? = null, onClick: () -> Unit) {
    Column(Modifier.width(if (isTv) 300.dp else 240.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp)).background(Surface2)
                .then(if (requester != null) Modifier.focusRequester(requester)
                      else Modifier)
                .focusableClickable(onClick)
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
                isTv: Boolean, fillWidth: Boolean = false, onClick: () -> Unit) {
    Box(
        (if (fillWidth) Modifier.fillMaxWidth()
         else Modifier.width(if (isTv) 230.dp else 180.dp))
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp)).background(Surface2)
            .focusableClickable(onClick)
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
