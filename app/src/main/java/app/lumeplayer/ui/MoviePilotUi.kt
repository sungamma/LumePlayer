package app.lumeplayer.ui

import android.widget.Toast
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.MoviePilotApi
import app.lumeplayer.data.MoviePilotConfig
import app.lumeplayer.data.MoviePilotLogic
import app.lumeplayer.data.MoviePilotStore
import app.lumeplayer.data.MpDownloadTask
import app.lumeplayer.data.MpMedia
import app.lumeplayer.data.MpSubscribe
import app.lumeplayer.data.MpTorrent
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private fun posterUrl(path: String): String = when {
    path.isBlank() -> ""
    path.startsWith("http") -> path
    else -> "https://image.tmdb.org/t/p/w342$path"
}

/** 设置里的 MoviePilot 卡片：地址 + API Key 加密保存，可测连接。 */
@Composable
fun MoviePilotSettingsCard(isTv: Boolean) {
    val context = LocalContext.current
    val store = remember { MoviePilotStore(context) }
    var baseUrl by remember { mutableStateOf(store.load().baseUrl) }
    var apiKey by remember { mutableStateOf(store.load().apiKey) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Surface1).padding(16.dp)
    ) {
        Text("MoviePilot 找片下载", color = TextMain, fontSize = 17.sp,
            fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("填 NAS 上 MoviePilot 的地址和 API Key（设置里的 API_TOKEN）。" +
            "找片页搜片订阅或挑资源，MoviePilot 下载整理后自动入库 Emby。" +
            "API Key 权限大，只存本机加密存储，不随配置同步。",
            color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        // 与其他输入框完全统一：同圆角/配色，不加 tvFocusHighlight
        // （那会变 28dp 药丸+4dp 粗边框+放大，和别处不一致）
        OutlinedTextField(baseUrl, { baseUrl = it }, singleLine = true,
            label = { Text("MoviePilot 地址") },
            placeholder = { Text("http://192.168.1.10:3000") },
            colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(apiKey, { apiKey = it }, singleLine = true,
            label = { Text("API Key") }, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(modifier = Modifier.weight(1f).tvFocusHighlight(),
                enabled = !busy,
                onClick = {
                    val config = MoviePilotConfig(baseUrl, apiKey)
                    val error = MoviePilotLogic.validate(config)
                    if (error != null) { status = error; return@Button }
                    store.save(config)
                    status = "已保存，去「找片」页搜片吧"
                }) { Text("保存", maxLines = 1, softWrap = false) }
            Button(modifier = Modifier.weight(1f).tvFocusHighlight(),
                enabled = !busy,
                onClick = {
                    val config = MoviePilotConfig(baseUrl, apiKey)
                    val error = MoviePilotLogic.validate(config)
                    if (error != null) { status = error; return@Button }
                    busy = true; status = "连接中…"
                    scope.launch {
                        status = runCatching {
                            MoviePilotApi(config).testConnection()
                        }.getOrElse { "连接失败：${it.message}" }
                        if (status == "连接成功") store.save(config)
                        busy = false
                    }
                }) { Text("测试连接", maxLines = 1, softWrap = false) }
        }
        if (status.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(status, color = Accent, fontSize = 13.sp)
        }
    }
}

/** 找片页：搜片海报墙 / 我的订阅 / NAS 下载任务，TV 焦点可达。 */
@Composable
fun MoviePilotScreen(isTv: Boolean) {
    val context = LocalContext.current
    val config = remember { MoviePilotStore(context).load() }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var tab by remember { mutableStateOf(0) } // 0找片 1订阅 2下载任务
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MpMedia>>(emptyList()) }
    var subscribes by remember { mutableStateOf<List<MpSubscribe>>(emptyList()) }
    var tasks by remember { mutableStateOf<List<MpDownloadTask>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf<MpMedia?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    var existingPrompt by remember { mutableStateOf<List<MpMedia>>(emptyList()) }

    // 搜片后逐条检测库里已有（v3 搜索结果不带 exist）：
    // 结果先显示，检测回来更新角标；有已有的弹出提示，
    // 避免重复订阅/下载。检测失败不阻断找片。
    fun checkExisting(found: List<MpMedia>) {
        if (found.isEmpty()) return
        scope.launch {
            val checked = coroutineScope {
                found.map { media ->
                    async {
                        val exists = runCatching {
                            MoviePilotApi(config).checkInLibrary(media)
                        }.getOrDefault(media.inLibrary)
                        media.copy(inLibrary = exists)
                    }
                }.awaitAll()
            }
            // 只更新仍是这一批结果时，避免旧检测覆盖新搜索
            if (results.map { it.tmdbId to it.type } ==
                found.map { it.tmdbId to it.type }) {
                results = checked
                detail?.let { current ->
                    checked.firstOrNull {
                        it.tmdbId == current.tmdbId &&
                            it.type == current.type
                    }?.let { detail = it }
                }
                val existing = checked.filter { it.inLibrary }
                if (existing.isNotEmpty()) {
                    existingPrompt = existing
                    message = "库里已有 ${existing.size} 部：" +
                        existing.joinToString("、") { it.title } +
                        "，已标在海报上，订阅/下载前请确认"
                }
            }
        }
    }

    fun runSearch() {
        searchJob?.cancel()
        searchJob = scope.launch {
            loading = true; message = ""
            runCatching {
                MoviePilotApi(config).searchMedia(query.trim())
            }.onSuccess {
                results = it
                if (it.isEmpty()) message = "没搜到，换个片名试试"
                else checkExisting(it)
            }.onFailure {
                message = "搜索失败：${it.message}"
            }
            loading = false
        }
    }

    fun refreshSubscribes() {
        scope.launch {
            runCatching { MoviePilotApi(config).subscribes() }
                .onSuccess { subscribes = it }
                .onFailure { message = "订阅列表失败：${it.message}" }
        }
    }

    fun refreshTasks() {
        scope.launch {
            runCatching { MoviePilotApi(config).downloads() }
                .onSuccess { tasks = it }
                .onFailure { message = "下载任务失败：${it.message}" }
        }
    }

    LaunchedEffect(tab) {
        if (tab == 1) refreshSubscribes()
        if (tab == 2) refreshTasks()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("找片", color = TextMain, fontSize = 26.sp,
            fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (!config.configured) {
            Text("还没配置 MoviePilot：去 设置 → 网络与代理 里填地址和 API Key。",
                color = TextDim, fontSize = 15.sp)
            return@Column
        }
        // 页签等宽分摊 + 刷新固定窄宽：窄屏右上角「刷新」不再被裁切
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            listOf("搜片订阅", "我的订阅", "下载任务").forEachIndexed { i, label ->
                val selected = tab == i
                Box(
                    Modifier.weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) Accent
                            else Surface1)
                        .focusableClickable { tab = i }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, maxLines = 1, softWrap = false,
                        color = if (selected) Color.White else TextMain,
                        fontSize = 14.sp)
                }
            }
            if (tab > 0) {
                TextButton(
                    modifier = Modifier.width(64.dp).tvFocusHighlight(),
                    contentPadding = androidx.compose.foundation.layout
                        .PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    onClick = {
                        if (tab == 1) refreshSubscribes() else refreshTasks()
                    }) { Text("刷新", maxLines = 1, softWrap = false) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (message.isNotBlank()) {
            Text(message, color = Accent, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
        }
        when (tab) {
            0 -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(query, { query = it }, singleLine = true,
                        label = { Text("片名 / 剧名") }, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Button(modifier = Modifier.tvFocusHighlight(),
                        enabled = query.isNotBlank() && !loading,
                        onClick = { runSearch() }) { Text("搜索", maxLines = 1, softWrap = false) }
                }
                Spacer(Modifier.height(12.dp))
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(10.dp))
                        Text("搜索中…", color = TextDim, fontSize = 14.sp)
                    }
                } else if (results.isEmpty()) {
                    Text("搜到片后点海报：可一键订阅自动下载，也可手动挑资源。" +
                        "标「库里已有」的是 Emby 里已经有的。",
                        color = TextDim, fontSize = 13.sp)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isTv) 6 else 3),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(results, key = { "${it.tmdbId}-${it.type}" }) { media ->
                            Column(Modifier.focusableClickable { detail = media }) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(0.68f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Surface1)
                                ) {
                                    SafeAsyncImage(posterUrl(media.poster),
                                        media.title, Modifier.fillMaxSize())
                                    if (media.inLibrary) {
                                        Text("库里已有", color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .background(Accent,
                                                    RoundedCornerShape(8.dp))
                                                .padding(horizontal = 7.dp,
                                                    vertical = 3.dp))
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                // 年份首字曾被卡片圆角裁切：文字留横向内边距
                                Text(media.title, color = TextMain,
                                    fontSize = 13.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp))
                                Text("${media.year} · ${media.type}" +
                                    if (media.rating > 0)
                                        " · ★${"%.1f".format(media.rating)}" else "" +
                                    if (media.inLibrary) " · 库里已有" else "",
                                    color = if (media.inLibrary) Accent
                                        else TextDim,
                                    fontSize = 11.sp,
                                    maxLines = 1, softWrap = false,
                                    modifier = Modifier.padding(horizontal = 4.dp))
                            }
                        }
                    }
                }
            }
            1 -> {
                if (subscribes.isEmpty()) {
                    Text("还没有订阅。在「搜片订阅」里搜片点订阅。",
                        color = TextDim, fontSize = 14.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subscribes, key = { it.id }) { sub ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Surface1).padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(sub.name, color = TextMain,
                                        fontSize = 15.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text("${sub.year} · ${sub.type}",
                                        color = TextDim, fontSize = 12.sp)
                                }
                                Text(MoviePilotLogic.subscribeStateText(sub.state),
                                    color = Accent, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            else -> {
                if (tasks.isEmpty()) {
                    Text("NAS 上没有正在下载的任务。",
                        color = TextDim, fontSize = 14.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tasks, key = { it.hash }) { task ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Surface1).padding(14.dp)
                            ) {
                                Text(task.title, color = TextMain,
                                    fontSize = 14.sp, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { task.progress.toFloat() },
                                    modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${(task.progress * 100).toInt()}%" +
                                        " · ${MoviePilotLogic.formatSize(task.sizeBytes)}" +
                                        if (task.speedBytes > 0)
                                            " · ${MoviePilotLogic.formatSize(task.speedBytes)}/s"
                                        else "" +
                                        if (task.state.isNotBlank())
                                            " · ${task.state}" else "",
                                        color = TextDim, fontSize = 12.sp,
                                        modifier = Modifier.weight(1f))
                                    TextButton(
                                        modifier = Modifier.tvFocusHighlight(),
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    MoviePilotApi(config)
                                                        .pauseDownload(task.hash)
                                                }.onSuccess {
                                                    toast("已暂停"); refreshTasks()
                                                }.onFailure {
                                                    toast("暂停失败：${it.message}")
                                                }
                                            }
                                        }) { Text("暂停", maxLines = 1,
                                            softWrap = false) }
                                    TextButton(
                                        modifier = Modifier.tvFocusHighlight(),
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    MoviePilotApi(config)
                                                        .resumeDownload(task.hash)
                                                }.onSuccess {
                                                    toast("已继续"); refreshTasks()
                                                }.onFailure {
                                                    toast("继续失败：${it.message}")
                                                }
                                            }
                                        }) { Text("继续", maxLines = 1,
                                            softWrap = false) }
                                    TextButton(
                                        modifier = Modifier.tvFocusHighlight(),
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    MoviePilotApi(config)
                                                        .deleteDownload(task.hash)
                                                }.onSuccess {
                                                    toast("已删除"); refreshTasks()
                                                }.onFailure {
                                                    toast("删除失败：${it.message}")
                                                }
                                            }
                                        }) { Text("删除", maxLines = 1,
                                            softWrap = false,
                                            color = Color(0xFFE57373)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (existingPrompt.isNotEmpty()) {
        GlassAlertDialog(
            onDismissRequest = { existingPrompt = emptyList() },
            title = { Text("库里已有") },
            text = {
                Text("以下 ${existingPrompt.size} 部在媒体库里已经有了，" +
                    "已在海报上标「库里已有」：\n" +
                    existingPrompt.joinToString("\n") {
                        "• 《${it.title}》" +
                            if (it.year.isNotBlank())
                                "（${it.year}）" else ""
                    } +
                    "\n\n订阅或下载前请确认，避免重复下载。")
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = { existingPrompt = emptyList() }) {
                    Text("知道了", maxLines = 1, softWrap = false)
                }
            },
        )
    }

    detail?.let { media ->
        MpDetailDialog(
            media = media,
            config = config,
            onDismiss = { detail = null },
            onSubscribed = { toast(it); refreshSubscribes() },
            onDownloaded = { toast(it) },
        )
    }
}

