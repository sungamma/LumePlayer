package app.lumeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.AggregateLogic
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.LibraryView
import app.lumeplayer.data.LyricLine
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MusicLogic
import app.lumeplayer.data.MusicTab
import app.lumeplayer.data.RepeatMode
import app.lumeplayer.player.MusicPlayer
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 各服务器连接表（聚合队列跨服播放/上报用）。 */
private fun ServerHub.apiMap(): Map<String, EmbyApi> =
    visibleAccounts.associate { it.key to apiFor(it.key) }

/**
 * 音乐页：聚合模式汇总勾选服务器的全部音乐库（专辑/艺术家/歌曲/歌单
 * 四页签），单服务器模式只看当前一台；条目带来源标识，TV 遥控器可聚焦。
 */
@Composable
fun MusicScreen(hub: ServerHub, isTv: Boolean,
                onCollection: (MediaItem) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(MusicTab.Albums) }
    var items by remember { mutableStateOf<List<MediaItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMusicLibrary by remember { mutableStateOf<Boolean?>(null) }

    suspend fun loadPage(targetPage: Int): Pair<List<MediaItem>, Boolean> {
        // 先找各服务器的音乐库，再逐库拉本页，交错合并
        val perAccount = coroutineScope {
            hub.visibleAccounts.map { account ->
                async {
                    val api = hub.apiFor(account.key)
                    val libs = runCatching { api.libraries() }
                        .getOrDefault(emptyList())
                        .filter { MusicLogic.isMusicLibrary(it.collectionType) }
                    account to libs
                }
            }.map { it.await() }
        }
        hasMusicLibrary = perAccount.any { it.second.isNotEmpty() }
        val lists = coroutineScope {
            perAccount.flatMap { (account, libs) ->
                libs.map { lib ->
                    async {
                        runCatching {
                            hub.apiFor(account.key).musicItems(
                                lib.id, tab, targetPage * MUSIC_PAGE_SIZE,
                                MUSIC_PAGE_SIZE).items
                        }.getOrDefault(emptyList())
                    }
                }
            }.map { it.await() }
        }
        val merged = MusicLogic.dedupeItems(AggregateLogic.mergeItems(lists))
        return merged to lists.any { it.size >= MUSIC_PAGE_SIZE }
    }

    LaunchedEffect(tab, reload, hub) {
        error = null
        items = null
        page = 0
        runCatching { loadPage(0) }
            .onSuccess { (loaded, more) -> items = loaded; hasMore = more }
            .onFailure { error = friendlyError(it); items = emptyList() }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text("音乐", color = TextMain, fontSize = 26.sp,
            fontWeight = FontWeight.Bold)
        if (hub.isAggregating) {
            Text("聚合 ${hub.visibleAccounts.size} 个服务器的音乐",
                color = TextDim, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MusicTab.entries.forEach { entry ->
                Chip(entry.label, selected = tab == entry) {
                    if (tab != entry) { items = null; tab = entry }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            error != null -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(error!!, color = TextDim, fontSize = 15.sp)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { reload++ }) { Text("重试") }
            }
            items == null -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent)
            }
            hasMusicLibrary == false -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) {
                Text("服务器上还没有音乐库，在 Emby/Jellyfin 里添加音乐库后回来看看",
                    color = TextDim, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 24.dp))
            }
            items!!.isEmpty() -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) {
                Text("这个分类下还没有内容", color = TextDim, fontSize = 15.sp)
            }
            tab == MusicTab.Songs -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(items!!,
                    key = { index, it -> "$index|" + it.serverKey + "|" + it.id }) { index, track ->
                    TrackRow(hub, track, isTv,
                        playing = MusicPlayer.current?.let {
                            it.serverKey == track.serverKey && it.id == track.id
                        } == true) {
                        MusicPlayer.play(context, items!!, index, hub.apiMap())
                    }
                }
                if (hasMore) item {
                    LoadMoreButton(loadingMore) {
                        loadingMore = true
                        // 协程在 LaunchedEffect 外手动触发：用 reload 机制不便，
                        // 这里直接在组合作用域外启动
                        scope.launch {
                            runCatching { loadPage(page + 1) }
                                .onSuccess { (loaded, more) ->
                                    items = MusicLogic.dedupeItems(AggregateLogic.mergeItems(
                                        listOf(items!!, loaded)))
                                    page += 1
                                    hasMore = more
                                }
                            loadingMore = false
                        }
                    }
                }
            }
            else -> LazyVerticalGrid(
                GridCells.Adaptive(if (isTv) 180.dp else 140.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                gridItems(items!!.withIndex().toList(),
                    key = { (index, it) -> "$index|" + it.serverKey + "|" + it.id }) { (_, item) ->
                    MusicCard(hub, item, isTv) { onCollection(item) }
                }
                if (hasMore) item {
                    LoadMoreButton(loadingMore) {
                        loadingMore = true
                        scope.launch {
                            runCatching { loadPage(page + 1) }
                                .onSuccess { (loaded, more) ->
                                    items = MusicLogic.dedupeItems(AggregateLogic.mergeItems(
                                        listOf(items!!, loaded)))
                                    page += 1
                                    hasMore = more
                                }
                            loadingMore = false
                        }
                    }
                }
            }
        }
    }
}

