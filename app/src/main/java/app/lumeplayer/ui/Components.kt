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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.MediaItem
import coil.compose.AsyncImage

@Composable
fun PosterCard(item: MediaItem, imageUrl: String?, isTv: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(if (isTv) 150.dp else 116.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp)).background(Surface2)
                .focusableClickable(onClick)
        ) {
            if (imageUrl != null) {
                AsyncImage(imageUrl, item.name, Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop)
            } else {
                Text(item.name, color = TextDim, fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center).padding(8.dp),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (item.playbackPositionTicks > 0 && (item.runTimeTicks ?: 0) > 0) {
                LinearProgressIndicator(
                    progress = { (item.playbackPositionTicks.toFloat() / item.runTimeTicks!!).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    color = Accent, trackColor = Color.Black.copy(alpha = 0.5f),
                )
            }
        }
        Text(item.displayTitle, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val sub = listOfNotNull(item.productionYear?.toString(),
            item.communityRating?.let { "★ %.1f".format(it) }).joinToString("  ")
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 10.dp))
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