@Composable
private fun MpDetailDialog(
    media: MpMedia,
    config: MoviePilotConfig,
    onDismiss: () -> Unit,
    onSubscribed: (String) -> Unit,
    onDownloaded: (String) -> Unit,
) {
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var busy by remember { mutableStateOf(false) }
    var torrents by remember { mutableStateOf<List<MpTorrent>?>(null) }
    var error by remember { mutableStateOf("") }
    var torrentJob by remember { mutableStateOf<Job?>(null) }
    // 防误点：订阅/挑资源下载都先弹确认，确认后才真正下发
    var confirmSubscribe by remember { mutableStateOf(false) }
    var confirmTorrent by remember { mutableStateOf<MpTorrent?>(null) }

    GlassAlertDialog(
        onDismissRequest = { torrentJob?.cancel(); onDismiss() },
        title = { Text("${media.title}（${media.year}）") },
        text = {
            Column {
                Text("${media.type}" +
                    if (media.inLibrary) " · 库里已有" else "",
                    color = if (media.inLibrary) Accent else TextDim,
                    fontSize = 13.sp,
                    fontWeight = if (media.inLibrary)
                        FontWeight.Bold else FontWeight.Normal)
                if (media.inLibrary) {
                    Spacer(Modifier.height(8.dp))
                    Text("⚠ 库里已有这部片，订阅或下载前请确认，" +
                        "避免重复下载。",
                        color = Color.White, fontSize = 13.sp,
                        modifier = Modifier.fillMaxWidth()
                            .background(Accent, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp))
                }
                if (media.overview.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(media.overview, color = TextMain, fontSize = 13.sp,
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(modifier = Modifier.weight(1f).tvFocusHighlight(),
                        enabled = !busy,
                        onClick = { confirmSubscribe = true }
                        ) { Text("订阅下载", maxLines = 1, softWrap = false) }
                    Button(modifier = Modifier.weight(1f).tvFocusHighlight(),
                        enabled = !busy,
                        onClick = {
                            busy = true; error = ""
                            torrentJob = scope.launch {
                                runCatching {
                                    MoviePilotApi(config).searchTorrents(media)
                                }.onSuccess { torrents = it }
                                    .onFailure {
                                        error = "搜资源失败：${it.message}"
                                    }
                                busy = false
                            }
                        }) { Text("搜索资源", maxLines = 1, softWrap = false) }
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Spacer(Modifier.width(10.dp))
                        Text("处理中，搜资源跨站可能要几十秒…",
                            color = TextDim, fontSize = 13.sp)
                        TextButton(modifier = Modifier.tvFocusHighlight(),
                            onClick = {
                                torrentJob?.cancel(); busy = false
                            }) { Text("取消", maxLines = 1, softWrap = false) }
                    }
                }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = Color(0xFFE57373), fontSize = 13.sp)
                }
                torrents?.let { list ->
                    Spacer(Modifier.height(10.dp))
                    if (list.isEmpty()) {
                        Text("没搜到资源，可以改用订阅等它自动找。",
                            color = TextDim, fontSize = 13.sp)
                    } else {
                        LazyColumn(
                            Modifier.height(320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(list) { torrent ->
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Surface1)
                                        .focusableClickable {
                                            confirmTorrent = torrent
                                        }
                                        .padding(10.dp)
                                ) {
                                    Text(torrent.title, color = TextMain,
                                        fontSize = 12.sp, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(
                                            torrent.siteName.takeIf { it.isNotBlank() },
                                            MoviePilotLogic.formatSize(torrent.sizeBytes)
                                                .takeIf { it.isNotBlank() },
                                            "做种 ${torrent.seeders}",
                                            if (torrent.free) "免费" else null,
                                        ).joinToString(" · "),
                                        color = TextDim, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(modifier = Modifier.tvFocusHighlight(),
                onClick = { torrentJob?.cancel(); onDismiss() }) {
                Text("关闭", maxLines = 1, softWrap = false)
            }
        },
    )

    if (confirmSubscribe) {
        val cancelFocus = remember {
            androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(80)
            runCatching { cancelFocus.requestFocus() }
        }
        GlassAlertDialog(
            onDismissRequest = { confirmSubscribe = false },
            title = { Text("确认订阅下载？") },
            text = { Text(
                (if (media.inLibrary)
                    "⚠ 库里已有这部片，确定还要订阅下载吗？\n\n" else "") +
                "将订阅《${media.title}》" +
                if (media.year.isNotBlank()) "（${media.year}）" else "" +
                "，MoviePilot 会自动找资源下载到 NAS 并入库。") },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = {
                        confirmSubscribe = false
                        busy = true
                        scope.launch {
                            runCatching {
                                MoviePilotApi(config).subscribe(media)
                            }.onSuccess { onSubscribed(it); onDismiss() }
                                .onFailure {
                                    error = it.message ?: "订阅失败" }
                            busy = false
                        }
                    }) { Text("订阅下载", maxLines = 1, softWrap = false) }
            },
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight()
                    .focusRequester(cancelFocus),
                    onClick = { confirmSubscribe = false }) {
                    Text("取消", maxLines = 1, softWrap = false) }
            })
    }
    confirmTorrent?.let { torrent ->
        val cancelFocus = remember {
            androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(torrent) {
            kotlinx.coroutines.delay(80)
            runCatching { cancelFocus.requestFocus() }
        }
        GlassAlertDialog(
            onDismissRequest = { confirmTorrent = null },
            title = { Text("确认下载这个资源？") },
            text = { Text(
                (if (media.inLibrary)
                    "⚠ 库里已有这部片，确定还要下载吗？\n\n" else "") +
                torrent.title + "\n" + listOfNotNull(
                torrent.siteName.takeIf { it.isNotBlank() },
                MoviePilotLogic.formatSize(torrent.sizeBytes)
                    .takeIf { it.isNotBlank() },
                "做种 ${torrent.seeders}",
                if (torrent.free) "免费" else null,
            ).joinToString(" · ")) },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = {
                        confirmTorrent = null
                        scope.launch {
                            runCatching {
                                MoviePilotApi(config)
                                    .downloadTorrent(torrent)
                            }.onSuccess {
                                onDownloaded(it); onDismiss()
                            }.onFailure {
                                error = it.message ?: "添加下载失败"
                            }
                        }
                    }) { Text("开始下载", maxLines = 1, softWrap = false) }
            },
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight()
                    .focusRequester(cancelFocus),
                    onClick = { confirmTorrent = null }) {
                    Text("取消", maxLines = 1, softWrap = false) }
            })
    }
}