private const val MUSIC_PAGE_SIZE = 200

@Composable
private fun LoadMoreButton(loading: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp),
        contentAlignment = Alignment.Center) {
        if (loading) CircularProgressIndicator(color = Accent)
        else TextButton(onClick = onClick) { Text("加载更多", color = Accent) }
    }
}

/** 专辑/艺术家/歌单卡片：方形封面 + 名称 + 副标题 + 来源标识。 */
@Composable
private fun MusicCard(hub: ServerHub, item: MediaItem, isTv: Boolean,
                      onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp)).background(Surface2)
            .focusableClickable(onClick)) {
            val url = hub.apiFor(item).imageUrl(item, "Primary", 400)
            if (url != null && item.primaryImageTag != null) {
                SafeAsyncImage(url, item.name, Modifier.matchParentSize())
            } else {
                Icon(musicIcon(item.type), item.name, tint = TextDim,
                    modifier = Modifier.align(Alignment.Center).size(48.dp))
            }
            SourceBadge(hub.sourceLabel(item), Modifier.align(Alignment.TopStart))
        }
        Text(item.name, color = TextMain, fontSize = 14.sp,
            fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp))
        val sub = MusicLogic.collectionSubtitle(item)
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun musicIcon(type: String): ImageVector = when (type) {
    "MusicAlbum" -> Icons.Filled.Album
    "MusicArtist" -> Icons.Filled.Person
    "Playlist" -> Icons.Filled.PlaylistPlay
    else -> Icons.Filled.MusicNote
}

