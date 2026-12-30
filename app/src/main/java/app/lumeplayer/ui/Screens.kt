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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.DetailLogic
import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.LibraryFilter
import app.lumeplayer.data.LibraryPaging
import app.lumeplayer.data.LibraryQuery
import app.lumeplayer.data.LibrarySort
import app.lumeplayer.data.LibraryView
import app.lumeplayer.data.HomeLogic
import app.lumeplayer.data.HomeSection
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.Person
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.SeriesLogic
import app.lumeplayer.data.ServerSession
import app.lumeplayer.CrashLog
import app.lumeplayer.data.Ticks
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 错误只给用户看简短中文提示，原始异常/JSON 不上屏。 */
internal fun friendlyError(e: Throwable): String = when (e) {
    is EmbyApi.ApiException -> if (e.code == 401 || e.code == 403)
        "登录已失效，请重新登录" else "加载失败，请检查服务器连接后重试"
    else -> "加载失败，请检查服务器连接后重试"
}

@Composable
private fun LoadingBox() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Accent)
    }
}

@Composable
private fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Text(message, color = TextDim, fontSize = 15.sp)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("重试") }
    }
}

@Composable
fun LoginScreen(onLoggedIn: (ServerSession) -> Unit) {
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    Column(
        Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("LumePlayer", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("连接你的 Emby 服务器", color = TextDim, fontSize = 14.sp)
        Spacer(Modifier.height(36.dp))
        Column(Modifier.fillMaxWidth().width(420.dp)) {
            OutlinedTextField(server, { server = it }, label = { Text("服务器地址") },
                placeholder = { Text("http://192.168.1.10:8096") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus))
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(user, { user = it }, label = { Text("用户名") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(password, { password = it }, label = { Text("密码") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth())
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Color(0xFFFF7A7A), fontSize = 14.sp)
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    busy = true; error = null
                    scope.launch {
                        runCatching { EmbyApi(null).login(server, user, password) }
                            .onSuccess(onLoggedIn)
                            .onFailure { error = "登录失败，请检查服务器地址和账号密码"; busy = false }
                    }
                },
                enabled = !busy && server.isNotBlank() && user.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text(if (busy) "连接中…" else "登录", fontSize = 16.sp) }
            val crash = remember { CrashLog.latest(context) }
            if (crash != null) {
                Spacer(Modifier.height(20.dp))
                Text("检测到上次崩溃日志：${crash.absolutePath}",
                    color = TextDim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun HomeScreen(api: EmbyApi, isTv: Boolean,
               restoreFocusKey: String? = null,
               onFocusRestored: () -> Unit = {},
               onItem: (section: String, item: MediaItem) -> Unit,
               onPlayNextUp: (MediaItem) -> Unit = { onItem("nextup", it) },
               onLibrary: (LibraryView) -> Unit) {
    var featured by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var sections by remember { mutableStateOf<List<HomeSection>>(emptyList()) }
    var libraries by remember { mutableStateOf<List<LibraryView>>(emptyList()) }
    var unplayedCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        error = null
        // 各板块独立并行加载：一行失败只隐藏该行，不拖垮整页
        lateinit var libResult: Result<List<LibraryView>>
        lateinit var resumeResult: Result<List<MediaItem>>
        lateinit var nextUpResult: Result<List<MediaItem>>
        lateinit var favResult: Result<List<MediaItem>>
        lateinit var randomResult: Result<List<MediaItem>>
        lateinit var latestResult: Result<List<MediaItem>>
        coroutineScope {
            val lib = async { runCatching { api.libraries() } }
            val resume = async { runCatching { api.resumeItems() } }
            val nextUp = async { runCatching { api.nextUp() } }
            val fav = async { runCatching { api.favoriteItems() } }
            val random = async { runCatching { api.randomItems() } }
            val latest = async { runCatching { api.latestItems(null) } }
            libResult = lib.await(); resumeResult = resume.await()
            nextUpResult = nextUp.await(); favResult = fav.await()
            randomResult = random.await(); latestResult = latest.await()
        }
        libraries = libResult.getOrDefault(emptyList())
        // 按库最新（多取两个库，空行被组装逻辑跳过后仍能凑满上限行数）
        // 与各库未看数并行拉；单库失败只少一行/少一个数字
        val rowLibraries = libraries.take(HomeLogic.MAX_LIBRARY_ROWS + 2)
        val (libraryRows, counts) = coroutineScope {
            val rows = rowLibraries.map { lib ->
                async {
                    HomeSection(HomeLogic.librarySectionKey(lib.id),
                        "${lib.name}最新添加",
                        runCatching { api.latestItems(lib.id, 16) }
                            .getOrDefault(emptyList()))
                }
            }
            val countJobs = libraries.map { lib ->
                async {
                    lib.id to runCatching { api.libraryUnplayedCount(lib.id) }
                        .getOrNull()
                }
            }
            rows.map { it.await() } to countJobs.map { it.await() }
        }
        unplayedCounts = counts.mapNotNull { (id, count) ->
            count?.let { id to it }
        }.toMap()
        val favorites = favResult.getOrDefault(emptyList())
        val random = randomResult.getOrDefault(emptyList())
        val latest = latestResult.getOrDefault(emptyList())
        featured = HomeLogic.featuredItems(random, favorites, latest)
        sections = HomeLogic.assemble(
            resume = resumeResult.getOrDefault(emptyList()),
            nextUp = nextUpResult.getOrDefault(emptyList()),
            favorites = favorites,
            random = random,
            featured = featured,
            libraryRows = libraryRows.map { row ->
                val libId = row.key.removePrefix("library:")
                row.copy(unplayedCount = unplayedCounts[libId])
            },
            globalLatest = latest,
        )
        loading = false
        if (libResult.isFailure && resumeResult.isFailure && latestResult.isFailure) {
            error = friendlyError(resumeResult.exceptionOrNull() ?: Exception())
        }
    }
    when {
        error != null -> ErrorBox(error!!) { loading = true; reload++ }
        loading -> LoadingBox()
        else -> LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text("首页", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 12.dp, top = 10.dp))
            }
            if (featured.isNotEmpty()) {
                item { SectionTitle("精选推荐") }
                item {
                    FeaturedCarousel(api, featured, isTv,
                        restoreItemId = PlayerRemoteLogic
                            .restoreIdForSection(restoreFocusKey, "featured"),
                        onFocusRestored = onFocusRestored,
                    ) { onItem("featured", it) }
                }
            }
            if (libraries.isNotEmpty()) {
                item { SectionTitle("媒体库") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 12.dp)) {
                        items(libraries) { lib ->
                            FocusableCard(onClick = { onLibrary(lib) }) {
                                Column(Modifier.width(if (isTv) 190.dp else 160.dp).padding(16.dp)) {
                                    Text(lib.name, color = TextMain, fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold)
                                    val sub = listOfNotNull(
                                        lib.collectionType,
                                        HomeLogic.unplayedLabel(unplayedCounts[lib.id]),
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, color = TextDim, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            sections.forEach { section ->
                item(key = "title-${section.key}") {
                    SectionTitle(HomeLogic.sectionTitle(section.title,
                        section.unplayedCount))
                }
                item(key = "row-${section.key}") {
                    val restoreId = PlayerRemoteLogic
                        .restoreIdForSection(restoreFocusKey, section.key)
                    if (section.key == "resume" || section.key == "nextup") {
                        // 继续观看/接下来用横版剧照卡带进度；接下来点集直接播放
                        WidePosterRow(api, section.items, isTv,
                            restoreItemId = restoreId,
                            onFocusRestored = onFocusRestored,
                        ) { item ->
                            if (section.key == "nextup") onPlayNextUp(item)
                            else onItem(section.key, item)
                        }
                    } else {
                        PosterRow(api, section.items, isTv,
                            restoreItemId = restoreId,
                            onFocusRestored = onFocusRestored,
                        ) { onItem(section.key, it) }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/**
 * 精选轮播：大横图分页，手机自动轮播（6 秒一张），TV 不自动翻
 * （遥控器左右键移焦点翻页，避免焦点下的内容自己换掉）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeaturedCarousel(api: EmbyApi, items: List<MediaItem>, isTv: Boolean,
                             restoreItemId: String? = null,
                             onFocusRestored: () -> Unit = {},
                             onItem: (MediaItem) -> Unit) {
    val restoreIndex = items.indexOfFirst { it.id == restoreItemId }
    val pagerState = rememberPagerState(
        initialPage = restoreIndex.coerceAtLeast(0), pageCount = { items.size })
    val restoreFocus = remember { FocusRequester() }
    LaunchedEffect(items, restoreIndex) {
        if (restoreIndex >= 0) {
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LaunchedEffect(items, isTv) {
        if (!isTv && items.size > 1) {
            while (true) {
                delay(6000)
                pagerState.animateScrollToPage(
                    (pagerState.currentPage + 1) % items.size)
            }
        }
    }
    Column(Modifier.padding(horizontal = 12.dp)) {
        HorizontalPager(state = pagerState,
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
                .height(if (isTv) 300.dp else 210.dp)) { page ->
            val item = items[page]
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                .background(Surface2)
                .then(if (page == restoreIndex) Modifier.focusRequester(restoreFocus)
                      else Modifier)
                .focusableClickable { onItem(item) }) {
                api.wideImageUrl(item, maxWidth = 1280)?.let { url ->
                    SafeAsyncImage(url, item.name, Modifier.matchParentSize())
                }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(item.displayTitle, color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(
                        item.productionYear?.toString(),
                        item.communityRating?.let { "★ %.1f".format(it) },
                        item.genres.take(3).joinToString(" / ").ifBlank { null },
                    ).joinToString("  ")
                    if (sub.isNotBlank()) {
                        Text(sub, color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                    item.overview?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color.White.copy(alpha = 0.75f),
                            fontSize = 12.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (items.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center) {
                items.indices.forEach { index ->
                    Box(Modifier.padding(horizontal = 3.dp)
                        .width(if (index == pagerState.currentPage) 18.dp else 8.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (index == pagerState.currentPage) Accent
                                    else Surface2))
                }
            }
        }
    }
}

/** 横版剧照行（继续观看/接下来），焦点恢复机制与 PosterRow 一致。 */
@Composable
private fun WidePosterRow(api: EmbyApi, items: List<MediaItem>, isTv: Boolean,
                          restoreItemId: String? = null,
                          onFocusRestored: () -> Unit = {},
                          onItem: (MediaItem) -> Unit) {
    val listState = rememberLazyListState()
    val restoreFocus = remember { FocusRequester() }
    val targetId = PlayerRemoteLogic.restoreTargetId(
        restoreItemId, items.map { it.id })
    LaunchedEffect(items, targetId) {
        if (targetId != null) {
            listState.scrollToItem(items.indexOfFirst { it.id == targetId })
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(horizontal = 12.dp)) {
        items(items) { item ->
            WidePosterCard(item, api.wideImageUrl(item), isTv,
                requester = if (item.id == targetId) restoreFocus else null,
            ) { onItem(item) }
        }
    }
}

@Composable
private fun PosterRow(api: EmbyApi, items: List<MediaItem>, isTv: Boolean,
                      restoreItemId: String? = null,
                      onFocusRestored: () -> Unit = {},
                      contentPaddingDp: Int = 12,
                      onItem: (MediaItem) -> Unit) {
    // 从详情返回时焦点回到原海报：先滚到它（懒列表没滚到就不组合），
    // 再请求焦点；条目已不在列表时不恢复，焦点交给系统默认落点
    val listState = rememberLazyListState()
    val restoreFocus = remember { FocusRequester() }
    val targetId = PlayerRemoteLogic.restoreTargetId(
        restoreItemId, items.map { it.id })
    LaunchedEffect(items, targetId) {
        if (targetId != null) {
            listState.scrollToItem(items.indexOfFirst { it.id == targetId })
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(horizontal = contentPaddingDp.dp)) {
        items(items) { item ->
            PosterCard(item, api.imageUrl(item), isTv,
                requester = if (item.id == targetId) restoreFocus else null,
            ) { onItem(item) }
        }
    }
}

@Composable
fun LibrariesScreen(api: EmbyApi, isTv: Boolean, onLibrary: (LibraryView) -> Unit) {
    var libraries by remember { mutableStateOf<List<LibraryView>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        runCatching { libraries = api.libraries() }
            .onFailure { error = friendlyError(it) }
    }
    when {
        error != null -> ErrorBox(error!!) { reload++ }
        libraries == null -> LoadingBox()
        else -> Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text("媒体库", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            LazyVerticalGrid(GridCells.Adaptive(if (isTv) 220.dp else 160.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(libraries!!) { lib ->
                    FocusableCard(onClick = { onLibrary(lib) }) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(lib.name, color = TextMain, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold)
                            Text(lib.collectionType ?: "", color = TextDim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryItemsScreen(api: EmbyApi, library: LibraryView, isTv: Boolean,
                       restoreItemId: String? = null,
                       onFocusRestored: () -> Unit = {},
                       onItem: (MediaItem) -> Unit, onBack: () -> Unit) {
    var sort by remember { mutableStateOf(LibrarySort.NameAsc) }
    var filter by remember { mutableStateOf(LibraryFilter.All) }
    var year by remember { mutableStateOf<Int?>(null) }
    var years by remember { mutableStateOf<List<Int>>(emptyList()) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var total by remember { mutableStateOf<Int?>(null) }
    // 服务器侧已取到的偏移（与去重后的 items.size 分开记，避免重复页死循环）
    var nextStart by remember { mutableStateOf(0) }
    var lastPageSize by remember { mutableStateOf(0) }
    var loadingFirst by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    // 查询代次：切换排序/筛选后，旧请求的结果直接丢弃，不串页
    val generation = remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val query = LibraryQuery(sort = sort, filter = filter, year = year)
    val hasMore = total != null &&
        LibraryPaging.hasMore(nextStart, total!!, lastPageSize)

    // 年份列表单独拉：服务器不支持就不显示年份行
    LaunchedEffect(library.id) { years = api.libraryYears(library.id) }

    // 首屏/切换排序筛选/年份/重试：重置分页从第一页拉
    LaunchedEffect(library.id, sort, filter, year, reload) {
        generation.value += 1
        val gen = generation.value
        loadingFirst = true; loadingMore = false
        error = null; loadMoreError = null
        items = emptyList(); total = null; nextStart = 0; lastPageSize = 0
        runCatching { gridState.scrollToItem(0) }
        runCatching {
            api.itemsPage(library.id, LibraryQuery(sort, filter, year), 0)
        }.onSuccess { page ->
            if (gen == generation.value) {
                items = page.items
                total = page.totalRecordCount
                nextStart = page.startIndex + page.items.size
                lastPageSize = page.items.size
            }
        }.onFailure {
            if (gen == generation.value) error = friendlyError(it)
        }
        if (gen == generation.value) loadingFirst = false
    }

    fun loadMore() {
        if (loadingFirst || loadingMore || !hasMore) return
        val gen = generation.value
        val start = nextStart
        loadingMore = true; loadMoreError = null
        scope.launch {
            runCatching { api.itemsPage(library.id, query, start) }
                .onSuccess { page ->
                    if (gen == generation.value) {
                        items = LibraryPaging.mergePage(items, page.items)
                        total = page.totalRecordCount
                        nextStart = page.startIndex + page.items.size
                        lastPageSize = page.items.size
                    }
                }
                .onFailure {
                    if (gen == generation.value) {
                        loadMoreError = "加载更多失败，点此重试"
                    }
                }
            if (gen == generation.value) loadingMore = false
        }
    }

    // 无限滚动：最后一个可见条目进入末尾区间就自动拉下一页
    LaunchedEffect(gridState, items.size, hasMore, loadingMore, loadingFirst) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }.collect { lastVisible ->
            if (LibraryPaging.shouldLoadMore(
                    lastVisible, items.size, hasMore, loadingMore || loadingFirst)) {
                loadMore()
            }
        }
    }

    // 从详情返回时焦点回到原海报：只恢复一次，分页追加/切换筛选不抢焦点
    val restoreFocus = remember { FocusRequester() }
    var restoreDone by remember { mutableStateOf(false) }
    val targetId = if (restoreDone) null else PlayerRemoteLogic.restoreTargetId(
        restoreItemId, items.map { it.id })
    LaunchedEffect(items, targetId) {
        if (targetId != null) {
            restoreDone = true
            gridState.scrollToItem(items.indexOfFirst { it.id == targetId })
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    // 用户主动切换排序/筛选/年份后不再做焦点恢复
    fun userChangedQuery() { restoreDone = true }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ 返回", color = Accent, fontSize = 16.sp) }
            Text(library.name, color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            total?.let { t ->
                Spacer(Modifier.width(12.dp))
                Text(
                    if (items.size < t) "共 $t 部 · 已加载 ${items.size}" else "共 $t 部",
                    color = TextDim, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        // 排序（Chip 遥控器可聚焦，选中态高亮）
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            item { Text("排序", color = TextDim, fontSize = 13.sp) }
            items(LibrarySort.values().toList()) { option ->
                Chip(option.label, option == sort) {
                    userChangedQuery(); sort = option
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // 筛选：全部/未看/已看/收藏
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            item { Text("筛选", color = TextDim, fontSize = 13.sp) }
            items(LibraryFilter.values().toList()) { option ->
                Chip(option.label, option == filter) {
                    userChangedQuery(); filter = option
                }
            }
        }
        if (years.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                item { Text("年份", color = TextDim, fontSize = 13.sp) }
                item {
                    Chip("全部年份", year == null) { userChangedQuery(); year = null }
                }
                items(years) { y ->
                    Chip(y.toString(), y == year) { userChangedQuery(); year = y }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            error != null -> ErrorBox(error!!) { reload++ }
            loadingFirst -> LoadingBox()
            items.isEmpty() -> Text(
                if (filter == LibraryFilter.All && year == null) "这个媒体库是空的"
                else "没有符合筛选的条目，换个筛选试试",
                color = TextDim)
            else -> LazyVerticalGrid(GridCells.Adaptive(if (isTv) 170.dp else 104.dp),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)) {
                items(items, key = { it.id }) { item ->
                    PosterCard(item, api.imageUrl(item), isTv, fillWidth = true,
                        requester = if (item.id == targetId) restoreFocus else null,
                    ) { onItem(item) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center) {
                        when {
                            loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = Accent,
                                    modifier = Modifier.width(20.dp).height(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("加载中…", color = TextDim, fontSize = 13.sp)
                            }
                            loadMoreError != null -> TextButton(onClick = { loadMore() }) {
                                Text(loadMoreError!!, color = Accent, fontSize = 14.sp)
                            }
                            hasMore -> TextButton(onClick = { loadMore() }) {
                                Text("加载更多（已加载 ${items.size} / ${total ?: items.size}）",
                                    color = Accent, fontSize = 14.sp)
                            }
                            else -> Text("已显示全部 ${items.size} 部",
                                color = TextDim, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailScreen(api: EmbyApi, itemId: String, isTv: Boolean,
                 onPlay: (MediaItem, MediaSource?) -> Unit,
                 onCast: (MediaItem, MediaSource?) -> Unit,
                 onItem: (MediaItem) -> Unit,
                 onBack: () -> Unit) {
    var item by remember(itemId) { mutableStateOf<MediaItem?>(null) }
    var similar by remember(itemId) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedSource by remember(itemId) { mutableStateOf(0) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(itemId, reload) {
        error = null
        runCatching { item = api.itemDetail(itemId) }
            .onFailure { error = friendlyError(it) }
    }
    // 相似推荐单独加载：失败只是不显示该行，不阻断详情
    LaunchedEffect(itemId) {
        similar = runCatching { api.similarItems(itemId) }.getOrDefault(emptyList())
    }
    val current = item
    when {
        error != null -> ErrorBox(error!!) { reload++ }
        current == null -> LoadingBox()
        current.isSeries -> SeriesDetailScreen(api, current, similar, isTv,
            onPlay, onCast, onItem, onBack)
        else -> {
            val source = current.mediaSources.getOrNull(selectedSource)
            val isDv = DolbyVision.isDolbyVision(source)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().aspectRatio(if (isTv) 21f / 9f else 16f / 9f)
                    .background(Surface2)) {
                    api.imageUrl(current, "Backdrop", 1280)?.let {
                        SafeAsyncImage(it, current.name, Modifier.matchParentSize())
                    }
                    TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
                        Text("‹ 返回", color = Color.White, fontSize = 16.sp)
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(current.displayTitle, color = TextMain, fontSize = 26.sp,
                        fontWeight = FontWeight.Bold)
                    val meta = listOfNotNull(
                        current.productionYear?.toString(),
                        current.communityRating?.let { "★ %.1f".format(it) },
                        Ticks.formatDuration(current.runTimeTicks).ifBlank { null },
                        current.officialRating,
                        current.genres.joinToString(" / ").ifBlank { null },
                        if (isDv) "杜比视界" else source?.videoStream?.videoRangeType,
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(meta, color = TextDim, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    // 有续播进度时双入口：继续播放 + 从头播放
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Button(onClick = { onPlay(current, source) },
                            modifier = Modifier.weight(1f).height(52.dp)) {
                            Text(
                                if (DetailLogic.hasResume(current))
                                    "▶ 继续播放 ${Ticks.formatDuration(current.playbackPositionTicks)}"
                                else "▶ 播放",
                                fontSize = 16.sp)
                        }
                        if (DetailLogic.hasResume(current)) {
                            Button(
                                onClick = { onPlay(DetailLogic.restartItem(current), source) },
                                modifier = Modifier.height(52.dp)) {
                                Text("↺ 从头播放", fontSize = 16.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    DetailToggleRow(api, current, onItemChanged = { item = it }) {
                        ActionChip("投屏", selected = false) { onCast(current, source) }
                    }
                    if (isDv) {
                        Spacer(Modifier.height(10.dp))
                        Text("杜比视界片源：将用 DV 内核播放（P7 自动转 P8.1）。投屏时能否点亮取决于接收电视。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    if (current.mediaSources.isNotEmpty()) {
                        Spacer(Modifier.height(20.dp))
                        Text(if (current.mediaSources.size > 1) "选择版本" else "资源版本",
                            color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.height(10.dp))
                        current.mediaSources.forEachIndexed { index, s ->
                            VersionCard(s, index,
                                selected = index == selectedSource,
                                selectable = current.mediaSources.size > 1) {
                                selectedSource = index
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    current.overview?.let {
                        Spacer(Modifier.height(10.dp))
                        Text("简介", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = TextDim, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                    PeopleRow(api, current.people, isTv)
                    SimilarRow(api, similar, isTv, onItem)
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

/** 详情页大号操作 Chip（收藏/已看/投屏）：TV 可聚焦，选中态高亮。 */
@Composable
private fun ActionChip(text: String, selected: Boolean, enabled: Boolean = true,
                       onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(24.dp))
            .background(if (selected) Accent else Surface2)
            .focusableClickable { if (enabled) onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(text, fontSize = 15.sp,
            color = when {
                !enabled -> TextDim
                selected -> Color.White
                else -> TextMain
            })
    }
}

/**
 * 收藏/已看切换行：点击立即乐观更新界面，服务器确认后以服务器状态为准，
 * 失败回滚到点击前状态并给出中文提示。trailing 放投屏等附加按钮。
 */
@Composable
private fun DetailToggleRow(api: EmbyApi, item: MediaItem,
                            onItemChanged: (MediaItem) -> Unit,
                            onPlayedChanged: () -> Unit = {},
                            trailing: @Composable () -> Unit = {}) {
    var busy by remember(item.id) { mutableStateOf(false) }
    var actionError by remember(item.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun toggleFavorite() {
        if (busy) return
        val before = item
        val target = !item.isFavorite
        busy = true; actionError = null
        onItemChanged(DetailLogic.applyFavorite(item, target))
        scope.launch {
            runCatching { api.setFavorite(item.id, target) }
                .onSuccess { confirmed ->
                    if (confirmed != target) {
                        onItemChanged(DetailLogic.applyFavorite(before, confirmed))
                    }
                }
                .onFailure {
                    onItemChanged(before)
                    actionError = "收藏操作失败，请检查服务器连接后重试"
                }
            busy = false
        }
    }

    fun togglePlayed() {
        if (busy) return
        val before = item
        val target = !item.played
        busy = true; actionError = null
        onItemChanged(DetailLogic.applyPlayed(item, target))
        scope.launch {
            runCatching { api.setPlayed(item.id, target) }
                .onSuccess { confirmed ->
                    if (confirmed != target) {
                        onItemChanged(DetailLogic.applyPlayed(before, confirmed))
                    }
                    onPlayedChanged()
                }
                .onFailure {
                    onItemChanged(before)
                    actionError = "已看操作失败，请检查服务器连接后重试"
                }
            busy = false
        }
    }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionChip(DetailLogic.favoriteLabel(item.isFavorite),
                selected = item.isFavorite, enabled = !busy) { toggleFavorite() }
            ActionChip(DetailLogic.playedLabel(item.played),
                selected = item.played, enabled = !busy) { togglePlayed() }
            trailing()
        }
        actionError?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Color(0xFFFF7A7A), fontSize = 13.sp)
        }
    }
}

/** 资源版本卡片：分辨率/动态范围/音频/大小/码率等徽章 + 流明细（选中时展开）。 */
@Composable
private fun VersionCard(source: MediaSource, index: Int, selected: Boolean,
                        selectable: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Accent.copy(alpha = 0.15f) else Surface1)
            // 单版本不可点：不抢遥控器焦点；多版本可聚焦切换
            .then(if (selectable) Modifier.focusableClickable(onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(source.name ?: "版本 ${index + 1}", color = TextMain,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (selected && selectable) {
                    Spacer(Modifier.width(10.dp))
                    Text("✓ 当前版本", color = Accent, fontSize = 13.sp)
                }
            }
            val badges = DetailLogic.sourceBadges(source)
            if (badges.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                badges.chunked(3).forEach { rowBadges ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowBadges.forEach { badge ->
                            Box(Modifier.clip(RoundedCornerShape(6.dp))
                                .background(Surface2)
                                .padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(badge, color = TextMain, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (selected) {
                source.streams.forEach { stream ->
                    Text(
                        listOfNotNull(
                            when (stream.type) {
                                "Video" -> "视频"; "Audio" -> "音频"
                                "Subtitle" -> "字幕"; else -> stream.type
                            },
                            stream.displayTitle ?: stream.codec?.uppercase(),
                            stream.language,
                            DetailLogic.formatBitrate(stream.bitRate).ifBlank { null },
                        ).joinToString(" · "),
                        color = TextDim, fontSize = 13.sp)
                }
            }
        }
    }
}

/** 演职员横行：头像/姓名/角色。纯展示不可聚焦（人物页是后续项），不抢遥控器焦点。 */
@Composable
private fun PeopleRow(api: EmbyApi, people: List<Person>, isTv: Boolean) {
    val display = DetailLogic.displayPeople(people)
    if (display.isEmpty()) return
    Spacer(Modifier.height(20.dp))
    Text("演职员", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(display) { person ->
            Column(Modifier.width(if (isTv) 110.dp else 92.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp)).background(Surface2),
                    contentAlignment = Alignment.Center) {
                    val url = api.personImageUrl(person)
                    if (url != null) {
                        SafeAsyncImage(url, person.name, Modifier.matchParentSize())
                    } else {
                        Text(person.name.take(1), color = TextDim, fontSize = 28.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(person.name, color = TextMain, fontSize = 13.sp,
                    fontWeight = FontWeight.Medium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                person.roleLabel?.let {
                    Text(it, color = TextDim, fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** 相似推荐横行：海报点进对应详情（可聚焦，遥控器可达）。 */
@Composable
private fun SimilarRow(api: EmbyApi, similar: List<MediaItem>, isTv: Boolean,
                       onItem: (MediaItem) -> Unit) {
    if (similar.isEmpty()) return
    Spacer(Modifier.height(20.dp))
    Text("相似推荐", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    Spacer(Modifier.height(10.dp))
    PosterRow(api, similar, isTv, contentPaddingDp = 0) { onItem(it) }
}

/** 电视剧详情页：季切换 + 集列表 + 继续观看定位到具体集。 */
@Composable
private fun SeriesDetailScreen(api: EmbyApi, series: MediaItem,
                               similar: List<MediaItem>, isTv: Boolean,
                               onPlay: (MediaItem, MediaSource?) -> Unit,
                               onCast: (MediaItem, MediaSource?) -> Unit,
                               onItem: (MediaItem) -> Unit,
                               onBack: () -> Unit) {
    // 收藏/已看状态本地乐观更新，不等整页重拉
    var seriesState by remember(series.id) { mutableStateOf(series) }
    var seasons by remember { mutableStateOf<List<MediaItem>?>(null) }
    var episodes by remember { mutableStateOf<List<MediaItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var selectedSeasonId by remember { mutableStateOf<String?>(null) }
    // 多版本集：点集后先选版本再播放/投屏
    var pendingEpisode by remember { mutableStateOf<Pair<MediaItem, Boolean>?>(null) }

    LaunchedEffect(series.id, reload) {
        error = null
        runCatching {
            val eps = api.episodes(series.id)
            val seas = runCatching { api.seasons(series.id) }.getOrDefault(emptyList())
            episodes = eps
            seasons = seas.ifEmpty {
                // 季接口失败时按集数据推导季列表，保证能选季
                eps.groupBy { it.seasonId ?: "s${it.parentIndexNumber}" }
                    .map { (sid, list) ->
                        MediaItem(id = sid, type = "Season",
                            name = list.first().seasonName
                                ?: "第 ${list.first().parentIndexNumber ?: 1} 季",
                            indexNumber = list.first().parentIndexNumber)
                    }.sortedBy { it.indexNumber ?: Int.MAX_VALUE }
            }
            if (selectedSeasonId == null) {
                val cont = SeriesLogic.pickContinueEpisode(eps)
                selectedSeasonId = cont?.seasonId
                    ?: seasons?.firstOrNull { (it.indexNumber ?: 0) > 0 }?.id
                    ?: seasons?.firstOrNull()?.id
            }
        }.onFailure { error = friendlyError(it) }
    }

    fun playEpisode(ep: MediaItem, cast: Boolean) {
        if (ep.mediaSources.size > 1) pendingEpisode = ep to cast
        else if (cast) onCast(ep, ep.mediaSources.firstOrNull())
        else onPlay(ep, ep.mediaSources.firstOrNull())
    }

    val eps = episodes
    val seas = seasons
    when {
        error != null -> ErrorBox(error!!) { reload++ }
        eps == null || seas == null -> LoadingBox()
        else -> {
            val continueEp = SeriesLogic.pickContinueEpisode(eps)
            val seasonEpisodes = eps.filter {
                it.seasonId == selectedSeasonId ||
                    (it.seasonId == null && "s${it.parentIndexNumber}" == selectedSeasonId)
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().aspectRatio(if (isTv) 21f / 9f else 16f / 9f)
                    .background(Surface2)) {
                    api.imageUrl(seriesState, "Backdrop", 1280)?.let {
                        SafeAsyncImage(it, seriesState.name, Modifier.matchParentSize())
                    }
                    TextButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
                        Text("‹ 返回", color = Color.White, fontSize = 16.sp)
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(seriesState.name, color = TextMain, fontSize = 26.sp,
                        fontWeight = FontWeight.Bold)
                    val meta = listOfNotNull(
                        seriesState.productionYear?.toString(),
                        seriesState.communityRating?.let { "★ %.1f".format(it) },
                        if (seas.isNotEmpty()) "共 ${seas.size} 季" else null,
                        if (eps.isNotEmpty()) "共 ${eps.size} 集" else null,
                        seriesState.unplayedItemCount?.takeIf { it > 0 }?.let { "未看 $it 集" },
                        seriesState.officialRating,
                        seriesState.genres.joinToString(" / ").ifBlank { null },
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(meta, color = TextDim, fontSize = 14.sp)
                    }
                    if (continueEp != null) {
                        Spacer(Modifier.height(18.dp))
                        // 继续观看集有进度时双入口：继续观看 + 从头播放该集
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Button(onClick = { playEpisode(continueEp, cast = false) },
                                modifier = Modifier.weight(1f).height(52.dp)) {
                                val label = episodeLabel(continueEp)
                                Text(
                                    if (DetailLogic.hasResume(continueEp))
                                        "▶ 继续观看 $label ${Ticks.formatDuration(continueEp.playbackPositionTicks)}"
                                    else "▶ 播放 $label",
                                    fontSize = 16.sp)
                            }
                            if (DetailLogic.hasResume(continueEp)) {
                                Button(
                                    onClick = {
                                        playEpisode(DetailLogic.restartItem(continueEp),
                                            cast = false)
                                    },
                                    modifier = Modifier.height(52.dp)) {
                                    Text("↺ 从头播放", fontSize = 16.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    DetailToggleRow(api, seriesState,
                        onItemChanged = { seriesState = it },
                        // 整剧标已看/取消后重拉集列表，集的已看标记同步刷新
                        onPlayedChanged = { reload++ }) {
                        if (continueEp != null) {
                            ActionChip("投屏", selected = false) {
                                playEpisode(continueEp, cast = true)
                            }
                        }
                    }
                    seriesState.overview?.let {
                        Spacer(Modifier.height(18.dp))
                        Text(it, color = TextDim, fontSize = 15.sp, lineHeight = 22.sp,
                            maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    PeopleRow(api, seriesState.people, isTv)
                    Spacer(Modifier.height(22.dp))
                    Text("选集", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(seas) { season ->
                            Chip(season.name.ifBlank { "第 ${season.indexNumber ?: ""} 季" },
                                season.id == selectedSeasonId) {
                                selectedSeasonId = season.id
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (seasonEpisodes.isEmpty()) {
                        Text("这一季还没有集", color = TextDim, fontSize = 14.sp)
                    }
                    seasonEpisodes.forEach { ep ->
                        EpisodeRow(api, ep, isTv) { playEpisode(ep, cast = false) }
                        Spacer(Modifier.height(10.dp))
                    }
                    SimilarRow(api, similar, isTv, onItem)
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }

    pendingEpisode?.let { (ep, cast) ->
        // 版本条目遥控器可聚焦，打开时焦点先落第一条
        val firstVersionFocus = remember(ep.id) { FocusRequester() }
        AlertDialog(
            onDismissRequest = { pendingEpisode = null },
            title = { Text("选择版本 · ${episodeLabel(ep)}") },
            text = {
                LaunchedEffect(ep.id) {
                    runCatching { firstVersionFocus.requestFocus() }
                }
                Column {
                    ep.mediaSources.forEachIndexed { index, source ->
                        val badges = DetailLogic.sourceBadges(source)
                        DialogChoiceRow(
                            listOfNotNull(source.name ?: "版本 ${index + 1}",
                                badges.joinToString(" · ").ifBlank { null })
                                .joinToString("  "),
                            selected = false,
                            requester = if (index == 0) firstVersionFocus else null,
                        ) {
                            pendingEpisode = null
                            if (cast) onCast(ep, source) else onPlay(ep, source)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingEpisode = null }) { Text("取消") }
            },
        )
    }
}

private fun episodeLabel(ep: MediaItem): String {
    val s = ep.parentIndexNumber?.let { "S$it" } ?: ""
    val e = ep.indexNumber?.let { "E$it" } ?: ""
    return listOf(s + e, ep.name).filter { it.isNotBlank() }.joinToString(" ")
}

@Composable
private fun EpisodeRow(api: EmbyApi, ep: MediaItem, isTv: Boolean, onClick: () -> Unit) {
    FocusableCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(if (isTv) 190.dp else 140.dp).aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp)).background(Surface2)) {
                api.imageUrl(ep, "Primary", 480)?.let {
                    SafeAsyncImage(it, ep.name, Modifier.matchParentSize())
                }
                if (ep.progressFraction > 0f && !ep.played) {
                    LinearProgressIndicator(
                        progress = { ep.progressFraction },
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                        color = Accent, trackColor = Color.Black.copy(alpha = 0.5f),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(
                        ep.indexNumber?.let { "第 $it 集" },
                        ep.name.ifBlank { null },
                    ).joinToString(" · "),
                    color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(
                    Ticks.formatDuration(ep.runTimeTicks).ifBlank { null },
                    if (ep.played) "✓ 已看" else null,
                    if (!ep.played && ep.progressFraction > 0f)
                        "看到 ${(ep.progressFraction * 100).toInt()}%" else null,
                    ep.communityRating?.let { "★ %.1f".format(it) },
                ).joinToString("  ·  ")
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(meta, color = if (ep.played) Accent else TextDim, fontSize = 13.sp)
                }
                ep.overview?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = TextDim, fontSize = 13.sp, lineHeight = 18.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun SearchScreen(api: EmbyApi, isTv: Boolean, onItem: (MediaItem) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text("搜索", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, label = { Text("片名") },
                singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Button(onClick = {
                busy = true
                scope.launch {
                    error = null
                    runCatching { results = api.search(query) }
                        .onFailure { error = friendlyError(it) }
                    busy = false
                }
            }, enabled = query.isNotBlank() && !busy) { Text("搜索") }
        }
        Spacer(Modifier.height(16.dp))
        error?.let { Text(it, color = Color(0xFFFF7A7A), fontSize = 14.sp); Spacer(Modifier.height(12.dp)) }
        if (busy) LoadingBox()
        else LazyVerticalGrid(GridCells.Adaptive(if (isTv) 170.dp else 104.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(results) { item -> PosterCard(item, api.imageUrl(item), isTv, fillWidth = true) { onItem(item) } }
        }
    }
}

@Composable
fun SettingsScreen(session: ServerSession, isTv: Boolean, onLogout: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val playerSettings = remember { PlayerSettings(context) }
    var autoPlayNext by remember { mutableStateOf(playerSettings.autoPlayNext) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("设置", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        // 纯展示卡片不可聚焦，遥控器焦点只落在有动作的按钮上
        StaticCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("服务器", color = TextDim, fontSize = 13.sp)
                Text(session.serverUrl, color = TextMain, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text("账号", color = TextDim, fontSize = 13.sp)
                Text(session.userName, color = TextMain, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text("设备类型", color = TextDim, fontSize = 13.sp)
                Text(if (isTv) "Android TV" else "手机/平板", color = TextMain, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("播放内核", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("普通片子用 mpv 内核；杜比视界片子自动切换 DV 内核（P7 转 P8.1），App 内播放不跳转。",
                    color = TextDim, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动连播", color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text("一集播完弹出「下一集」卡片，倒计时后自动播放下一集（可跨季）；关闭后播完直接返回。",
                        color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                Switch(checked = autoPlayNext, onCheckedChange = {
                    autoPlayNext = it
                    playerSettings.autoPlayNext = it
                })
            }
        }
        Spacer(Modifier.height(16.dp))
        UpdateSettingsCard()
        Spacer(Modifier.height(24.dp))
        Button(onClick = onLogout, modifier = Modifier.height(50.dp)) {
            Text("退出登录", fontSize = 16.sp)
        }
    }
}
