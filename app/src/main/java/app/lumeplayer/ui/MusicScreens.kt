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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
 * 音乐页签记忆：进艺术家/专辑详情后音乐页组合被销毁，普通
 * remember 返回时重置为专辑（wei 反馈从艺术家返回跑到专辑）。
 * 进程内记住上次页签，返回落回原页签列表。
 */
private object MusicTabMemory { var tab: MusicTab = MusicTab.Albums }

private fun musicCacheKey(hub: ServerHub, tab: MusicTab): String =
    "music|" + hub.visibleAccounts.joinToString(",") { it.key } +
        "|" + hub.aggregate + "|" + tab.name

/**
 * 音乐页：聚合模式汇总勾选服务器的全部音乐库（专辑/艺术家/歌曲/歌单
 * 四页签），单服务器模式只看当前一台；条目带来源标识，TV 遥控器可聚焦。
 */
@Composable
fun MusicScreen(hub: ServerHub, isTv: Boolean,
                restoreKey: String? = null,
                onFocusRestored: () -> Unit = {},
                onCollection: (MediaItem) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var tab by rememberSaveable { mutableStateOf(MusicTabMemory.tab) }
    var items by remember { mutableStateOf<List<MediaItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var page by remember { mutableStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMusicLibrary by remember { mutableStateOf<Boolean?>(null) }
    // TV 初始焦点落在当前选中页签上，不落左侧导航；从艺术家/
    // 专辑详情返回时焦点恢复到刚点的那张卡（restoreKey 命中后
    // 由下方网格效应请求，页签效应让位不抢）
    val selectedTabFocus = remember { FocusRequester() }
    val restoreCardFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) {
        if (isTv && restoreKey == null) {
            kotlinx.coroutines.delay(80)
            runCatching { selectedTabFocus.requestFocus() }
        }
    }

    // 页签必须传参不能读状态：切页签后旧加载还没回来时读到的
    // tab 已是新页签，旧结果会把新页签数据冲掉/串页。
    // 单库失败只丢该库结果，但取消异常必须往外抛——runCatching
    // 吞掉 CancellationException 会让已取消的加载继续写状态，
    // 与新页签加载竞态（真机点艺术家闪退/串数据嫌疑）。
    suspend fun loadPage(targetTab: MusicTab,
                         targetPage: Int): Pair<List<MediaItem>, Boolean> {
        // 先找各服务器的音乐库，再逐库拉本页，交错合并
        val perAccount = coroutineScope {
            hub.visibleAccounts.map { account ->
                async {
                    val api = hub.apiFor(account.key)
                    val libs = try { api.libraries() }
                        catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) { emptyList() }
                        .filter { MusicLogic.isMusicLibrary(it.collectionType) }
                        .filter {
                            app.lumeplayer.data.LibraryVisibilityLogic
                                .keyFor(it) !in
                                app.lumeplayer.data.PlayerSettings(context)
                                    .hiddenLibraryKeys
                        }
                    account to libs
                }
            }.map { it.await() }
        }
        hasMusicLibrary = perAccount.any { it.second.isNotEmpty() }
        val lists = coroutineScope {
            perAccount.flatMap { (account, libs) ->
                libs.map { lib ->
                    async {
                        try {
                            hub.apiFor(account.key).musicItems(
                                lib.id, targetTab,
                                targetPage * MUSIC_PAGE_SIZE,
                                MUSIC_PAGE_SIZE).items
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) { emptyList() }
                    }
                }
            }.map { it.await() }
        }
        val merged = MusicLogic.dedupeItems(AggregateLogic.mergeItems(lists))
        return merged to lists.any { it.size >= MUSIC_PAGE_SIZE }
    }

    LaunchedEffect(tab, reload, hub) {
        error = null
        page = 0
        // 音乐缓存：先显上次列表瞬间返回/切页签，新鲜期 30 秒内
        // 不发请求，过期后台刷新原地替换，失败保留缓存不清屏
        val cacheKey = musicCacheKey(hub, tab)
        val cached = app.lumeplayer.data.PageCacheStore
            .get<Pair<List<MediaItem>, Boolean>>(cacheKey)
        if (cached != null && reload == 0) {
            items = cached.first.first; hasMore = cached.first.second
            if (System.currentTimeMillis() - cached.second <
                app.lumeplayer.data.PageCacheLogic
                    .LIBRARY_ITEMS_FRESH_MS) return@LaunchedEffect
        } else {
            items = null; hasMore = false
        }
        try {
            val (loaded, more) = loadPage(tab, 0)
            items = loaded; hasMore = more
            app.lumeplayer.data.PageCacheStore.put(
                cacheKey, loaded to more, System.currentTimeMillis())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (items == null) {
                error = friendlyError(e); items = emptyList()
            }
        }
    }

    // 加载更多：先快照当前列表与页签，回来时页签已切走就丢弃结果；
    // 此前 onSuccess 里 items!! 在切页签后 items=null 直接空指针闪退
    fun loadMore() {
        val snapshot = items ?: return
        val snapshotTab = tab
        val nextPage = page + 1
        loadingMore = true
        scope.launch {
            try {
                val (loaded, more) = loadPage(snapshotTab, nextPage)
                if (tab == snapshotTab && items != null) {
                    val mergedItems = MusicLogic.dedupeItems(
                        AggregateLogic.mergeItems(listOf(snapshot, loaded)))
                    items = mergedItems
                    page = nextPage
                    hasMore = more
                    app.lumeplayer.data.PageCacheStore.put(
                        musicCacheKey(hub, snapshotTab),
                        mergedItems to more, System.currentTimeMillis())
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // 加载更多失败保留已有列表，不整页报错
            } finally {
                loadingMore = false
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text("音乐", color = TextMain, fontSize = 26.sp,
            fontWeight = FontWeight.Bold)
        if (hub.isAggregating) {
            Text("聚合 ${hub.visibleAccounts.size} 个服务器的音乐",
                color = TextDim, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MusicTab.entries.forEach { entry ->
                Chip(entry.label, selected = tab == entry,
                    requester = if (tab == entry) selectedTabFocus
                        else null) {
                    if (tab != entry) {
                        // 切页签先上该页签缓存（无缓存才骨架），不串旧页签数据
                        val c = app.lumeplayer.data.PageCacheStore
                            .get<Pair<List<MediaItem>, Boolean>>(
                                musicCacheKey(hub, entry))
                        items = c?.first?.first
                        hasMore = c?.first?.second ?: false
                        tab = entry; MusicTabMemory.tab = entry
                    }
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
                Button(modifier = Modifier.tvFocusHighlight(), onClick = { reload++ }) { Text("重试") }
            }
            items == null -> Box(Modifier.fillMaxSize()) {
                DelayedSkeleton(
                    if (tab == MusicTab.Songs) SkeletonKind.MusicList
                    else SkeletonKind.MusicGrid, isTv)
            }
            hasMusicLibrary == false -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) {
                Text("服务器上还没有音乐库，在 Emby/Jellyfin 里添加音乐库后回来看看",
                    color = TextDim, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 24.dp))
            }
            items.isNullOrEmpty() -> Box(Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center) {
                Text("这个分类下还没有内容", color = TextDim, fontSize = 15.sp)
            }
            tab == MusicTab.Songs -> {
                val songs = items.orEmpty()
                LazyColumn(state = rememberSaveable(tab,
                    saver = androidx.compose.foundation.lazy
                        .LazyListState.Saver) {
                    androidx.compose.foundation.lazy.LazyListState() },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(songs,
                        key = { index, it ->
                            MusicLogic.lazyKey("song", index, it) },
                        contentType = { _, _ -> "song" }) { index, track ->
                        TrackRow(hub, track, isTv,
                            playing = MusicPlayer.current?.let {
                                it.serverKey == track.serverKey && it.id == track.id
                            } == true) {
                            MusicPlayer.play(context, songs, index, hub.apiMap())
                        }
                    }
                    if (hasMore) item(key = "loadMore",
                        contentType = "loadMore") {
                        LoadMoreButton(loadingMore) { loadMore() }
                    }
                }
            }
            else -> {
                val cards = items.orEmpty()
                val gridState = rememberSaveable(tab,
                    saver = androidx.compose.foundation.lazy.grid
                        .LazyGridState.Saver) {
                    androidx.compose.foundation.lazy.grid.LazyGridState() }
                // 返回恢复：滚到刚点的卡并请求焦点，成功后清除记忆；
                // 卡不在当前列表（数据变化）则落回页签，不丢焦点到导航
                LaunchedEffect(cards, restoreKey) {
                    if (!isTv || restoreKey == null) return@LaunchedEffect
                    val index = cards.indexOfFirst {
                        it.serverKey + "|" + it.id == restoreKey }
                    if (index >= 0) {
                        runCatching { gridState.scrollToItem(index) }
                        kotlinx.coroutines.delay(80)
                        runCatching { restoreCardFocus.requestFocus() }
                    } else if (cards.isNotEmpty()) {
                        runCatching { selectedTabFocus.requestFocus() }
                    }
                    if (cards.isNotEmpty()) onFocusRestored()
                }
                LazyVerticalGrid(
                    GridCells.Adaptive(if (isTv) 180.dp else 140.dp),
                    state = gridState,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    gridItems(cards.withIndex().toList(),
                        key = { (index, it) ->
                            MusicLogic.lazyKey("card", index, it) },
                        contentType = { "card" }) { (_, item) ->
                        MusicCard(hub, item, isTv,
                            requester = if (restoreKey ==
                                item.serverKey + "|" + item.id)
                                restoreCardFocus else null) {
                            onCollection(item) }
                    }
                    if (hasMore) item(key = "loadMore",
                        contentType = "loadMore") {
                        LoadMoreButton(loadingMore) { loadMore() }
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
        else TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onClick) { Text("加载更多", color = Accent) }
    }
}

/** 专辑/艺术家/歌单卡片：方形封面 + 名称 + 副标题 + 来源标识。 */
@Composable
private fun MusicCard(hub: ServerHub, item: MediaItem, isTv: Boolean,
                      requester: FocusRequester? = null,
                      onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp)).background(Surface2)
            .then(if (requester != null)
                Modifier.focusRequester(requester) else Modifier)
            .focusableClickable(onClick = onClick)) {
            val url = hub.apiFor(item).imageUrl(item, "Primary", 400)
            if (url != null && item.primaryImageTag != null) {
                SafeAsyncImage(url, item.name, Modifier.matchParentSize(),
                    blurHash = item.primaryBlurHash,
                    placeholderSeed = item.serverKey + "|" + item.id)
            } else {
                Icon(musicIcon(item.type), item.name, tint = TextDim,
                    modifier = Modifier.align(Alignment.Center).size(48.dp))
            }
            SourceBadge(hub.sourceLabel(item), Modifier.align(Alignment.TopStart))
        }
        Text(item.name, color = TextMain, fontSize = 14.sp,
            fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp))
        val sub = MusicLogic.collectionSubtitle(item)
        if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp))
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
             requester: FocusRequester? = null,
             onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth()
        .background(if (playing) Accent.copy(alpha = 0.14f) else Color.Transparent,
            RoundedCornerShape(12.dp))
        .then(if (requester != null)
            Modifier.focusRequester(requester) else Modifier)
        .focusableClickable(onClick = onClick)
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
    // 状态按条目 keyed：点艺术家进详情、再点专辑进专辑详情时，
    // 导航转场会同时组合新旧两页；状态不 keyed 会把上一个
    // 艺术家的专辑墙/曲目串到新页面组合（闪退/串数据嫌疑）。
    // albums 此前从不清空，换艺术家时旧专辑墙先闪现再被覆盖。
    var tracks by remember(item.id, item.serverKey) {
        mutableStateOf<List<MediaItem>?>(null) }
    var albums by remember(item.id, item.serverKey) {
        mutableStateOf<List<MediaItem>>(emptyList()) }
    var error by remember(item.id, item.serverKey) {
        mutableStateOf<String?>(null) }
    var reload by remember(item.id, item.serverKey) { mutableStateOf(0) }
    // TV 初始焦点直达第一首歌（wei 反馈：点艺术家进来焦点落
    // 「返回」、按下跑到首页；应直接进他的歌曲）。曲目加载完
    // 请求一次；无曲目时不抢，焦点留系统默认。
    val firstTrackFocus = remember(item.id, item.serverKey) {
        FocusRequester() }
    var firstTrackFocusDone by remember(item.id, item.serverKey) {
        mutableStateOf(false) }
    LaunchedEffect(tracks, isTv) {
        if (isTv && !firstTrackFocusDone && !tracks.isNullOrEmpty()) {
            firstTrackFocusDone = true
            kotlinx.coroutines.delay(80)
            runCatching { firstTrackFocus.requestFocus() }
        }
    }
    LaunchedEffect(item.id, item.serverKey, reload) {
        error = null
        // 详情缓存：再次进同一艺术家/专辑先显缓存瞬间出曲目，
        // 30 秒内不重拉，过期后台刷新
        val cacheKey = "musicCollection|" + item.serverKey +
            "|" + item.id
        val cached = app.lumeplayer.data.PageCacheStore
            .get<Pair<List<MediaItem>, List<MediaItem>>>(cacheKey)
        if (cached != null && reload == 0) {
            tracks = cached.first.first; albums = cached.first.second
            if (System.currentTimeMillis() - cached.second <
                app.lumeplayer.data.PageCacheLogic
                    .LIBRARY_ITEMS_FRESH_MS) return@LaunchedEffect
        } else {
            tracks = null; albums = emptyList()
        }
        try {
            val api = hub.apiFor(item)
            tracks = when (item.type) {
                "MusicAlbum" -> MusicLogic.dedupeItems(api.albumTracks(item.id))
                "Playlist" -> api.playlistTracks(item.id)
                "MusicArtist" -> {
                    albums = MusicLogic.dedupeItems(
                        try { api.artistAlbums(item.id) }
                        catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) { emptyList() })
                    MusicLogic.dedupeItems(api.artistTracks(item.id))
                }
                else -> emptyList()
            }
            app.lumeplayer.data.PageCacheStore.put(cacheKey,
                (tracks ?: emptyList()) to albums,
                System.currentTimeMillis())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (tracks == null) {
                error = friendlyError(e); tracks = emptyList()
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onBack) { Text("‹ 返回", color = Accent) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (isTv) 160.dp else 120.dp)
                .clip(RoundedCornerShape(16.dp)).background(Surface2)) {
                val url = hub.apiFor(item).imageUrl(item, "Primary", 600)
                if (url != null && item.primaryImageTag != null) {
                    SafeAsyncImage(url, item.name, Modifier.matchParentSize(),
                    blurHash = item.primaryBlurHash,
                    placeholderSeed = item.serverKey + "|" + item.id)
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
                    Button(modifier = Modifier.weight(1f).tvFocusHighlight(), onClick = {
                        tracks?.takeIf { it.isNotEmpty() }?.let {
                            MusicPlayer.play(context, it, 0, hub.apiMap())
                        }
                    }, enabled = !tracks.isNullOrEmpty()) {
                        Icon(Icons.Filled.PlayArrow, "播放全部")
                        Text("播放全部", maxLines = 1, softWrap = false)
                    }
                    TextButton(modifier = Modifier.weight(1f).tvFocusHighlight(), onClick = {
                        tracks?.takeIf { it.isNotEmpty() }?.let {
                            MusicPlayer.play(context, it,
                                kotlin.random.Random.nextInt(it.size),
                                hub.apiMap(), shuffleFirst = true)
                        }
                    }, enabled = !tracks.isNullOrEmpty()) {
                        Icon(Icons.Filled.Shuffle, "随机播放", tint = Accent)
                        Text("随机播放", color = Accent, maxLines = 1, softWrap = false)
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
                Button(modifier = Modifier.tvFocusHighlight(), onClick = { reload++ }) { Text("重试") }
            }
            tracks == null -> Box(Modifier.fillMaxSize()) {
                DelayedSkeleton(SkeletonKind.MusicList, isTv)
            }
            else -> {
                // 快照后组合：tracks 状态变化（切艺术家/重载）时
                // 不在组合与点击里 !! 解包，避免空指针闪退
                val trackList = tracks.orEmpty()
                val albumRows = MusicLogic.dedupeItems(albums)
                    .chunked(if (isTv) 5 else 3)
                // 艺术家直达歌曲：歌曲列表在前、专辑墙在后；
                // 专辑/歌单无专辑墙，顺序不变
                val artistSongsFirst = item.type == "MusicArtist"
                LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (artistSongsFirst) {
                        if (trackList.isEmpty()) {
                            item(key = "emptyTracks", contentType = "empty") {
                                Text("这里还没有歌曲", color = TextDim,
                                    fontSize = 15.sp,
                                    modifier = Modifier.padding(16.dp))
                            }
                        }
                        itemsIndexed(trackList,
                            key = { index, it ->
                                MusicLogic.lazyKey("track", index, it) },
                            contentType = { _, _ -> "track" }) { index, track ->
                            TrackRow(hub, track, isTv,
                                playing = MusicPlayer.current?.let {
                                    it.serverKey == track.serverKey &&
                                        it.id == track.id
                                } == true,
                                indexLabel = (track.indexNumber
                                    ?: index + 1).toString(),
                                requester = if (index == 0)
                                    firstTrackFocus else null) {
                                MusicPlayer.play(context, trackList, index,
                                    hub.apiMap())
                            }
                        }
                    }
                    if (albumRows.isNotEmpty()) {
                        item(key = "sectionAlbums", contentType = "section") {
                            SectionTitle("专辑")
                        }
                        // 专辑墙不用 Lazy 网格嵌套 Lazy 列表（嵌套滚动
                        // 测量易崩）：按行分块普通布局，外层列表统一
                        // 滚动。每一行显式唯一 key——此前专辑行无 key、
                        // 与小节标题/歌曲混排，数据到达或换艺术家时
                        // 列表条目身份不稳定，是闪退嫌疑之一。
                        val columns = if (isTv) 5 else 3
                        itemsIndexed(albumRows,
                            key = { rowIndex, row ->
                                MusicLogic.albumRowKey(rowIndex, row) },
                            contentType = { _, _ -> "albumRow" }) { _, row ->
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
                        item(key = "sectionSongs", contentType = "section") {
                            SectionTitle("歌曲")
                        }
                    }
                    if (!artistSongsFirst && trackList.isEmpty()) {
                        item(key = "emptyTracks", contentType = "empty") {
                            Text("这里还没有歌曲", color = TextDim, fontSize = 15.sp,
                                modifier = Modifier.padding(16.dp))
                        }
                    }
                    if (!artistSongsFirst) itemsIndexed(trackList,
                        key = { index, it ->
                            MusicLogic.lazyKey("track", index, it) },
                        contentType = { _, _ -> "track" }) { index, track ->
                        TrackRow(hub, track, isTv,
                            playing = MusicPlayer.current?.let {
                                it.serverKey == track.serverKey && it.id == track.id
                            } == true,
                            indexLabel = (track.indexNumber ?: index + 1).toString(),
                            requester = if (index == 0)
                                firstTrackFocus else null) {
                            MusicPlayer.play(context, trackList, index,
                                hub.apiMap())
                        }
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
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onBack) { Text("‹ 返回", color = Accent) }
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
            modifier = Modifier.tvFocusHighlight().fillMaxWidth(),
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
                .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape) { MusicPlayer.togglePlayPause() },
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
                key = { i, it -> MusicLogic.lazyKey("queue", i, it) },
                contentType = { _, _ -> "queue" }) { index, item ->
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
        .glassSurface(androidx.compose.foundation.shape.CircleShape,
            tint = if (active) Accent else Surface2,
            alpha = if (active) 0.30f else 0.55f, shadowDp = 4.dp)
        .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape, onClick = onClick),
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
    // 玻璃底由导航层底部叠层统一提供（与底部导航同一块玻璃），
    // 这里只排内容，封面/文字在半透明染色上保持可读
    Row(Modifier.fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).focusableClickable(onClick = onOpen),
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