/** 歌曲行：封面小图 + 歌名/艺术家·专辑 + 时长，当前播放高亮。 */
@Composable
fun TrackRow(hub: ServerHub, track: MediaItem, isTv: Boolean,
             playing: Boolean = false, indexLabel: String? = null,
             onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth()
        .background(if (playing) Accent.copy(alpha = 0.14f) else Color.Transparent,
            RoundedCornerShape(12.dp))
        .focusableClickable(onClick)
        .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (indexLabel != null) {
            Text(indexLabel, color = if (playing) Accent else TextDim,
                fontSize = 13.sp, modifier = Modifier.width(32.dp))
        }
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
            .background(Surface2)) {
            val url = hub.apiFor(track).imageUrl(track, "Primary", 200)
            if (url != null && track.primaryImageTag != null) {
                SafeAsyncImage(url, track.name, Modifier.matchParentSize())
            } else {
                Icon(Icons.Filled.MusicNote, track.name, tint = TextDim,
                    modifier = Modifier.align(Alignment.Center).size(22.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.name, color = if (playing) Accent else TextMain,
                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                MusicLogic.trackSubtitle(track).ifBlank { null },
                hub.sourceLabel(track),
            ).joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (playing) {
            Icon(if (MusicPlayer.isPlaying) Icons.Filled.Pause
                else Icons.Filled.PlayArrow, "正在播放", tint = Accent,
                modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(MusicLogic.formatDuration(track.runTimeTicks),
            color = TextDim, fontSize = 12.sp)
    }
}

/**
 * 专辑/歌单/艺术家详情：封面头图 + 播放全部/随机播放 + 曲目列表；
 * 艺术家额外展示专辑墙（点专辑进专辑详情）与歌曲列表。
 */
@Composable
fun MusicCollectionScreen(hub: ServerHub, item: MediaItem, isTv: Boolean,
                          onCollection: (MediaItem) -> Unit,
                          onBack: () -> Unit) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<MediaItem>?>(null) }
    var albums by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(item.id, item.serverKey, reload) {
        error = null
        tracks = null
        runCatching {
            val api = hub.apiFor(item)
            when (item.type) {
                "MusicAlbum" -> api.albumTracks(item.id)
                "Playlist" -> api.playlistTracks(item.id)
                "MusicArtist" -> {
                    albums = MusicLogic.dedupeItems(
                        runCatching { api.artistAlbums(item.id) }
                            .getOrDefault(emptyList()))
                    MusicLogic.dedupeItems(api.artistTracks(item.id))
                }
                else -> emptyList()
            }
        }.onSuccess { tracks = it }
            .onFailure { error = friendlyError(it); tracks = emptyList() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ 返回", color = Accent) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (isTv) 160.dp else 120.dp)
                .clip(RoundedCornerShape(16.dp)).background(Surface2)) {
                val url = hub.apiFor(item).imageUrl(item, "Primary", 600)
                if (url != null && item.primaryImageTag != null) {
                    SafeAsyncImage(url, item.name, Modifier.matchParentSize())
                } else {
                    Icon(musicIcon(item.type), item.name, tint = TextDim,
                        modifier = Modifier.align(Alignment.Center).size(56.dp))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, color = TextMain,
                    fontSize = if (isTv) 30.sp else 24.sp,
                    fontWeight = FontWeight.Bold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    MusicLogic.collectionSubtitle(item).ifBlank { null },
                    hub.sourceLabel(item),
                ).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 14.sp)
                if (!item.overview.isNullOrBlank()) {
                    Text(item.overview, color = TextDim, fontSize = 13.sp,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = {
                        tracks?.takeIf { it.isNotEmpty() }?.let {
                            MusicPlayer.play(context, it, 0, hub.apiMap())
                        }
                    }, enabled = !tracks.isNullOrEmpty()) {
                        Icon(Icons.Filled.PlayArrow, "播放全部")
                        Text("播放全部")
                    }
                    TextButton(onClick = {
                        tracks?.takeIf { it.isNotEmpty() }?.let {
                            MusicPlayer.play(context, it,
                                kotlin.random.Random.nextInt(it.size),
                                hub.apiMap(), shuffleFirst = true)
                        }
                    }, enabled = !tracks.isNullOrEmpty()) {
                        Icon(Icons.Filled.Shuffle, "随机播放", tint = Accent)
                        Text("随机播放", color = Accent)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        when {
            error != null -> Column(Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(error!!, color = TextDim, fontSize = 15.sp)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { reload++ }) { Text("重试") }
            }
            tracks == null -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent)
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (albums.isNotEmpty()) {
                    item { SectionTitle("专辑") }
                    // 专辑墙不用 Lazy 网格嵌套 Lazy 列表（嵌套滚动测量
                    // 易崩、重复专辑 key 冲突也崩）：按行分块普通布局，
                    // 外层列表统一滚动，TV 焦点顺序自然。
                    val columns = if (isTv) 5 else 3
                    items(MusicLogic.dedupeItems(albums).chunked(columns)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(bottom = 14.dp)) {
                            row.forEach { album ->
                                Box(Modifier.weight(1f)) {
                                    MusicCard(hub, album, isTv) {
                                        onCollection(album)
                                    }
                                }
                            }
                            repeat(columns - row.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    item { SectionTitle("歌曲") }
                }
                if (tracks!!.isEmpty()) {
                    item {
                        Text("这里还没有歌曲", color = TextDim, fontSize = 15.sp,
                            modifier = Modifier.padding(16.dp))
                    }
                }
                itemsIndexed(tracks!!,
                    key = { index, it -> "$index|" + it.serverKey + "|" + it.id }) { index, track ->
                    TrackRow(hub, track, isTv,
                        playing = MusicPlayer.current?.let {
                            it.serverKey == track.serverKey && it.id == track.id
                        } == true,
                        indexLabel = (track.indexNumber ?: index + 1).toString()) {
                        MusicPlayer.play(context, tracks!!, index, hub.apiMap())
                    }
                }
            }
        }
    }
}

/**
 * 音乐播放页：大封面、歌名/艺术家、进度拖动、上一首/播放暂停/下一首、
 * 随机/循环、歌词（服务器提供时，带时间轴高亮滚动）、播放队列。
 * TV 遥控器全部控件可聚焦。
 */
@Composable
fun MusicPlayerScreen(hub: ServerHub, isTv: Boolean, onBack: () -> Unit) {
    val track = MusicPlayer.current
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsLoadedFor by remember { mutableStateOf("") }

    LaunchedEffect(track?.serverKey, track?.id) {
        lyrics = emptyList()
        lyricsLoadedFor = ""
        if (track != null) {
            lyrics = runCatching { hub.apiFor(track).lyrics(track.id) }
                .getOrDefault(emptyList())
            lyricsLoadedFor = track.serverKey + "|" + track.id
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            positionMs = MusicPlayer.positionMs
            durationMs = MusicPlayer.durationMs
            MusicPlayer.tickReport()
            delay(500)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ 返回", color = Accent) }
            Spacer(Modifier.weight(1f))
            if (lyrics.isNotEmpty()) {
                Chip("歌词", selected = showLyrics) { showLyrics = !showLyrics }
            }
        }
        if (track == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("还没有在播放的歌曲，去音乐页选一首吧",
                    color = TextDim, fontSize = 15.sp)
            }
            return@Column
        }
        if (showLyrics && lyrics.isNotEmpty()) {
            LyricsView(lyrics, positionMs * 10_000,
                Modifier.weight(1f).fillMaxWidth())
        } else {
            Box(Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (isTv) 360.dp else 280.dp)
                    .clip(RoundedCornerShape(20.dp)).background(Surface2)) {
                    val url = hub.apiFor(track).imageUrl(track, "Primary", 800)
                    if (url != null && track.primaryImageTag != null) {
                        SafeAsyncImage(url, track.name, Modifier.matchParentSize())
                    } else {
                        Icon(Icons.Filled.MusicNote, track.name, tint = TextDim,
                            modifier = Modifier.align(Alignment.Center).size(96.dp))
                    }
                }
            }
        }
        Text(track.name, color = TextMain, fontSize = 22.sp,
            fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        val sub = listOfNotNull(
            MusicLogic.trackSubtitle(track).ifBlank { null },
            hub.sourceLabel(track),
        ).joinToString(" · ")
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        MusicPlayer.error?.let {
            Text(it, color = Color(0xFFFF8A80), fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp))
        }
        val fraction = scrubbing ?: if (durationMs > 0)
            (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        Slider(
            value = fraction,
            onValueChange = { scrubbing = it },
            onValueChangeFinished = {
                scrubbing?.let {
                    if (durationMs > 0) MusicPlayer.seekTo(
                        (it * durationMs).toLong())
                }
                scrubbing = null
            },
            colors = SliderDefaults.colors(
                thumbColor = Accent, activeTrackColor = Accent,
                inactiveTrackColor = Surface2),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(MusicLogic.formatMs(
                scrubbing?.let { (it * durationMs).toLong() } ?: positionMs),
                color = TextDim, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            if (MusicPlayer.isBuffering) {
                Text("缓冲中…", color = TextDim, fontSize = 12.sp)
                Spacer(Modifier.width(12.dp))
            }
            Text(MusicLogic.formatMs(durationMs),
                color = TextDim, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            ControlButton(Icons.Filled.Shuffle, "随机",
                active = MusicPlayer.shuffle) { MusicPlayer.toggleShuffle() }
            ControlButton(Icons.Filled.SkipPrevious, "上一首") {
                MusicPlayer.previous()
            }
            Box(Modifier.size(72.dp)
                .background(Accent, RoundedCornerShape(36.dp))
                .focusableClickable { MusicPlayer.togglePlayPause() },
                contentAlignment = Alignment.Center) {
                if (MusicPlayer.isBuffering && !MusicPlayer.isPlaying) {
                    CircularProgressIndicator(color = Color.White,
                        modifier = Modifier.size(32.dp))
                } else {
                    Icon(if (MusicPlayer.isPlaying) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        if (MusicPlayer.isPlaying) "暂停" else "播放",
                        tint = Color.White, modifier = Modifier.size(40.dp))
                }
            }
            ControlButton(Icons.Filled.SkipNext, "下一首") { MusicPlayer.next() }
            ControlButton(
                if (MusicPlayer.repeat == RepeatMode.One)
                    Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                MusicPlayer.repeat.label,
                active = MusicPlayer.repeat != RepeatMode.Off) {
                MusicPlayer.cycleRepeat()
            }
        }
        Text("播放队列 · ${MusicPlayer.currentIndex + 1}/${MusicPlayer.queue.size}" +
            " · ${MusicPlayer.repeat.label}" +
            if (MusicPlayer.shuffle) " · 随机" else "",
            color = TextDim, fontSize = 12.sp)
        LazyColumn(Modifier.height(if (isTv) 180.dp else 150.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            itemsIndexed(MusicPlayer.queue,
                key = { i, it -> "$i|" + it.serverKey + "|" + it.id }) { index, item ->
                TrackRow(hub, item, isTv,
                    playing = index == MusicPlayer.currentIndex,
                    indexLabel = (index + 1).toString()) {
                    MusicPlayer.playIndex(index)
                }
            }
        }
    }
}

@Composable
private fun ControlButton(icon: ImageVector, label: String,
                          active: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.size(52.dp)
        .background(if (active) Accent.copy(alpha = 0.16f)
            else Color.Transparent, RoundedCornerShape(26.dp))
        .focusableClickable(onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (active) Accent else TextMain,
            modifier = Modifier.size(28.dp))
    }
}

/** 歌词视图：带时间轴时高亮当前行并自动滚动；纯文本静态展示。 */
@Composable
private fun LyricsView(lines: List<LyricLine>, positionTicks: Long,
                       modifier: Modifier = Modifier) {
    val current = MusicLogic.currentLyricIndex(lines, positionTicks)
    val state = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) {
            state.animateScrollToItem(
                (current - 2).coerceAtLeast(0))
        }
    }
    LazyColumn(state = state, modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(lines) { index, line ->
            Text(line.text,
                color = if (index == current) Accent else TextDim,
                fontSize = if (index == current) 19.sp else 16.sp,
                fontWeight = if (index == current) FontWeight.Bold
                    else FontWeight.Normal,
                modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

/**
 * 迷你播放条：音乐在播时常驻导航上方，点开进播放页，
 * 可暂停/下一首/关闭；切到视频播放前由导航层停掉音乐。
 */
@Composable
fun MusicMiniBar(hub: ServerHub, onOpen: () -> Unit) {
    val track = MusicPlayer.current ?: return
    Row(Modifier.fillMaxWidth().background(Surface1)
        .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).focusableClickable(onOpen),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                .background(Surface2)) {
                val url = hub.apiFor(track).imageUrl(track, "Primary", 200)
                if (url != null && track.primaryImageTag != null) {
                    SafeAsyncImage(url, track.name, Modifier.matchParentSize())
                } else {
                    Icon(Icons.Filled.MusicNote, track.name, tint = TextDim,
                        modifier = Modifier.align(Alignment.Center).size(20.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(track.name, color = TextMain, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = MusicLogic.trackSubtitle(track)
                if (sub.isNotBlank()) Text(sub, color = TextDim,
                    fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        ControlButton(if (MusicPlayer.isPlaying) Icons.Filled.Pause
            else Icons.Filled.PlayArrow,
            if (MusicPlayer.isPlaying) "暂停" else "播放") {
            MusicPlayer.togglePlayPause()
        }
        ControlButton(Icons.Filled.SkipNext, "下一首") { MusicPlayer.next() }
        ControlButton(Icons.Filled.Close, "停止音乐") {
            MusicPlayer.stopAndClear()
        }
    }
}
