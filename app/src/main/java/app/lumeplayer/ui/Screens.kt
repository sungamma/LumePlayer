@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.lumeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.CollectionLogic
import app.lumeplayer.data.DetailLogic
import app.lumeplayer.data.DownloadManager
import app.lumeplayer.data.DownloadLogic
import app.lumeplayer.data.DownloadStatus
import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.LibraryFilter
import app.lumeplayer.data.LibraryPaging
import app.lumeplayer.data.LibraryQuery
import app.lumeplayer.data.LibrarySort
import app.lumeplayer.data.LibraryView
import app.lumeplayer.data.HomeLogic
import app.lumeplayer.data.HomeSection
import app.lumeplayer.data.HomeSectionConfigLogic
import app.lumeplayer.data.HistoryEntry
import app.lumeplayer.data.HistoryLogic
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.Person
import app.lumeplayer.data.QuickMenuLogic
import app.lumeplayer.data.ResumeLogic
import app.lumeplayer.data.SelectionLogic
import app.lumeplayer.data.ProxyConfig
import app.lumeplayer.data.ProxyLogic
import app.lumeplayer.data.SharedHttp
import app.lumeplayer.data.WatchlistLogic
import app.lumeplayer.data.DisplayLogic
import app.lumeplayer.data.LibraryVisibilityLogic
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.QualityLogic
import app.lumeplayer.data.NetworkIdentityLogic
import app.lumeplayer.data.SkipLogic
import app.lumeplayer.data.SubtitleStyleLogic
import app.lumeplayer.data.SubtitleChoice
import app.lumeplayer.data.SubtitleChoiceLogic
import app.lumeplayer.data.SearchHistoryStore
import app.lumeplayer.data.SearchLogic
import app.lumeplayer.data.SeriesLogic
import app.lumeplayer.data.ServerSession
import app.lumeplayer.data.SavedServer
import app.lumeplayer.data.AggregateLogic
import app.lumeplayer.CrashLog
import app.lumeplayer.data.Ticks
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 错误只给用户看简短中文提示，原始异常/JSON 不上屏。 */
internal fun friendlyError(e: Throwable): String = when (e) {
    is EmbyApi.ApiException -> if (e.code == 401 || e.code == 403)
        "登录已失效，请重新登录" else "加载失败，请检查服务器连接后重试"
    else -> "加载失败，请检查服务器连接后重试"
}

@Composable
private fun LoadingBox(kind: SkeletonKind = SkeletonKind.PosterGrid) {
    // 按页真实排版的骨架（延迟250ms显示防闪现，单共享呼吸不卡顿；
    // 动画增强关时静态）。kind 必须与所在页真实布局对应。
    Box(Modifier.fillMaxSize()) {
        DelayedSkeleton(kind, rememberIsTv())
    }
}

/** 设置页分组标题：图标 + 分组名，设置项按类整理不堆成一长串。 */
@Composable
private fun SettingsSection(icon: ImageVector, title: String) {
    Row(Modifier.padding(top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(Accent.copy(alpha = 0.15f),
                RoundedCornerShape(10.dp)).padding(7.dp)) {
            Icon(icon, title, tint = Accent,
                modifier = Modifier.width(20.dp).height(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(title, color = TextMain, fontSize = 17.sp,
            fontWeight = FontWeight.Bold)
    }
}

/** Material 3 规范开关配色，全设置页统一。 */
@Composable
fun LumeSwitch(checked: Boolean,
                       onCheckedChange: (Boolean) -> Unit,
                       enabled: Boolean = true) {
    Switch(checked = checked, onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = Modifier.tvFocusHighlight(
            androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
        colors = SwitchDefaults.colors(
            checkedTrackColor = Accent,
            checkedThumbColor = Color.White,
            uncheckedTrackColor = Surface2,
            uncheckedThumbColor = TextDim,
            uncheckedBorderColor = TextDim.copy(alpha = 0.5f),
        ))
}

@Composable
private fun ErrorBox(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Text(message, color = TextDim, fontSize = 15.sp)
        Spacer(Modifier.height(16.dp))
        Button(modifier = Modifier.tvFocusHighlight(), onClick = onRetry) { Text("重试") }
    }
}

@Composable
fun LoginScreen(onLoggedIn: (ServerSession) -> Unit,
                title: String = "LumePlayer",
                subtitle: String = "连接你的 Emby / Jellyfin 服务器",
                submitLabel: String = "登录",
                onCancel: (() -> Unit)? = null,
                // 非空时显示「账号登录（同步配置）」入口：登录同步
                // 账号自动下载服务器列表导入后回调（直接进首页）
                onSyncImported: (() -> Unit)? = null,
                // 扫码配置登录成功回调（带备注名）；为空走 onLoggedIn
                onPairLoggedIn: ((ServerSession, String?) -> Unit)? = null) {
    var accountMode by remember { mutableStateOf(false) }
    var showPairing by remember { mutableStateOf(false) }
    var pairHint by remember { mutableStateOf<String?>(null) }
    var server by remember { mutableStateOf("") }
    // 协议切换（自动/https/http）+ 端口单独框：TV 上不用打
    // 「https://」和冒号；地址写全时自动拆出协议/端口填入
    var protocolChoice by remember {
        mutableStateOf(app.lumeplayer.data.ServerAddressLogic.CHOICE_AUTO) }
    var portText by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val context = androidx.compose.ui.platform.LocalContext.current
    val isTv = rememberIsTv()
    val keyboard = LocalSoftwareKeyboardController.current
    // TV 遥控器焦点链显式串好：服务器→用户名→密码→登录(→取消)，
    // 上下键逐项走，不靠空间搜索猜（此前密码框下键到不了登录按钮：
    // 按钮在字段为空时 enabled=false，禁用控件不可聚焦被直接跳过）。
    val serverFocus = remember { FocusRequester() }
    val portFocus = remember { FocusRequester() }
    val userFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { serverFocus.requestFocus() } }

    fun submit() {
        if (busy) return
        // 按钮始终可聚焦，校验放点击时：缺哪项提示并把焦点送回那项
        when {
            server.isBlank() -> {
                error = "请填写服务器地址"
                runCatching { serverFocus.requestFocus() }
                return
            }
            user.isBlank() -> {
                error = "请填写用户名"
                runCatching { userFocus.requestFocus() }
                return
            }
        }
        busy = true; error = null
        scope.launch {
            runCatching { EmbyApi(null).login(
                server, protocolChoice, portText, user, password) }
                .onSuccess(onLoggedIn)
                .onFailure {
                    error = "登录失败，请检查服务器地址和账号密码"
                    busy = false
                }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(if (accountMode) "登录同步账号，自动同步服务器地址"
            else subtitle, color = TextDim, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        if (onSyncImported != null) {
            // 两种登录分清楚：服务器登录=直连一台 Emby/Jellyfin；
            // 账号登录=登录同步账号拉回已同步的全部服务器
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("服务器登录", selected = !accountMode) {
                    accountMode = false
                }
                Chip("账号登录（同步配置）", selected = accountMode) {
                    accountMode = true
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        // 表单限宽居中：TV 上不再横贯全屏（此前 fillMaxWidth().width(420)
        // 里 fillMaxWidth 先占满，width 失效）。TV 略宽些适配远距离观看。
        Column(Modifier.widthIn(max = if (isTv) 560.dp else 420.dp)
            .fillMaxWidth()) {
            if (accountMode && onSyncImported != null) {
                SyncAccountLoginForm(onImported = onSyncImported)
                return@Column
            }
            // 协议切换：自动=域名优先 https、本地/IP 优先 http，
            // 不通自动试另一个；手选则先试选的
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("协议", color = TextDim, fontSize = 13.sp)
                Chip("自动", selected = protocolChoice ==
                    app.lumeplayer.data.ServerAddressLogic.CHOICE_AUTO) {
                    protocolChoice =
                        app.lumeplayer.data.ServerAddressLogic.CHOICE_AUTO }
                Chip("https", selected = protocolChoice == "https") {
                    protocolChoice = "https" }
                Chip("http", selected = protocolChoice == "http") {
                    protocolChoice = "http" }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(server, { input ->
                    // 地址写全自动解析：https://域名：5443 → 协议/端口
                    // 填入对应控件，地址框只留主机（中文冒号也认）
                    val parsed = app.lumeplayer.data
                        .ServerAddressLogic.parse(input)
                    if (parsed.scheme != null || parsed.port != null) {
                        if (parsed.scheme != null)
                            protocolChoice = parsed.scheme
                        if (parsed.port != null)
                            portText = parsed.port.toString()
                        server = parsed.host + parsed.path
                    } else server = input
                }, label = { Text("服务器地址") },
                    placeholder = { Text("192.168.1.10 或域名") },
                    singleLine = true,
                    colors = lumeTextFieldColors(),
                    shape = LumeTextFieldShape,
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            runCatching { portFocus.requestFocus() } }),
                    modifier = Modifier.weight(1f)
                        .focusRequester(serverFocus)
                        .focusProperties { down = userFocus })
                OutlinedTextField(portText, { input ->
                    portText = input.filter { it.isDigit() }.take(5)
                }, label = { Text("端口") },
                    placeholder = { Text("8096") }, singleLine = true,
                    colors = lumeTextFieldColors(),
                    shape = LumeTextFieldShape,
                    keyboardOptions = KeyboardOptions(
                        keyboardType =
                            androidx.compose.ui.text.input.KeyboardType.Number,
                        imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            runCatching { userFocus.requestFocus() } }),
                    modifier = Modifier.width(110.dp)
                        .focusRequester(portFocus)
                        .focusProperties { down = userFocus })
            }
            Text("端口留空默认 8096；地址也可直接写全，" +
                "如 https://域名:5443，会自动拆分。",
                color = TextDim, fontSize = 12.sp)
            if (server.isNotBlank() &&
                PlayerSettings(context).cleartextWarning &&
                (protocolChoice == "http" ||
                    (protocolChoice ==
                        app.lumeplayer.data.ServerAddressLogic
                            .CHOICE_AUTO &&
                        app.lumeplayer.data.ServerAddressLogic
                            .isLocalHost(app.lumeplayer.data
                                .ServerAddressLogic.parse(server).host)))) {
                Spacer(Modifier.height(8.dp))
                Text("⚠ 这是 http 明文连接：局域网可用；公网建议用 " +
                    "https 或 VPN，避免账号密码被窃听。",
                    color = Color(0xFFFFC46B), fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(user, { user = it }, label = { Text("用户名") },
                singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(
                    onNext = { runCatching { passwordFocus.requestFocus() } }),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(userFocus)
                    .focusProperties {
                        up = serverFocus; down = passwordFocus
                    })
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(password, { password = it }, label = { Text("密码") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    keyboard?.hide()
                    runCatching { submitFocus.requestFocus() }
                }),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(passwordFocus)
                    .focusProperties {
                        up = userFocus; down = submitFocus
                    })
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Color(0xFFFF7A7A), fontSize = 14.sp)
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { submit() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(54.dp)
                    .tvFocusHighlight()
                    .focusRequester(submitFocus)
                    .focusProperties {
                        up = passwordFocus
                        down = if (onCancel != null) cancelFocus
                            else submitFocus
                    },
            ) { Text(if (busy) "连接中…" else submitLabel, fontSize = 16.sp) }
            Spacer(Modifier.height(10.dp))
            // TV 扫码配置：电视显示二维码，手机扫码填服务器/改设置，
            // 内容加密传输，电视上确认后才生效（免遥控器打字）
            Button(onClick = { showPairing = true },
                modifier = Modifier.fillMaxWidth().height(50.dp)
                    .tvFocusHighlight()) {
                Text("📱 扫码配置（手机填写服务器 / 设置）", fontSize = 15.sp)
            }
            pairHint?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = Accent, fontSize = 14.sp)
            }
            if (showPairing) {
                PairingDialog(
                    onDismiss = { showPairing = false },
                    onServerLoggedIn = { session, displayName ->
                        if (onPairLoggedIn != null) {
                            onPairLoggedIn(session, displayName)
                        } else onLoggedIn(session)
                    },
                    onSettingsApplied = {
                        pairHint = "扫码发来的设置已应用"
                    },
                )
            }
            if (onCancel != null) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onCancel,
                    modifier = Modifier.fillMaxWidth()
                        .tvFocusHighlight()
                        .focusRequester(cancelFocus)
                        .focusProperties {
                            up = submitFocus; down = cancelFocus
                        }) {
                    Text("取消", color = TextDim, fontSize = 15.sp)
                }
            }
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
fun HomeScreen(hub: ServerHub, isTv: Boolean,
               restoreFocusKey: String? = null,
               onFocusRestored: () -> Unit = {},
               onItem: (section: String, item: MediaItem) -> Unit,
               onPlayNextUp: (MediaItem) -> Unit = { onItem("nextup", it) },
               onSectionAll: (String, String, List<MediaItem>) -> Unit =
                   { _, _, _ -> },
               onLibrary: (LibraryView) -> Unit) {
    // 首页数据缓存：二次进入瞬间显示上次快照、后台刷新替换，
    // 不再每次等十几个接口全回来才出内容（图片本就有 Coil 缓存）
    val homeContext = androidx.compose.ui.platform.LocalContext.current
    val homeSettings = remember { PlayerSettings(homeContext) }
    val homeCacheKey = remember(hub) {
        app.lumeplayer.data.HomeCacheLogic.cacheKey(
            hub.visibleAccounts.map { it.key }, hub.aggregate,
            homeSettings.hiddenLibraryKeys, homeSettings.hiddenResumeKeys,
            homeSettings.watchlistEntries.map {
                it.serverKey + "|" + it.itemId })
    }
    val cachedHome = remember(homeCacheKey) {
        app.lumeplayer.data.HomeCacheStore.get(homeCacheKey) }
    var featured by remember {
        mutableStateOf(cachedHome?.featured ?: emptyList()) }
    var sections by remember {
        mutableStateOf(cachedHome?.sections ?: emptyList()) }
    var libraries by remember {
        mutableStateOf(cachedHome?.libraries ?: emptyList()) }
    var unplayedCounts by remember {
        mutableStateOf(cachedHome?.unplayedCounts ?: emptyMap()) }
    var loading by remember {
        mutableStateOf(app.lumeplayer.data.HomeCacheLogic
            .showSkeleton(cachedHome != null)) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    // 长按海报快捷菜单当前条目（收藏/已看/下载/详情），带所在板块：
    // 关闭菜单/移除条目后焦点回原板块原位置（A1/A5）
    var menuTarget by remember {
        mutableStateOf<Pair<String, MediaItem>?>(null) }
    // 弹窗关闭等本页内焦点恢复（与导航层返回恢复共用同一机制）
    var internalRestoreKey by remember { mutableStateOf<String?>(null) }
    val effectiveRestoreKey = internalRestoreKey ?: restoreFocusKey
    fun focusRestored() { internalRestoreKey = null; onFocusRestored() }
    // TV 初始焦点只抢一次（数据回来后落第一板块第一条，不落导航）；
    // 有返回恢复目标时以恢复为准
    val initialFocus = remember { FocusRequester() }
    var initialFocusDone by remember { mutableStateOf(false) }
    // 首页板块显隐/排序（设置「外观与动画」可调，参照 Infuse 板块设置）
    val sectionConfig = remember {
        HomeSectionConfigLogic.parse(
            PlayerSettings(homeContext).homeSectionConfig)
    }
    // 首页焦点联动背景（A4）：仅 TV，默认跟随动画增强（低性能默认关），
    // 设置「外观与动画」可单独开关；手机不跟踪焦点、排版不变。
    // 焦点在轮播区时背景跟随轮播条目（与轮播大图一致），移到下方行
    // 时跟随行内条目，移到媒体库行/查看全部时保持上一背景不闪烁。
    val animationEnhanced = LocalAnimationEnhanced.current
    val backdropEnabled = HomeBackdropLogic.shouldTrack(isTv,
        HomeBackdropLogic.resolveEnabled(
            remember { PlayerSettings(homeContext).homeFocusBackdropChoice },
            animationEnhanced))
    var backdropCandidate by remember {
        mutableStateOf<Pair<MediaItem, List<MediaItem>>?>(null) }
    var backdropShown by remember { mutableStateOf<MediaItem?>(null) }
    var backdropShownUrl by remember { mutableStateOf<String?>(null) }
    val onBackdropFocus: ((MediaItem, List<MediaItem>) -> Unit)? =
        if (backdropEnabled) {
            { item, row -> backdropCandidate = item to row }
        } else null
    LaunchedEffect(backdropCandidate, backdropEnabled) {
        if (!backdropEnabled) {
            backdropShown = null
            backdropShownUrl = null
            return@LaunchedEffect
        }
        val (item, row) = backdropCandidate ?: return@LaunchedEffect
        val candidateKey = item.serverKey + "|" + item.id
        val shownKey = backdropShown?.let { it.serverKey + "|" + it.id }
        // 防抖：焦点停留满 300ms 才切换，快速移动时本协程被新焦点
        // 取消，背景保持不动、不频繁切换不闪烁
        delay(HomeBackdropLogic.DWELL_MS)
        if (!HomeBackdropLogic.shouldSwitch(shownKey, candidateKey,
                HomeBackdropLogic.DWELL_MS)) return@LaunchedEffect
        val url = hub.apiFor(item).wideImageUrl(item,
            HomeBackdropLogic.BACKDROP_WIDTH) ?: return@LaunchedEffect
        val loader = homeContext.imageLoader
        // 预取同行相邻条目背景图进 Coil 缓存，焦点慢慢挪时直接命中
        val center = row.indexOfFirst {
            it.serverKey + "|" + it.id == candidateKey }
        HomeBackdropLogic.preloadIndices(center, row.size).forEach { idx ->
            hub.apiFor(row[idx]).wideImageUrl(row[idx],
                HomeBackdropLogic.BACKDROP_WIDTH)?.let { neighborUrl ->
                loader.enqueue(ImageRequest.Builder(homeContext)
                    .data(neighborUrl).allowHardware(false)
                    .size(HomeBackdropLogic.BACKDROP_WIDTH, 720).build())
            }
        }
        // 当前图先载入缓存、成功才切换：慢网/加载失败时保持旧背景，
        // 不闪占位色块；请求尺寸与背景层一致，切换时命中内存缓存
        val result = runCatching {
            loader.execute(ImageRequest.Builder(homeContext).data(url)
                .allowHardware(false)
                .size(HomeBackdropLogic.BACKDROP_WIDTH, 720).build())
        }.getOrNull()
        if (result is coil.request.SuccessResult) {
            backdropShown = item
            backdropShownUrl = url
        }
    }
    // 相邻行图片预取（A10）：焦点行上下相邻行的海报提前进 Coil
    // 缓存，遥控上下移动/快速滚动不闪白块；限量+低性能降级见
    // PrefetchLogic。行序与下方渲染一致（按用户板块顺序/显隐），
    // 轮播行占位不预取（Pager 已预加载相邻页）。
    data class PrefetchTarget(val url: String, val width: Int,
                              val height: Int)
    val prefetchRows = remember(featured, libraries, sections,
            sectionConfig, hub) {
        val rows = mutableListOf<Pair<String, List<PrefetchTarget?>>>()
        sectionConfig.filter { it.second }.forEach { (blockKey, _) ->
            when (blockKey) {
                "featured" -> if (featured.isNotEmpty()) {
                    rows += "featured" to featured.map { null }
                }
                "libraries" -> if (libraries.isNotEmpty()) {
                    rows += "libraries" to libraries.map { lib ->
                        hub.apiFor(lib).libraryImageUrl(lib)?.let {
                            PrefetchTarget(it, 600, 338) }
                    }
                }
                else -> sections.filter {
                    HomeSectionConfigLogic.groupKey(it.key) == blockKey
                }.forEach { section ->
                    val wide = section.key == "resume" ||
                        section.key == "nextup"
                    rows += section.key to section.items.map { item ->
                        // 与卡片实际请求同一 URL，预取才命中磁盘缓存
                        val url = if (wide) hub.apiFor(item)
                            .wideImageUrl(item)
                        else hub.apiFor(item).imageUrl(item)
                        url?.let { PrefetchTarget(it,
                            if (wide) 600 else 300,
                            if (wide) 338 else 450) }
                    }
                }
            }
        }
        rows
    }
    var focusedRowKey by remember { mutableStateOf<String?>(null) }
    var focusedCol by remember { mutableStateOf(0) }
    // 本次进首页已预取过的 URL 不重复入队（焦点来回移动不刷请求）
    val prefetchedUrls = remember { mutableSetOf<String>() }
    fun onRowFocus(key: String, item: MediaItem, row: List<MediaItem>) {
        focusedRowKey = key
        focusedCol = row.indexOfFirst {
            it.serverKey + "|" + it.id == item.serverKey + "|" + item.id
        }.coerceAtLeast(0)
        onBackdropFocus?.invoke(item, row)
    }
    LaunchedEffect(prefetchRows, isTv, animationEnhanced) {
        if (prefetchRows.isEmpty()) return@LaunchedEffect
        // snapshotFlow+collectLatest：焦点快速移动时旧规划被取消，
        // 停稳 DWELL_MS 才真正预取；状态变化不重组整页
        snapshotFlow { focusedRowKey to focusedCol }
            .collectLatest { (key, col) ->
                delay(PrefetchLogic.DWELL_MS)
                val rowIndex = prefetchRows.indexOfFirst {
                    it.first == key }.takeIf { it >= 0 } ?: 0
                val plan = PrefetchLogic.plan(
                    prefetchRows.map { it.second.size }, rowIndex, col,
                    PrefetchLogic.budget(isTv, animationEnhanced))
                val loader = homeContext.imageLoader
                plan.forEach { (row, column) ->
                    prefetchRows[row].second.getOrNull(column)
                        ?.let { target ->
                            if (prefetchedUrls.size > 600) {
                                prefetchedUrls.clear()
                            }
                            if (prefetchedUrls.add(target.url)) {
                                loader.enqueue(
                                    ImageRequest.Builder(homeContext)
                                        .data(target.url)
                                        .allowHardware(false)
                                        .size(target.width, target.height)
                                        .build())
                            }
                        }
                }
            }
    }
    // hub 变化（切换服务器/聚合开关/增删账号）时整页按新范围重拉
    LaunchedEffect(reload, hub) {
        // 有缓存：不显示骨架屏，后台刷新；新鲜期内直接用缓存不拉
        val ageMs = cachedHome?.let {
            System.currentTimeMillis() - it.savedAtMs } ?: Long.MAX_VALUE
        if (!app.lumeplayer.data.HomeCacheLogic.shouldRefresh(
                cachedHome != null, ageMs, forced = reload > 0)) {
            loading = false
            return@LaunchedEffect
        }
        loading = app.lumeplayer.data.HomeCacheLogic
            .showSkeleton(cachedHome != null)
        error = null
        // 聚合模式：每个可见服务器并行拉各板块，再交错合并；
        // 单服务器模式 visibleAccounts 只有当前一台，行为与旧版一致。
        // 任一服务器失败只少它那份，不拖垮整页；全部失败才报错。
        data class ServerHome(
            val account: SavedServer,
            val libraries: List<LibraryView>,
            val resume: List<MediaItem>,
            val nextUp: List<MediaItem>,
            val favorites: List<MediaItem>,
            val random: List<MediaItem>,
            val latest: List<MediaItem>,
            val collections: List<MediaItem>,
            val failed: Boolean,
        )
        val perServer = coroutineScope {
            hub.visibleAccounts.map { account ->
                async {
                    val api = hub.apiFor(account.key)
                    val libJob = async { runCatching { api.libraries() } }
                    val resumeJob = async { runCatching { api.resumeItems() } }
                    val nextUpJob = async { runCatching { api.nextUp() } }
                    val favJob = async { runCatching { api.favoriteItems() } }
                    val randomJob = async { runCatching { api.randomItems() } }
                    val latestJob = async {
                        runCatching { api.latestItems(null) }
                    }
                    // 合集：无合集的服务器返回空，不报错、不占板块
                    val collectionsJob = async {
                        runCatching { api.collections() }
                    }
                    val libResult = libJob.await()
                    val resumeResult = resumeJob.await()
                    val latestResult = latestJob.await()
                    ServerHome(
                        account = account,
                        libraries = libResult.getOrDefault(emptyList()).map {
                            it.copy(serverLabel = account.title)
                        },
                        resume = resumeResult.getOrDefault(emptyList()),
                        nextUp = nextUpJob.await().getOrDefault(emptyList()),
                        favorites = favJob.await().getOrDefault(emptyList()),
                        random = randomJob.await().getOrDefault(emptyList()),
                        latest = latestResult.getOrDefault(emptyList()),
                        collections = collectionsJob.await()
                            .getOrDefault(emptyList()),
                        failed = libResult.isFailure &&
                            resumeResult.isFailure && latestResult.isFailure,
                    )
                }
            }.map { it.await() }
        }
        // 隐藏的媒体库首页不出现（媒体库行/各库最新行/未看数，B8）
        val newLibraries = LibraryVisibilityLogic.visibleLibraries(
            perServer.flatMap { it.libraries },
            PlayerSettings(homeContext).hiddenLibraryKeys)
        // 按库最新（聚合时每库标题带服务器名）与各库未看数并行拉；
        // 合集库不进按库最新行（下方「合集」板块专门展示，避免重复），
        // 也不算未看数（合集库递归计数会与电影库重复）
        val rowLibraries = newLibraries
            .filterNot { CollectionLogic.isCollectionLibrary(it.collectionType) }
            .take(
            (HomeLogic.MAX_LIBRARY_ROWS + 2) *
                hub.visibleAccounts.size.coerceAtLeast(1))
        val (libraryRows, counts) = coroutineScope {
            val rows = rowLibraries.map { lib ->
                async {
                    val title = if (hub.isAggregating)
                        "${lib.serverLabel} · ${lib.name}最新添加"
                    else "${lib.name}最新添加"
                    HomeSection(
                        HomeLogic.librarySectionKey(
                            lib.serverKey + "|" + lib.id),
                        title,
                        runCatching {
                            hub.apiFor(lib).latestItems(lib.id, 16)
                        }.getOrDefault(emptyList()))
                }
            }
            val countJobs = newLibraries
                .filterNot {
                    CollectionLogic.isCollectionLibrary(it.collectionType) }
                .map { lib ->
                async {
                    (lib.serverKey + "|" + lib.id) to runCatching {
                        hub.apiFor(lib).libraryUnplayedCount(lib.id)
                    }.getOrNull()
                }
            }
            rows.map { it.await() } to countJobs.map { it.await() }
        }
        val newCounts = counts.mapNotNull { (id, count) ->
            count?.let { id to it }
        }.toMap()
        val favorites = AggregateLogic.mergeItems(
            perServer.map { it.favorites })
        val random = AggregateLogic.mergeItems(perServer.map { it.random })
        val latest = AggregateLogic.mergeItems(perServer.map { it.latest })
        val newFeatured = HomeLogic.featuredItems(random, favorites, latest)
        // 本机隐藏的继续观看/接下来不出现（服务器清进度失败时兜底）
        val hiddenResume = PlayerSettings(homeContext).hiddenResumeKeys
        val newSections = HomeLogic.assemble(
            resume = ResumeLogic.filterVisible(
                AggregateLogic.mergeItems(perServer.map { it.resume }),
                hiddenResume),
            nextUp = ResumeLogic.filterVisible(
                AggregateLogic.mergeItems(perServer.map { it.nextUp }),
                hiddenResume),
            favorites = favorites,
            random = random,
            featured = newFeatured,
            // 想看清单本地快照：只展示当前可见服务器的条目，
            // 聚合时多服务器混排（带来源角标），不额外拉接口
            watchlist = WatchlistLogic.visibleItems(
                PlayerSettings(homeContext).watchlistEntries,
                hub.visibleAccounts.map { it.key }.toSet(),
                hub.current?.key),
            // 合集板块：聚合多服务器交错合并，卡片带来源角标；
            // 隐藏了合集库的服务器其合集不在首页出现（B8 规则）
            collections = CollectionLogic.visibleCollections(
                AggregateLogic.mergeItems(
                    perServer.map { it.collections }),
                perServer.flatMap { it.libraries },
                PlayerSettings(homeContext).hiddenLibraryKeys),
            libraryRows = libraryRows.map { row ->
                val libKey = row.key.removePrefix("library:")
                row.copy(unplayedCount = newCounts[libKey])
            },
            globalLatest = latest,
        )
        // 整份快照一次替换：后台刷新期间旧内容保持不动，不混闪；
        // 全部服务器失败且有缓存时保留缓存、不报错清屏
        val allFailed = perServer.isNotEmpty() &&
            perServer.all { it.failed }
        if (!allFailed || cachedHome == null) {
            featured = newFeatured
            sections = newSections
            libraries = newLibraries
            unplayedCounts = newCounts
            if (!allFailed) {
                app.lumeplayer.data.HomeCacheStore.put(homeCacheKey,
                    app.lumeplayer.data.HomeSnapshot(newFeatured,
                        newSections, newLibraries, newCounts,
                        System.currentTimeMillis()))
            }
        }
        loading = false
        if (allFailed && cachedHome == null) {
            error = "加载失败，请检查服务器连接后重试"
        }
    }
    // 第一可聚焦板块（按用户板块顺序）：TV 初始焦点落它的第一条
    val firstFocusableBlock = sectionConfig.filter { it.second }
        .firstNotNullOfOrNull { (blockKey, _) ->
            when (blockKey) {
                "featured" -> if (featured.isNotEmpty()) "featured" else null
                "libraries" -> if (libraries.isNotEmpty()) "libraries"
                    else null
                else -> sections.firstOrNull {
                    HomeSectionConfigLogic.groupKey(it.key) == blockKey &&
                        it.items.isNotEmpty() }?.key
            }
        }
    LaunchedEffect(loading, firstFocusableBlock, isTv) {
        if (isTv && !loading && !initialFocusDone &&
            effectiveRestoreKey == null && firstFocusableBlock != null) {
            initialFocusDone = true
            delay(80)
            runCatching { initialFocus.requestFocus() }
        }
    }
    Box(Modifier.fillMaxSize()) {
        // 焦点联动背景垫在内容之下（不抢焦点、不挡遥控）；
        // 关闭/手机时为空，现有排版完全不变
        HomeFocusBackdrop(backdropShown, backdropShownUrl, animationEnhanced)
    when {
        error != null -> ErrorBox(error!!) { loading = true; reload++ }
        loading -> LoadingBox(SkeletonKind.Home)
        else -> LazyColumn(state = rememberSaveable(
            saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
            androidx.compose.foundation.lazy.LazyListState() },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = LocalGlassBottomInset.current),
            modifier = Modifier.fillMaxSize()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, top = 10.dp,
                        end = 12.dp)) {
                    Text("首页", color = TextMain, fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    RefreshChip { reload++ }
                }
                if (hub.isAggregating) {
                    Text("聚合 ${hub.visibleAccounts.size} 个服务器的内容",
                        color = TextDim, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 12.dp, top = 2.dp))
                }
            }
            // 按用户配置的顺序/显隐渲染板块；library 组含各库最新行
            sectionConfig.filter { it.second }.forEach { (blockKey, _) ->
                when (blockKey) {
                    "featured" -> if (featured.isNotEmpty()) {
                        item(key = "title-featured") { SectionTitle("精选推荐") }
                        item(key = "row-featured") {
                            FeaturedCarousel(hub, featured, isTv,
                                restoreItemId = PlayerRemoteLogic
                                    .restoreIdForSection(
                                        effectiveRestoreKey, "featured"),
                                onFocusRestored = ::focusRestored,
                                initialFocusRequester =
                                    if (firstFocusableBlock == "featured")
                                        initialFocus else null,
                                onFocusedItem = { item, row ->
                                    onRowFocus("featured", item, row) },
                                onLongItem = { menuTarget = "featured" to it },
                            ) { onItem("featured", it) }
                        }
                    }
                    "libraries" -> if (libraries.isNotEmpty()) {
                        item(key = "title-libraries") { SectionTitle("媒体库") }
                        item(key = "row-libraries") {
                            HomeLibrariesRow(hub, libraries, unplayedCounts,
                                isTv,
                                restoreItemId = PlayerRemoteLogic
                                    .restoreIdForSection(
                                        effectiveRestoreKey, "libraries"),
                                onFocusRestored = ::focusRestored,
                                initialFocusRequester =
                                    if (firstFocusableBlock == "libraries")
                                        initialFocus else null,
                                onFocusedLibrary = { index ->
                                    focusedRowKey = "libraries"
                                    focusedCol = index
                                },
                                onLibrary = onLibrary)
                        }
                    }
                    else -> {
                        val blockSections = sections.filter {
                            HomeSectionConfigLogic.groupKey(it.key) == blockKey
                        }
                        blockSections.forEach { section ->
                            item(key = "title-${section.key}") {
                                SectionTitle(HomeLogic.sectionTitle(section.title,
                                    section.unplayedCount),
                                    onViewAll = if (section.items.size > 4) {
                                        { onSectionAll(section.key,
                                            section.title, section.items) }
                                    } else null)
                            }
                            item(key = "row-${section.key}") {
                                val restoreId = PlayerRemoteLogic
                                    .restoreIdForSection(
                                        effectiveRestoreKey, section.key)
                                val rowInitialFocus =
                                    if (firstFocusableBlock == section.key)
                                        initialFocus else null
                                if (section.key == "resume" || section.key == "nextup") {
                                    WidePosterRow(hub, section.items, isTv,
                                        sectionKey = section.key,
                                        restoreItemId = restoreId,
                                        onFocusRestored = ::focusRestored,
                                        initialFocusRequester = rowInitialFocus,
                                        onFocusedItem = { item, row ->
                                            onRowFocus(section.key,
                                                item, row) },
                                        onLongItem = {
                                            menuTarget = section.key to it },
                                    ) { item ->
                                        if (section.key == "nextup") onPlayNextUp(item)
                                        else onItem(section.key, item)
                                    }
                                } else {
                                    PosterRow(hub, section.items, isTv,
                                        sectionKey = section.key,
                                        restoreItemId = restoreId,
                                        onFocusRestored = ::focusRestored,
                                        initialFocusRequester = rowInitialFocus,
                                        onFocusedItem = { item, row ->
                                            onRowFocus(section.key,
                                                item, row) },
                                        onLongItem = {
                                            menuTarget = section.key to it },
                                    ) { onItem(section.key, it) }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    }
    menuTarget?.let { (section, target) ->
        // 移除/标已看后首页立即去掉该条目，焦点落同行邻居（A1/A5）
        fun removeFromHome(item: MediaItem) {
            val sectionItems = sections.firstOrNull {
                it.key == section }?.items ?: emptyList()
            val neighbor = FocusMemoryLogic.neighborAfterRemoval(
                sectionItems.map { it.serverKey + "|" + it.id },
                item.serverKey + "|" + item.id)
            sections = if (section == WatchlistLogic.SECTION_KEY) {
                WatchlistLogic.removeFromSection(sections, item)
            } else {
                ResumeLogic.removeFromSections(sections, item)
            }
            app.lumeplayer.data.HomeCacheStore
                .updateSections(homeCacheKey, sections)
            menuTarget = null
            internalRestoreKey = when {
                neighbor != null -> "$section:$neighbor"
                else -> sections.firstOrNull {
                    it.items.isNotEmpty() &&
                        HomeSectionConfigLogic.isVisible(sectionConfig,
                            HomeSectionConfigLogic.groupKey(it.key)) }
                    ?.let { next ->
                        val first = next.items.first()
                        "${next.key}:${first.serverKey}|${first.id}"
                    }
            }
        }
        // 想看切换后首页「想看清单」行立即增删，不用重进首页；
        // 在想看行里移出则关菜单、焦点落邻居（与继续观看移除一致）
        fun onWatchlistChanged(item: MediaItem, inWatchlist: Boolean) {
            if (!inWatchlist && section == WatchlistLogic.SECTION_KEY) {
                removeFromHome(item)
                return
            }
            val key = item.serverKey + "|" + item.id
            sections = if (inWatchlist) {
                val existing = sections.firstOrNull {
                    it.key == WatchlistLogic.SECTION_KEY }
                if (existing == null) {
                    sections + HomeSection(WatchlistLogic.SECTION_KEY,
                        WatchlistLogic.SECTION_TITLE, listOf(item))
                } else {
                    sections.map { sec ->
                        if (sec.key == WatchlistLogic.SECTION_KEY) {
                            sec.copy(items = listOf(item) +
                                sec.items.filterNot {
                                    it.serverKey + "|" + it.id == key })
                        } else sec
                    }
                }
            } else {
                WatchlistLogic.removeFromSection(sections, item)
            }
            app.lumeplayer.data.HomeCacheStore
                .updateSections(homeCacheKey, sections)
        }
        ItemQuickMenu(hub.apiFor(target), target,
            fromResume = section == "resume" || section == "nextup",
            onResumeRemoved = { removeFromHome(it) },
            onMarkedPlayed = { removeFromHome(it) },
            onWatchlistChanged = ::onWatchlistChanged,
            onDismiss = {
                menuTarget = null
                // 弹窗关闭焦点回原海报（A1），不丢到导航
                internalRestoreKey =
                    "$section:${target.serverKey}|${target.id}"
            },
            onOpenDetail = { menuTarget = null
                onItem(section, it) })
    }
}

/**
 * 首页焦点联动背景层（A4）：全页背景图 + 压暗渐变 + 右上角
 * 标题/信息/简介，垫在首页内容之下。Crossfade 保留旧图交叉
 * 淡入（动画增强关时直接切换）；图已由 HomeScreen 预载进缓存
 * 才切换到这里，占位/失败透明，不闪色块。无条目时完全透明，
 * 手机与关开关时排版与旧版一致。
 */
@Composable
private fun HomeFocusBackdrop(item: MediaItem?, url: String?,
                              animationEnhanced: Boolean) {
    androidx.compose.animation.Crossfade(
        targetState = if (item != null && url != null) item to url else null,
        animationSpec = androidx.compose.animation.core.tween(
            HomeBackdropLogic.fadeMs(animationEnhanced)),
        label = "homeFocusBackdrop",
    ) { state ->
        if (state == null) {
            Box(Modifier.fillMaxSize())
            return@Crossfade
        }
        val (shown, shownUrl) = state
        Box(Modifier.fillMaxSize()) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val request = remember(shownUrl) {
                ImageRequest.Builder(context).data(shownUrl)
                    .allowHardware(false)
                    .size(HomeBackdropLogic.BACKDROP_WIDTH, 720)
                    .crossfade(0).build()
            }
            AsyncImage(request, shown.name, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
            // 压暗：下方行文字与海报在背景图上仍清晰可读
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                listOf(Bg.copy(alpha = 0.38f), Bg.copy(alpha = 0.74f),
                    Bg.copy(alpha = 0.93f)))))
            // 右上角信息区再压一层，保证标题简介可读
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                0.45f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.42f))))
            Column(Modifier.align(Alignment.TopEnd)
                .widthIn(max = 560.dp)
                .padding(start = 24.dp, end = 28.dp, top = 14.dp),
                horizontalAlignment = Alignment.End) {
                Text(shown.displayTitle, color = Color.White,
                    fontSize = 26.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
                val meta = HomeBackdropLogic.metaLine(
                    shown.productionYear, shown.communityRating, shown.genres)
                if (meta.isNotBlank()) {
                    Text(meta, color = Color.White.copy(alpha = 0.88f),
                        fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.padding(top = 3.dp))
                }
                shown.overview?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/**
 * 首页媒体库行：与海报行同一套焦点记忆——行滚动位置保留、
 * 上下进出行回到上次聚焦的库、从媒体库返回恢复原库、
 * TV 初始焦点可落第一库。
 */
@Composable
private fun HomeLibrariesRow(hub: ServerHub, libraries: List<LibraryView>,
                             unplayedCounts: Map<String, Int>, isTv: Boolean,
                             restoreItemId: String? = null,
                             onFocusRestored: () -> Unit = {},
                             initialFocusRequester: FocusRequester? = null,
                             onFocusedLibrary: ((Int) -> Unit)? = null,
                             onLibrary: (LibraryView) -> Unit) {
    val listState = rememberSaveable(
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    val keys = libraries.map { it.serverKey + "|" + it.id }
    val targetId = FocusMemoryLogic.fallbackKey(restoreItemId, keys)
    var restoredFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(libraries, targetId) {
        if (targetId != null && restoredFor != targetId) {
            restoredFor = targetId
            listState.scrollToItem(keys.indexOf(targetId))
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LazyRow(state = listState,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 12.dp)
            .focusProperties {
                enter = {
                    val idx = keys.indexOf(focusedKey)
                    if (FocusMemoryLogic.isVisibleIndex(idx,
                            listState.layoutInfo.visibleItemsInfo
                                .map { it.index })) memoryFocus
                    else FocusRequester.Default
                }
            }) {
        items(libraries, key = { it.serverKey + "|" + it.id }) { lib ->
            val key = lib.serverKey + "|" + lib.id
            LibraryCard(
                name = lib.name,
                subLabel = listOfNotNull(
                    if (hub.isAggregating) lib.serverLabel else null,
                    HomeLogic.libraryTypeLabel(lib.collectionType),
                    HomeLogic.unplayedLabel(unplayedCounts[key]),
                ).joinToString(" · ").ifBlank { null },
                imageUrl = hub.apiFor(lib).libraryImageUrl(lib),
                isTv = isTv, blurHash = lib.coverBlurHash,
                requester = when {
                    key == targetId -> restoreFocus
                    key == focusedKey -> memoryFocus
                    initialFocusRequester != null &&
                        lib == libraries.firstOrNull() ->
                        initialFocusRequester
                    else -> null
                },
                onFocused = {
                    focusedKey = key
                    onFocusedLibrary?.invoke(libraries.indexOf(lib))
                },
            ) { onLibrary(lib) }
        }
    }
}

/**
 * 精选轮播：大横图分页，手机自动轮播（6 秒一张），TV 不自动翻
 * （遥控器左右键移焦点翻页，避免焦点下的内容自己换掉）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeaturedCarousel(hub: ServerHub, items: List<MediaItem>, isTv: Boolean,
                             restoreItemId: String? = null,
                             onFocusRestored: () -> Unit = {},
                             initialFocusRequester: FocusRequester? = null,
                             onFocusedItem: ((MediaItem, List<MediaItem>) -> Unit)? = null,
                             onLongItem: ((MediaItem) -> Unit)? = null,
                             onItem: (MediaItem) -> Unit) {
    // 恢复目标已不在轮播里时落第一张，焦点不丢（A1）
    val restoreKey = FocusMemoryLogic.fallbackKey(restoreItemId,
        items.map { it.serverKey + "|" + it.id })
    val restoreIndex = items.indexOfFirst {
        it.serverKey + "|" + it.id == restoreKey }
    val pagerState = rememberPagerState(
        initialPage = restoreIndex.coerceAtLeast(0), pageCount = { items.size })
    val restoreFocus = remember { FocusRequester() }
    var restoredFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(items, restoreKey) {
        if (restoreIndex >= 0 && restoredFor != restoreKey) {
            restoredFor = restoreKey
            pagerState.scrollToPage(restoreIndex)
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
            // 预加载相邻页、按条目 key 稳定页面身份：焦点移动/重组时
            // 页面不销毁重建，海报不重载闪烁（真机反馈轮播一直闪）
            beyondViewportPageCount = 2,
            key = { page -> items[page].serverKey + "|" + items[page].id },
            modifier = Modifier.fillMaxWidth()
                .height(if (isTv) 220.dp else 210.dp)) { page ->
            val item = items[page]
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                .background(Surface2)
                .then(when {
                    page == restoreIndex -> Modifier.focusRequester(restoreFocus)
                    initialFocusRequester != null && page == 0 ->
                        Modifier.focusRequester(initialFocusRequester)
                    else -> Modifier
                })
                .focusableClickableNoScale(
                    onLongClick = onLongItem?.let { cb -> { cb(item) } },
                    // 焦点在轮播区：背景跟随当前轮播条目，与大图一致
                    onFocused = { onFocusedItem?.invoke(item, items) },
                ) { onItem(item) }) {
                hub.apiFor(item).wideImageUrl(item, maxWidth = 1280)?.let { url ->
                    SafeAsyncImage(url, item.name, Modifier.matchParentSize(),
                        crossfade = false,
                        blurHash = item.backdropBlurHash
                            ?: item.primaryBlurHash,
                        placeholderSeed = item.serverKey + "|" + item.id)
                }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(item.displayTitle, color = Color.White, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(
                        hub.sourceLabel(item),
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
                        Text(it, color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp, lineHeight = 16.sp,
                            maxLines = if (isTv) 1 else 2,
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
private fun WidePosterRow(hub: ServerHub, items: List<MediaItem>, isTv: Boolean,
                          sectionKey: String = "wide",
                          restoreItemId: String? = null,
                          onFocusRestored: () -> Unit = {},
                          initialFocusRequester: FocusRequester? = null,
                          onFocusedItem: ((MediaItem, List<MediaItem>) -> Unit)? = null,
                          onLongItem: ((MediaItem) -> Unit)? = null,
                          onItem: (MediaItem) -> Unit) {
    val items = DetailLogic.dedupeItems(items)
    // 行滚动位置跨 LazyColumn 回收保留（saveable），上下进出行
    // 回到上次聚焦列（enter 重定向到记忆条目），不跳回第一列（A1）
    val listState = rememberSaveable(sectionKey,
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    var focusedKey by remember(sectionKey) { mutableStateOf<String?>(null) }
    val keys = items.map { it.serverKey + "|" + it.id }
    // 恢复目标被移除/刷新没了时落同位置邻居，焦点不丢
    val targetId = FocusMemoryLogic.fallbackKey(restoreItemId, keys)
    var restoredFor by remember(sectionKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(items, targetId) {
        if (targetId != null && restoredFor != targetId) {
            restoredFor = targetId
            listState.scrollToItem(keys.indexOf(targetId))
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(horizontal = 12.dp)
            .focusProperties {
                enter = {
                    val idx = keys.indexOf(focusedKey)
                    if (FocusMemoryLogic.isVisibleIndex(idx,
                            listState.layoutInfo.visibleItemsInfo
                                .map { it.index })) memoryFocus
                    else FocusRequester.Default
                }
            }) {
        items(items, key = { it.serverKey + "|" + it.id }) { item ->
            val key = item.serverKey + "|" + item.id
            WidePosterCard(item, hub.apiFor(item).wideImageUrl(item), isTv,
                requester = when {
                    key == targetId -> restoreFocus
                    key == focusedKey -> memoryFocus
                    initialFocusRequester != null &&
                        item == items.firstOrNull() -> initialFocusRequester
                    else -> null
                },
                sourceLabel = hub.sourceLabel(item),
                onLongClick = onLongItem?.let { cb -> { cb(item) } },
                onFocused = {
                    focusedKey = key
                    onFocusedItem?.invoke(item, items)
                },
            ) { onItem(item) }
        }
    }
}

@Composable
private fun PosterRow(api: EmbyApi, items: List<MediaItem>, isTv: Boolean,
                      contentPaddingDp: Int = 12,
                      restoreItemId: String? = null,
                      onFocusRestored: () -> Unit = {},
                      onLongItem: ((MediaItem) -> Unit)? = null,
                      onItem: (MediaItem) -> Unit) {
    val items = DetailLogic.dedupeItems(items)
    // 详情页相似推荐等单服务器场景：图片走该连接、无来源角标；
    // 焦点记忆与首页行一致（滚动保留、进出行回原列、弹窗关闭回原位）
    val listState = rememberSaveable(
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    val keys = items.map { it.serverKey + "|" + it.id }
    val targetId = FocusMemoryLogic.fallbackKey(restoreItemId, keys)
    var restoredFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(items, targetId) {
        if (targetId != null && restoredFor != targetId) {
            restoredFor = targetId
            listState.scrollToItem(keys.indexOf(targetId))
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LazyRow(state = listState,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(horizontal = contentPaddingDp.dp)
            .focusProperties {
                enter = {
                    val idx = keys.indexOf(focusedKey)
                    if (FocusMemoryLogic.isVisibleIndex(idx,
                            listState.layoutInfo.visibleItemsInfo
                                .map { it.index })) memoryFocus
                    else FocusRequester.Default
                }
            }) {
        items(items, key = { it.serverKey + "|" + it.id }) { item ->
            val key = item.serverKey + "|" + item.id
            PosterCard(item, api.imageUrl(item), isTv,
                requester = when {
                    key == targetId -> restoreFocus
                    key == focusedKey -> memoryFocus
                    else -> null
                },
                onLongClick = onLongItem?.let { cb -> { cb(item) } },
                onFocused = { focusedKey = key },
            ) { onItem(item) }
        }
    }
}

@Composable
private fun PosterRow(hub: ServerHub, items: List<MediaItem>, isTv: Boolean,
                      sectionKey: String = "poster",
                      restoreItemId: String? = null,
                      onFocusRestored: () -> Unit = {},
                      initialFocusRequester: FocusRequester? = null,
                      contentPaddingDp: Int = 12,
                      onFocusedItem: ((MediaItem, List<MediaItem>) -> Unit)? = null,
                      onLongItem: ((MediaItem) -> Unit)? = null,
                      onItem: (MediaItem) -> Unit) {
    val items = DetailLogic.dedupeItems(items)
    // 从详情返回时焦点回到原海报：先滚到它（懒列表没滚到就不组合），
    // 再请求焦点；原海报已被移除/刷新没了时落同位置邻居（A1）。
    // 行滚动位置 saveable 保留，上下进出行回到上次聚焦列。
    val listState = rememberSaveable(sectionKey,
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    var focusedKey by remember(sectionKey) { mutableStateOf<String?>(null) }
    val keys = items.map { it.serverKey + "|" + it.id }
    val targetId = FocusMemoryLogic.fallbackKey(restoreItemId, keys)
    var restoredFor by remember(sectionKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(items, targetId) {
        if (targetId != null && restoredFor != targetId) {
            restoredFor = targetId
            listState.scrollToItem(keys.indexOf(targetId))
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                onFocusRestored()
            }
        }
    }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.padding(horizontal = contentPaddingDp.dp)
            .focusProperties {
                enter = {
                    val idx = keys.indexOf(focusedKey)
                    if (FocusMemoryLogic.isVisibleIndex(idx,
                            listState.layoutInfo.visibleItemsInfo
                                .map { it.index })) memoryFocus
                    else FocusRequester.Default
                }
            }) {
        items(items, key = { it.serverKey + "|" + it.id }) { item ->
            val key = item.serverKey + "|" + item.id
            PosterCard(item, hub.apiFor(item).imageUrl(item), isTv,
                requester = when {
                    key == targetId -> restoreFocus
                    key == focusedKey -> memoryFocus
                    initialFocusRequester != null &&
                        item == items.firstOrNull() -> initialFocusRequester
                    else -> null
                },
                sourceLabel = hub.sourceLabel(item),
                onLongClick = onLongItem?.let { cb -> { cb(item) } },
                onFocused = {
                    focusedKey = key
                    onFocusedItem?.invoke(item, items)
                },
            ) { onItem(item) }
        }
    }
}

@Composable
fun LibrariesScreen(hub: ServerHub, isTv: Boolean,
                    restoreLibraryKey: String? = null,
                    onFocusRestored: () -> Unit = {},
                    onLibrary: (LibraryView) -> Unit) {
    // 先显缓存后台刷新：二次进入瞬间显示，过期重拉，未看数不长期旧
    val librariesCacheKey = remember(hub) {
        "libraries|" + hub.aggregate + "|" +
            hub.visibleAccounts.map { it.key }.sorted().joinToString(",")
    }
    val cachedLibraries = remember(librariesCacheKey) {
        app.lumeplayer.data.PageCacheStore
            .get<Pair<List<Pair<SavedServer, List<LibraryView>>>,
                Map<String, Int>>>(librariesCacheKey)
    }
    // 聚合模式按服务器分组展示全部媒体库；单服务器只显示当前一台
    var groups by remember {
        mutableStateOf(cachedLibraries?.first?.first)
    }
    var unplayedCounts by remember {
        mutableStateOf(cachedLibraries?.first?.second ?: emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    // TV 初始焦点落第一个媒体库卡（从某库返回时落回那个库，A1），
    // 不落左侧导航；只抢一次，列表刷新不抢焦点
    val firstLibFocus = remember { FocusRequester() }
    val restoreLibFocus = remember { FocusRequester() }
    val memoryLibFocus = remember { FocusRequester() }
    var focusedLibKey by remember { mutableStateOf<String?>(null) }
    var initialFocusDone by remember { mutableStateOf(false) }
    // 隐藏媒体库（B8）：长按库卡隐藏，页底「已隐藏」区恢复
    val librariesContext = androidx.compose.ui.platform.LocalContext.current
    val librariesSettings = remember { PlayerSettings(librariesContext) }
    var hiddenKeys by remember {
        mutableStateOf(librariesSettings.hiddenLibraryKeys) }
    var menuLibrary by remember { mutableStateOf<LibraryView?>(null) }
    var internalRestoreKey by remember { mutableStateOf<String?>(null) }
    val visibleGroups = groups?.map { (account, libs) ->
        account to LibraryVisibilityLogic.visibleLibraries(libs, hiddenKeys)
    }?.filter { it.second.isNotEmpty() }
    val hiddenLibs = groups?.flatMap { it.second }?.let {
        LibraryVisibilityLogic.hiddenLibraries(it, hiddenKeys)
    } ?: emptyList()
    val allLibKeys = visibleGroups?.flatMap { it.second }
        ?.map { it.serverKey + "|" + it.id } ?: emptyList()
    val restoreLibTarget = FocusMemoryLogic.fallbackKey(
        internalRestoreKey ?: restoreLibraryKey, allLibKeys)
    // 隐藏/恢复后焦点落邻居或恢复的库（A1）
    var restoredForKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(internalRestoreKey, restoreLibTarget) {
        if (internalRestoreKey != null && restoreLibTarget != null &&
            restoredForKey != internalRestoreKey) {
            restoredForKey = internalRestoreKey
            delay(60)
            if (runCatching { restoreLibFocus.requestFocus() }.isSuccess) {
                internalRestoreKey = null
            }
        }
    }
    LaunchedEffect(groups, isTv) {
        if (isTv && !initialFocusDone &&
            visibleGroups?.any { it.second.isNotEmpty() } == true) {
            initialFocusDone = true
            delay(80)
            runCatching {
                if (restoreLibTarget != null) restoreLibFocus.requestFocus()
                else firstLibFocus.requestFocus()
            }
            if (restoreLibTarget != null) onFocusRestored()
        }
    }
    LaunchedEffect(reload, hub) {
        val ageMs = cachedLibraries?.let {
            System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
        if (!app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                cachedLibraries != null, ageMs,
                app.lumeplayer.data.PageCacheLogic.LIBRARIES_FRESH_MS,
                forced = reload > 0)) return@LaunchedEffect
        error = null
        val results = coroutineScope {
            hub.visibleAccounts.map { account ->
                async {
                    account to runCatching {
                        hub.apiFor(account.key).libraries().map {
                            it.copy(serverLabel = account.title)
                        }
                    }
                }
            }.map { it.await() }
        }
        if (results.isNotEmpty() && results.all { it.second.isFailure }) {
            // 有缓存保留已显示内容不清屏；无缓存才报错
            if (cachedLibraries == null) {
                error = friendlyError(
                    results.first().second.exceptionOrNull() ?: Exception())
                groups = emptyList()
            }
            return@LaunchedEffect
        }
        val loaded = results.map { (account, result) ->
            account to result.getOrDefault(emptyList())
        }.filter { it.second.isNotEmpty() }
        groups = loaded
        // 合集库不算未看数（递归计数与电影库重复，卡片只标「合集」）
        val libs = loaded.flatMap { it.second }
            .filterNot {
                CollectionLogic.isCollectionLibrary(it.collectionType) }
        if (libs.isNotEmpty()) {
            unplayedCounts = coroutineScope {
                libs.map { lib ->
                    async {
                        (lib.serverKey + "|" + lib.id) to runCatching {
                            hub.apiFor(lib).libraryUnplayedCount(lib.id)
                        }.getOrNull()
                    }
                }.map { it.await() }
            }.mapNotNull { (id, count) -> count?.let { id to it } }.toMap()
        }
        app.lumeplayer.data.PageCacheStore.put(librariesCacheKey,
            loaded to unplayedCounts, System.currentTimeMillis())
    }
    when {
        error != null -> ErrorBox(error!!) { reload++ }
        groups == null -> LoadingBox(SkeletonKind.Libraries)
        else -> Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("媒体库", color = TextMain, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                RefreshChip { reload++ }
            }
            Text(listOfNotNull(
                if (hub.isAggregating)
                    "聚合 ${hub.visibleAccounts.size} 个服务器的媒体库"
                else null,
                "长按媒体库可隐藏",
            ).joinToString(" · "), color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(16.dp))
            val gridState = rememberSaveable(
                saver = androidx.compose.foundation.lazy.grid
                    .LazyGridState.Saver) {
                androidx.compose.foundation.lazy.grid.LazyGridState() }
            LazyVerticalGrid(GridCells.Adaptive(if (isTv) 220.dp else 160.dp),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                modifier = Modifier.weight(1f).focusProperties {
                    enter = {
                        if (focusedLibKey != null &&
                            gridState.layoutInfo.visibleItemsInfo
                                .any { it.key == focusedLibKey })
                            memoryLibFocus
                        else FocusRequester.Default
                    }
                }) {
                visibleGroups!!.forEach { (account, libs) ->
                    if (hub.isAggregating) {
                        item(span = { GridItemSpan(maxLineSpan) },
                            key = "group-${account.key}") {
                            Text(AggregateLogic.libraryGroupTitle(account),
                                color = TextMain, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                    items(libs, key = { it.serverKey + "|" + it.id }) { lib ->
                        LibraryCard(
                            name = lib.name,
                            subLabel = listOfNotNull(
                                HomeLogic.libraryTypeLabel(lib.collectionType),
                                HomeLogic.unplayedLabel(
                                    unplayedCounts[lib.serverKey + "|" + lib.id]),
                            ).joinToString(" · ").ifBlank { null },
                            imageUrl = hub.apiFor(lib).libraryImageUrl(lib),
                            isTv = isTv, blurHash = lib.coverBlurHash,
                            fillWidth = true,
                            requester = when {
                                lib.serverKey + "|" + lib.id ==
                                    restoreLibTarget -> restoreLibFocus
                                lib.serverKey + "|" + lib.id ==
                                    focusedLibKey -> memoryLibFocus
                                lib == visibleGroups!!
                                    .firstOrNull { it.second.isNotEmpty() }
                                    ?.second?.firstOrNull() -> firstLibFocus
                                else -> null
                            },
                            onLongClick = { menuLibrary = lib },
                            onFocused = {
                                focusedLibKey = lib.serverKey + "|" + lib.id
                            },
                        ) { onLibrary(lib) }
                    }
                }
            }
            if (hiddenLibs.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("已隐藏的媒体库（${hiddenLibs.size}）",
                    color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Text("隐藏的库不在首页和媒体库页出现，恢复后立即回来。",
                    color = TextDim, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                hiddenLibs.forEach { lib ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .padding(vertical = 4.dp)) {
                        Text(listOfNotNull(lib.name,
                                if (hub.isAggregating) lib.serverLabel
                                else null,
                                HomeLogic.libraryTypeLabel(
                                    lib.collectionType))
                            .joinToString(" · "),
                            color = TextDim, fontSize = 15.sp,
                            modifier = Modifier.weight(1f))
                        Chip("恢复", selected = false) {
                            hiddenKeys = LibraryVisibilityLogic.unhide(
                                hiddenKeys,
                                LibraryVisibilityLogic.keyFor(lib))
                            librariesSettings.hiddenLibraryKeys = hiddenKeys
                            internalRestoreKey =
                                LibraryVisibilityLogic.keyFor(lib)
                        }
                    }
                }
            }
        }
    }
    menuLibrary?.let { lib ->
        GlassAlertDialog(
            onDismissRequest = {
                menuLibrary = null
                internalRestoreKey = LibraryVisibilityLogic.keyFor(lib)
            },
            title = { Text(lib.name) },
            text = {
                Column {
                    DialogChoiceRow("打开媒体库", selected = false) {
                        menuLibrary = null
                        onLibrary(lib)
                    }
                    DialogChoiceRow("隐藏此媒体库", selected = false) {
                        val neighbor = FocusMemoryLogic
                            .neighborAfterRemoval(allLibKeys,
                                LibraryVisibilityLogic.keyFor(lib))
                        hiddenKeys = LibraryVisibilityLogic.hide(
                            hiddenKeys,
                            LibraryVisibilityLogic.keyFor(lib))
                        librariesSettings.hiddenLibraryKeys = hiddenKeys
                        // 隐藏的正是上次位置的库：启动不再恢复到它
                        val last = LibraryVisibilityLogic
                            .decodeLastPosition(
                                librariesSettings.lastPosition)
                        if (last?.library?.let {
                                LibraryVisibilityLogic.keyFor(it) } ==
                            LibraryVisibilityLogic.keyFor(lib)) {
                            librariesSettings.lastPosition =
                                LibraryVisibilityLogic
                                    .encodeLastPosition("Libraries", null)
                        }
                        menuLibrary = null
                        internalRestoreKey = neighbor
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                    menuLibrary = null
                    internalRestoreKey =
                        LibraryVisibilityLogic.keyFor(lib)
                }) { Text("取消") }
            },
        )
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
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val gridState = rememberSaveable(library.id,
        saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState() }
    // 合集库只查 BoxSet 条目（点进合集详情），其它库查电影/剧集/视频
    val includeTypes = CollectionLogic
        .includeTypesForLibrary(library.collectionType)
    val isCollectionLibrary = CollectionLogic
        .isCollectionLibrary(library.collectionType)
    val query = LibraryQuery(sort = sort, filter = filter, year = year,
        includeItemTypes = includeTypes)
    val hasMore = total != null &&
        LibraryPaging.hasMore(nextStart, total!!, lastPageSize)

    // 年份列表单独拉：服务器不支持就不显示年份行；
    // 合集库不拉年份（合集本身无年份，筛了只会筛空）
    LaunchedEffect(library.id) {
        years = if (isCollectionLibrary) emptyList()
            else api.libraryYears(library.id)
    }

    // 首屏/切换排序筛选/年份/重试：有该查询缓存先瞬间显示、
    // 后台刷新整页替换；无缓存才骨架屏。手动刷新强制重拉。
    LaunchedEffect(library.id, sort, filter, year, reload) {
        generation.value += 1
        val gen = generation.value
        val cacheKey = "libraryItems|" + api.cacheScope + "|" +
            library.serverKey + "|" + library.id + "|" + sort + "|" +
            filter + "|" + year + "|" + includeTypes
        val cached = app.lumeplayer.data.PageCacheStore
            .get<Pair<List<MediaItem>, Triple<Int?, Int, Int>>>(cacheKey)
        if (cached != null) {
            items = cached.first.first
            total = cached.first.second.first
            nextStart = cached.first.second.second
            lastPageSize = cached.first.second.third
        }
        val ageMs = cached?.let {
            System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
        if (!app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                cached != null, ageMs,
                app.lumeplayer.data.PageCacheLogic
                    .LIBRARY_ITEMS_FRESH_MS,
                forced = reload > 0)) {
            loadingFirst = false
            return@LaunchedEffect
        }
        loadingFirst = cached == null; loadingMore = false
        error = null; loadMoreError = null
        if (cached == null) {
            items = emptyList(); total = null; nextStart = 0
            lastPageSize = 0
        }
        // 注意：这里不能先 gridState.scrollToItem(0)——首屏时网格还没
        // 画出来（转圈分支），scrollToItem 会一直等布局永不返回，
        // 请求根本发不出去，分类页无限转圈（v0.3.0 修复）。回顶部
        // 放到数据回来、网格画出来之后异步做。
        val page = runCatching {
            withTimeoutOrNull(30_000) {
                api.itemsPage(library.id, LibraryQuery(sort, filter, year,
                    includeItemTypes = includeTypes), 0)
            }
        }
        if (gen == generation.value) {
            page.onSuccess { result ->
                if (result == null) {
                    if (cached == null) {
                        error = "加载超时，请检查服务器连接后重试"
                    }
                } else {
                    items = result.items
                    total = result.totalRecordCount
                    nextStart = result.startIndex + result.items.size
                    lastPageSize = result.items.size
                    app.lumeplayer.data.PageCacheStore.put(cacheKey,
                        result.items to Triple(result.totalRecordCount,
                            nextStart, lastPageSize),
                        System.currentTimeMillis())
                    if (cached == null) {
                        scope.launch {
                            runCatching { gridState.scrollToItem(0) } }
                    }
                }
            }.onFailure {
                if (cached == null) error = friendlyError(it)
            }
            loadingFirst = false
        }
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

    // 从详情返回/弹窗关闭时焦点回到原海报；原海报已不在当前列表
    // （筛选变化/被删）时落第一张，焦点不丢到导航（A1）。
    // 同一恢复目标只处理一次，分页追加不抢焦点。
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    var focusedItemId by remember { mutableStateOf<String?>(null) }
    var internalRestoreId by remember { mutableStateOf<String?>(null) }
    var restoredFor by remember { mutableStateOf<String?>(null) }
    val effectiveRestoreId = internalRestoreId ?: restoreItemId
    val targetId = if (restoredFor == effectiveRestoreId) null
        else FocusMemoryLogic.fallbackKey(
            effectiveRestoreId, items.map { it.id })
    LaunchedEffect(items, targetId) {
        if (targetId != null && effectiveRestoreId != null) {
            restoredFor = effectiveRestoreId
            gridState.scrollToItem(items.indexOfFirst { it.id == targetId })
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                internalRestoreId = null
                onFocusRestored()
            }
        }
    }
    // TV 首次进文件夹：焦点落在第一个视频上，不跳回左侧导航「首页」
    // （真机反馈）；有恢复目标时以恢复为准，切换筛选后不抢焦点
    val firstItemFocus = remember { FocusRequester() }
    var initialFocusDone by remember { mutableStateOf(false) }
    LaunchedEffect(items, isTv) {
        if (isTv && !initialFocusDone && items.isNotEmpty() &&
            effectiveRestoreId == null) {
            initialFocusDone = true
            delay(80)
            runCatching { firstItemFocus.requestFocus() }
        }
    }
    // 用户主动切换排序/筛选/年份后不再做焦点恢复（焦点留在 Chip 上）
    fun userChangedQuery() { restoredFor = effectiveRestoreId }
    var menuItem by remember { mutableStateOf<MediaItem?>(null) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onBack) { Text("‹ 返回", color = Accent, fontSize = 16.sp) }
            Text(library.name, color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            total?.let { t ->
                Spacer(Modifier.width(12.dp))
                Text(
                    if (isCollectionLibrary) {
                        if (items.size < t)
                            "共 $t 个合集 · 已加载 ${items.size}"
                        else "共 $t 个合集"
                    } else if (items.size < t)
                        "共 $t 部 · 已加载 ${items.size}"
                    else "共 $t 部",
                    color = TextDim, fontSize = 13.sp,
                    maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.width(8.dp))
            RefreshChip { reload++ }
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
                when {
                    filter != LibraryFilter.All || year != null ->
                        "没有符合筛选的条目，换个筛选试试"
                    isCollectionLibrary ->
                        "服务器上还没有合集，在 Emby/Jellyfin 里把系列电影加入合集后这里就会出现"
                    else -> "这个媒体库是空的"
                },
                color = TextDim)
            else -> LazyVerticalGrid(GridCells.Adaptive(posterCellDp(isTv)),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                modifier = Modifier.weight(1f).focusProperties {
                    enter = {
                        if (focusedItemId != null &&
                            gridState.layoutInfo.visibleItemsInfo
                                .any { it.key == focusedItemId })
                            memoryFocus
                        else FocusRequester.Default
                    }
                }) {
                items(items, key = { it.id }) { item ->
                    PosterCard(item, api.imageUrl(item), isTv, fillWidth = true,
                        requester = when {
                            item.id == targetId -> restoreFocus
                            item.id == focusedItemId -> memoryFocus
                            item == items.firstOrNull() &&
                                effectiveRestoreId == null -> firstItemFocus
                            else -> null
                        },
                        onLongClick = { menuItem = item },
                        onFocused = { focusedItemId = item.id },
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
                            loadMoreError != null -> TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { loadMore() }) {
                                Text(loadMoreError!!, color = Accent, fontSize = 14.sp)
                            }
                            hasMore -> TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { loadMore() }) {
                                Text("加载更多（已加载 ${items.size} / ${total ?: items.size}）",
                                    color = Accent, fontSize = 14.sp)
                            }
                            else -> Text(
                                if (isCollectionLibrary)
                                    "已显示全部 ${items.size} 个合集"
                                else "已显示全部 ${items.size} 部",
                                color = TextDim, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    menuItem?.let { target ->
        ItemQuickMenu(api, target, onDismiss = {
            menuItem = null
            internalRestoreId = target.id
        }, onOpenDetail = { menuItem = null; onItem(it) })
    }
}

/** 海报墙格宽：紧凑密度一屏更多（设置「外观与动画」可切）。 */
@Composable
private fun posterCellDp(isTv: Boolean): androidx.compose.ui.unit.Dp {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val compact = remember { PlayerSettings(ctx).posterCompact }
    return when {
        isTv && compact -> 140.dp
        isTv -> 170.dp
        compact -> 88.dp
        else -> 104.dp
    }
}

/**
 * 板块「查看全部」/类型筛选共用海报网格页：条目快照直接展示，
 * TV 初始焦点落第一张，返回由导航层恢复上一页焦点。
 */
@Composable
fun ItemGridScreen(hub: ServerHub, title: String, items: List<MediaItem>,
                   isTv: Boolean, onItem: (MediaItem) -> Unit,
                   onBack: () -> Unit, sectionKey: String = "") {
    val firstFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val gridScope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var focusedKey by remember { mutableStateOf<String?>(null) }
    var restoreId by remember { mutableStateOf<String?>(null) }
    var restoredFor by remember { mutableStateOf<String?>(null) }
    var menuItem by remember { mutableStateOf<MediaItem?>(null) }
    // 本地副本：想看清单网格里移出条目后立即消失，不用返回重进
    var gridItems by remember(items) { mutableStateOf(items) }
    val keys = gridItems.map { it.serverKey + "|" + it.id }
    val targetId = if (restoredFor == restoreId) null
        else FocusMemoryLogic.fallbackKey(restoreId, keys)
    // TV 初始焦点只落一次第一张；列表刷新/弹窗关闭不抢回第一张（A1）
    var initialFocusDone by remember { mutableStateOf(false) }
    LaunchedEffect(isTv, gridItems) {
        if (isTv && !initialFocusDone && gridItems.isNotEmpty()) {
            initialFocusDone = true
            delay(80)
            runCatching { firstFocus.requestFocus() }
        }
    }
    val gridState = rememberSaveable(title,
        saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState() }
    LaunchedEffect(gridItems, targetId) {
        if (targetId != null && restoreId != null) {
            restoredFor = restoreId
            gridState.scrollToItem(keys.indexOf(targetId))
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                restoreId = null
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack,
                modifier = Modifier.tvFocusHighlight().focusRequester(backFocus)) {
                Text("‹ 返回", color = Accent, fontSize = 16.sp) }
            Text(title, color = TextMain, fontSize = 24.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(if (gridItems.isNotEmpty() &&
                    gridItems.all { it.isCollection })
                    "共 ${gridItems.size} 个合集"
                else "共 ${gridItems.size} 部",
                color = TextDim, fontSize = 13.sp,
                maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height(12.dp))
        if (gridItems.isEmpty()) {
            Text("这里暂时没有内容", color = TextDim)
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(posterCellDp(isTv)),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                modifier = Modifier.weight(1f).focusProperties {
                    enter = {
                        if (focusedKey != null &&
                            gridState.layoutInfo.visibleItemsInfo
                                .any { it.key == focusedKey })
                            memoryFocus
                        else FocusRequester.Default
                    }
                }) {
                items(gridItems, key = { it.serverKey + "|" + it.id }) { item ->
                    val key = item.serverKey + "|" + item.id
                    PosterCard(item, hub.apiFor(item).imageUrl(item), isTv,
                        fillWidth = true,
                        sourceLabel = hub.sourceLabel(item),
                        requester = when {
                            key == targetId -> restoreFocus
                            key == focusedKey -> memoryFocus
                            item == gridItems.firstOrNull() -> firstFocus
                            else -> null
                        },
                        onLongClick = { menuItem = item },
                        onFocused = { focusedKey = key },
                    ) { onItem(item) }
                }
            }
        }
    }
    menuItem?.let { target ->
        ItemQuickMenu(hub.apiFor(target), target,
            onWatchlistChanged = { item, inWatchlist ->
                // 想看清单网格里移出：立即消失，焦点落邻居；
                // 移空了焦点回返回键，TV 不丢焦点
                if (!inWatchlist &&
                    sectionKey == WatchlistLogic.SECTION_KEY) {
                    val neighbor = FocusMemoryLogic.neighborAfterRemoval(
                        keys, item.serverKey + "|" + item.id)
                    gridItems = gridItems.filterNot {
                        it.serverKey == item.serverKey && it.id == item.id
                    }
                    menuItem = null
                    restoredFor = null
                    restoreId = neighbor
                    if (neighbor == null) {
                        gridScope.launch {
                            delay(60)
                            runCatching { backFocus.requestFocus() }
                        }
                    }
                }
            },
            onDismiss = {
                menuItem = null
                restoreId = target.serverKey + "|" + target.id
            },
            onOpenDetail = { menuItem = null; onItem(it) })
    }
}

/** 详情页类型标签：可点进同类型列表（参照 Plex/Infuse 类型筛选）。 */
@Composable
private fun GenreChips(genres: List<String>, onGenre: (String) -> Unit) {
    if (genres.isEmpty()) return
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(genres.distinct(), key = { it }) { genre ->
            Chip(genre, selected = false) { onGenre(genre) } }
    }
}

/** 同类型列表页：按条目所属服务器查 Genres，聚合时不跨服混查。 */
@Composable
fun GenreItemsScreen(hub: ServerHub, genre: String, serverKey: String,
                     isTv: Boolean, onItem: (MediaItem) -> Unit,
                     onBack: () -> Unit) {
    var items by remember(genre, serverKey) {
        mutableStateOf<List<MediaItem>?>(null) }
    var error by remember(genre, serverKey) { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(genre, serverKey, reload) {
        error = null
        runCatching { items = hub.apiFor(serverKey).genreItems(genre) }
            .onFailure { error = friendlyError(it) }
    }
    when {
        error != null -> ErrorBox(error!!) { reload++ }
        items == null -> LoadingBox(SkeletonKind.PosterGridHeader)
        else -> ItemGridScreen(hub, genre, items!!, isTv, onItem, onBack)
    }
}

/**
 * 长按海报快捷菜单（参照 Infuse/Plex 长按菜单思路，自行实现）：
 * 手机长按海报、TV 长按确认键/菜单键打开；收藏/想看/已看就地切换
 * 并即时反馈（乐观更新，失败回滚并提示），下载先拉详情取版本
 * 再入队（与详情页下载同一条记录，不重复下），也可进详情。
 * TV 打开时焦点落第一项，返回/取消关闭后焦点回原海报。
 */
@Composable
fun ItemQuickMenu(api: EmbyApi, item: MediaItem,
                  fromResume: Boolean = false,
                  onResumeRemoved: (MediaItem) -> Unit = {},
                  onMarkedPlayed: (MediaItem) -> Unit = {},
                  onWatchlistChanged: (MediaItem, Boolean) -> Unit =
                      { _, _ -> },
                  onDismiss: () -> Unit,
                  onOpenDetail: (MediaItem) -> Unit) {
    var current by remember(item.id, item.serverKey) { mutableStateOf(item) }
    val menuContext = androidx.compose.ui.platform.LocalContext.current
    var inWatchlist by remember(item.id, item.serverKey) {
        mutableStateOf(PlayerSettings(menuContext)
            .isInWatchlist(item, api.accountKey))
    }
    var busy by remember(item.id) { mutableStateOf(false) }
    var feedback by remember(item.id) { mutableStateOf<String?>(null) }
    var error by remember(item.id) { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val firstFocus = remember(item.id) { FocusRequester() }

    fun toggleFavorite() {
        if (busy) return
        val before = current; val target = !current.isFavorite
        busy = true; error = null
        current = DetailLogic.applyFavorite(current, target)
        feedback = if (target) "已收藏" else "已取消收藏"
        scope.launch {
            runCatching { api.setFavorite(current.id, target) }
                .onSuccess { confirmed ->
                    if (confirmed != target) {
                        current = DetailLogic.applyFavorite(before, confirmed)
                    }
                }
                .onFailure {
                    current = before; feedback = null
                    error = "收藏操作失败，请检查服务器连接后重试"
                }
            busy = false
        }
    }

    /** 想看切换：本地清单即时生效，不走服务器（与收藏区分）。 */
    fun toggleWatchlist() {
        error = null
        val target = PlayerSettings(context)
            .toggleWatchlist(current, api.accountKey)
        inWatchlist = target
        feedback = if (target) "已加入想看，可在首页「想看清单」找到"
            else "已移出想看"
        onWatchlistChanged(current, target)
    }

    fun togglePlayed() {
        if (busy) return
        val before = current; val target = !current.played
        busy = true; error = null
        current = DetailLogic.applyPlayed(current, target)
        feedback = if (target) "已标记已看" else "已取消已看"
        val itemId = current.id
        scope.launch {
            runCatching { api.setPlayed(itemId, target) }
                .onSuccess { confirmed ->
                    if (confirmed != target) {
                        current = DetailLogic.applyPlayed(before, confirmed)
                    }
                }
                .onFailure {
                    current = before; feedback = null
                    error = "已看操作失败，请检查服务器连接后重试"
                }
            busy = false
            // 继续观看里标已看：首页立即移除该条目（A5）
            if (fromResume && target && error == null) {
                onMarkedPlayed(before)
            }
        }
    }

    /** 从继续观看移除：本机隐藏先行（立即消失），服务器清进度同步。 */
    fun removeFromResume() {
        if (busy) return
        busy = true; error = null; feedback = "正在移除…"
        val target = current
        PlayerSettings(context).addHiddenResume(ResumeLogic.keyFor(target))
        scope.launch {
            // 服务器清进度/HideFromResume；失败也已本机隐藏兜底，
            // 首页照常立即移除，不让用户对着失败提示干等
            runCatching { api.clearResumeProgress(target.id) }
            busy = false
            onResumeRemoved(target)
        }
    }

    fun download() {
        if (busy) return
        busy = true; error = null; feedback = "正在准备下载…"
        scope.launch {
            // 列表条目通常不带版本信息：先拉详情取第一个版本，
            // 与详情页下载共用同一 key，避免重复下载同一部片
            val detail = runCatching { api.itemDetail(current.id) }
                .getOrNull()
            val target = detail ?: current
            DownloadManager.init(context)
            DownloadManager.enqueue(api, target,
                target.mediaSources.firstOrNull())
            feedback = "已加入下载，可在「下载」页查看进度"
            busy = false
        }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(current.displayTitle, maxLines = 2,
            overflow = TextOverflow.Ellipsis) },
        text = {
            LaunchedEffect(item.id) {
                delay(50)
                runCatching { firstFocus.requestFocus() }
            }
            Column {
                DialogChoiceRow(
                    if (current.isCollection) "查看合集" else "查看详情",
                    selected = false,
                    requester = firstFocus) {
                    onDismiss(); onOpenDetail(current)
                }
                if (QuickMenuLogic.canRemoveFromResume(current, fromResume)) {
                    DialogChoiceRow("✕ 从继续观看移除", selected = false) {
                        removeFromResume()
                    }
                }
                DialogChoiceRow(
                    (if (current.isFavorite) "♥ " else "♡ ") +
                        QuickMenuLogic.favoriteActionLabel(current.isFavorite),
                    selected = current.isFavorite) { toggleFavorite() }
                if (QuickMenuLogic.canToggleWatchlist(current)) {
                    DialogChoiceRow(
                        "🔖 " + QuickMenuLogic
                            .watchlistActionLabel(inWatchlist),
                        selected = inWatchlist) { toggleWatchlist() }
                }
                if (QuickMenuLogic.canTogglePlayed(current)) {
                    DialogChoiceRow(
                        (if (current.played) "✓ " else "○ ") +
                            QuickMenuLogic.playedActionLabel(current.played),
                        selected = current.played) { togglePlayed() }
                }
                if (QuickMenuLogic.canDownload(current)) {
                    val entry = DownloadManager.entryFor(
                        current.serverKey, current.id,
                        current.mediaSources.firstOrNull()?.id)
                    DialogChoiceRow(
                        when (entry?.status) {
                            DownloadStatus.Done -> "⬇ 已下载（离线可看）"
                            DownloadStatus.Downloading ->
                                "⬇ 下载中 ${(entry.progress * 100).toInt()}%"
                            DownloadStatus.Paused -> "⬇ 继续下载"
                            DownloadStatus.Failed -> "⬇ 重试下载"
                            else -> "⬇ 下载"
                        },
                        selected = entry?.status == DownloadStatus.Done) {
                        download()
                    }
                }
                feedback?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Accent, fontSize = 13.sp)
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFF7A7A), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
fun DetailScreen(api: EmbyApi, itemId: String, isTv: Boolean,
                 sourceLabel: String? = null,
                 onPlay: (MediaItem, MediaSource?) -> Unit,
                 onCast: (MediaItem, MediaSource?) -> Unit,
                 onItem: (MediaItem) -> Unit,
                 onPerson: (Person) -> Unit,
                 onGenre: (String, String) -> Unit = { _, _ -> },
                 onBack: () -> Unit) {
    // 先显缓存后台刷新：续播/收藏/已看易变，新鲜期仅几秒、过期必拉
    val detailCacheKey = remember(api, itemId) {
        "detail|" + api.cacheScope + "|" + itemId }
    val cachedDetail = remember(detailCacheKey) {
        app.lumeplayer.data.PageCacheStore
            .get<Pair<MediaItem, List<MediaItem>>>(detailCacheKey)
    }
    var item by remember(itemId) {
        mutableStateOf(cachedDetail?.first?.first
            ?.let(DetailLogic::sanitizeForDetail)) }
    var similar by remember(itemId) {
        mutableStateOf(DetailLogic.dedupeItems(
            cachedDetail?.first?.second ?: emptyList())) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedSource by remember(itemId) { mutableStateOf(0) }
    var reload by remember { mutableStateOf(0) }
    var onlineSubtitleDialog by remember(itemId) { mutableStateOf(false) }
    // 在线字幕弹窗关闭后焦点回字幕图标按钮（A1）
    val subtitleButtonFocus = remember { FocusRequester() }
    val detailScope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    fun closeSubtitleDialog() {
        onlineSubtitleDialog = false
        detailScope.launch {
            delay(60)
            runCatching { subtitleButtonFocus.requestFocus() }
        }
    }
    var subtitleSavedHint by remember(itemId) { mutableStateOf<String?>(null) }
    val detailContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(itemId, reload) {
        // 季集与详情并行预取：不等详情回来再串行拉季集，
        // 结果进季集缓存，SeriesDetail 直接命中先显
        if (cachedDetail?.first?.first?.isSeries != false) {
            val seriesKey = "series|" + api.cacheScope + "|" + itemId
            val cachedSeries = app.lumeplayer.data.PageCacheStore
                .get<Pair<List<MediaItem>, List<MediaItem>>>(seriesKey)
            val seriesAge = cachedSeries?.let {
                System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
            if (app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                    cachedSeries != null, seriesAge,
                    app.lumeplayer.data.PageCacheLogic.VOLATILE_FRESH_MS,
                    forced = reload > 0)) {
                detailScope.launch {
                    runCatching {
                        // async 子协程异常会取消父作用域冒泡闪退，
                        // 必须在 async 内部捕获（电影无剧集接口 404）
                        val epsDeferred = async {
                            runCatching { api.episodes(itemId) }
                                .getOrDefault(emptyList()) }
                        val seasDeferred = async {
                            runCatching { api.seasons(itemId) }
                                .getOrDefault(emptyList()) }
                        val eps = epsDeferred.await()
                        val seas = seasDeferred.await()
                        if (eps.isNotEmpty()) {
                            app.lumeplayer.data.PageCacheStore.put(
                                seriesKey, seas to eps,
                                System.currentTimeMillis())
                        }
                    }
                }
            }
        }
        val ageMs = cachedDetail?.let {
            System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
        if (app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                cachedDetail != null, ageMs,
                app.lumeplayer.data.PageCacheLogic.VOLATILE_FRESH_MS,
                forced = reload > 0)) {
            error = null
            runCatching { api.itemDetail(itemId) }
                .onSuccess { rawLoaded ->
                    val loaded = DetailLogic.sanitizeForDetail(rawLoaded)
                    item = loaded
                    app.lumeplayer.data.PageCacheStore.put(
                        detailCacheKey, loaded to similar,
                        System.currentTimeMillis())
                }
                .onFailure {
                    if (cachedDetail == null) error = friendlyError(it)
                }
        }
        // 预取播放协商（60 秒时效）：点播放直接命中，起播更快；
        // 剧集预取继续观看那一集
        item?.let { loaded ->
            if (loaded.isPlayable) {
                api.prefetchPlayback(loaded.id,
                    loaded.mediaSources.firstOrNull()?.id)
            }
        }
    }
    // 相似推荐单独加载：失败只是不显示该行，不阻断详情；
    // 有缓存先显示，过期后台刷新
    LaunchedEffect(itemId) {
        val ageMs = cachedDetail?.let {
            System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
        if (app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                cachedDetail != null, ageMs,
                app.lumeplayer.data.PageCacheLogic
                    .LIBRARY_ITEMS_FRESH_MS, forced = false)) {
            val fetched = runCatching { api.similarItems(itemId) }
                .getOrNull()
            if (fetched != null) {
                similar = DetailLogic.dedupeItems(fetched)
                item?.let { loaded ->
                    app.lumeplayer.data.PageCacheStore.put(
                        detailCacheKey, loaded to fetched,
                        System.currentTimeMillis())
                }
            }
        }
    }
    val current = item
    when {
        error != null -> ErrorBox(error!!) { reload++ }
        current == null -> LoadingBox(SkeletonKind.Detail)
        current.isCollection -> CollectionDetailScreen(api, current,
            similar, isTv, sourceLabel, onPlay, onCast, onItem,
            onPerson, onGenre, onBack)
        current.isSeries -> SeriesDetailScreen(api, current, similar, isTv,
            onPlay, onCast, onItem, onPerson, onGenre, onBack)
        else -> {
            val source = current.mediaSources.getOrNull(selectedSource)
            val isDv = DolbyVision.isDolbyVision(source)
            val ambience = rememberAmbienceColor(
                api.imageUrl(current, "Backdrop", 320))
            Column(Modifier.fillMaxSize().ambienceBackground(ambience)
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalGlassBottomInset.current)) {
                Box(Modifier.fillMaxWidth()
                        .then(if (isTv) Modifier.height(300.dp)
                            else Modifier.aspectRatio(16f / 9f))
                    .background(Surface2)) {
                    api.imageUrl(current, "Backdrop", if (isTv) 1280 else 960)?.let {
                        SafeAsyncImage(it, current.name, Modifier.matchParentSize(),
                            blurHash = current.backdropBlurHash,
                            placeholderSeed = current.id)
                    }
                    TextButton(onClick = onBack, modifier = Modifier.tvFocusHighlight().padding(8.dp)) {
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
                        if (isDv) "杜比视界" else source?.videoStream?.videoRangeType,
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(meta, color = TextDim, fontSize = 14.sp)
                    }
                    GenreChips(current.genres) { onGenre(it, current.serverKey) }
                    Spacer(Modifier.height(20.dp))
                    // 有续播进度时双入口：继续播放 + 从头播放
                    val playFocus = remember { FocusRequester() }
                    LaunchedEffect(isTv) {
                        if (isTv) {
                            delay(80)
                            runCatching { playFocus.requestFocus() }
                        }
                    }
                    // 继续播放独占一行（真机反馈：与从头播放并排时
                    // 标题+时间被挤压换行）；从头播放改为下方图标行
                    // 的纯图标按钮，点击有按压/焦点反馈。
                    Button(onClick = { onPlay(current, source) },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                            .focusRequester(playFocus)
                            .tvFocusHighlight()) {
                        Text(
                            if (DetailLogic.hasResume(current))
                                "▶ 继续播放 ${Ticks.formatDuration(current.playbackPositionTicks)}"
                            else "▶ 播放",
                            fontSize = 16.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(12.dp))
                    DetailToggleRow(api, current, onItemChanged = {
                        item = it
                        app.lumeplayer.data.PageCacheStore.put(
                            detailCacheKey, it to similar,
                            System.currentTimeMillis())
                    }) {
                        if (DetailLogic.hasResume(current)) {
                            DetailIconButton(Icons.Filled.Replay, "从头播放",
                                selected = false) {
                                onPlay(DetailLogic.restartItem(current), source)
                            }
                        }
                        DetailIconButton(Icons.Filled.Cast, "投屏", selected = false) { onCast(current, source) }
                        val downloadEntry = DownloadManager.entryFor(
                            current.serverKey, current.id, source?.id)
                        DetailIconButton(Icons.Filled.Download,
                            when (downloadEntry?.status) {
                                DownloadStatus.Done -> "已下载"
                                DownloadStatus.Paused -> "继续下载"
                                DownloadStatus.Failed -> "重试下载"
                                else -> "下载"
                            },
                            selected = downloadEntry?.status ==
                                DownloadStatus.Done,
                            badge = if (downloadEntry?.status ==
                                DownloadStatus.Downloading)
                                "${(downloadEntry.progress * 100).toInt()}%"
                                else null) {
                            DownloadManager.init(detailContext)
                            DownloadManager.enqueue(api, current, source)
                        }
DetailIconButton(Icons.Filled.Subtitles, "在线字幕", selected = false,
                            requester = subtitleButtonFocus) {
                            onlineSubtitleDialog = true
                        }
                        DetailIconButton(Icons.Filled.Share, "海报长图",
                            selected = false) {
                            detailScope.launch {
                                val file = generatePosterLongImage(
                                    detailContext, api, current)
                                val uri = file?.let {
                                    saveImageToAlbum(detailContext, it,
                                        it.name)
                                }
                                subtitleSavedHint = if (uri != null) {
                                    shareImage(detailContext, uri,
                                        current.displayTitle)
                                    "海报长图已保存到相册 Pictures/LumePlayer"
                                } else "海报长图生成失败，请重试"
                            }
                        }
                    }
                    subtitleSavedHint?.let { hint ->
                        Spacer(Modifier.height(8.dp))
                        Text(hint, color = TextDim, fontSize = 13.sp)
                    }
                    if (onlineSubtitleDialog) {
                        OnlineSubtitleDialog(current,
                            onDismiss = { closeSubtitleDialog() }
                        ) { file, result ->
                            closeSubtitleDialog()
                            // 本条目记住下载好的文件直接用；整季记住在线
                            // 选择，下一集播放时自动搜最佳匹配
                            val settings = PlayerSettings(detailContext)
                            settings.setSubtitleChoice(
                                SubtitleChoiceLogic.memoryKey(null, null,
                                    current.id),
                                SubtitleChoice.LocalFile(
                                    file.absolutePath, result.name))
                            settings.setSubtitleChoice(
                                SubtitleChoiceLogic.memoryKey(current.seriesId,
                                    current.parentIndexNumber, current.id),
                                SubtitleChoice.Online(
                                    result.languages.firstOrNull()))
                            subtitleSavedHint =
                                "字幕已下载，播放时自动加载：${result.simpleName}"
                        }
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
                    PeopleRow(api, current.people, isTv, onPerson)
                    SimilarRow(api, similar, isTv, onItem)
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }
}

/**
 * 详情页图标操作按钮：纯图标圆形按钮（收藏/想看/已看/投屏/下载/字幕），
 * 选中态高亮，label 只作无障碍说明不显示文字；下载进度用小徽标。
 * TV 可聚焦。
 */
@Composable
private fun DetailIconButton(icon: ImageVector, label: String,
                             selected: Boolean, enabled: Boolean = true,
                             badge: String? = null,
                             requester: FocusRequester? = null,
                             onClick: () -> Unit) {
    Box(contentAlignment = Alignment.TopEnd) {
        Box(
            // 紧凑尺寸：图标行最多 7 个按钮（收藏/想看/已看/从头/
            // 投屏/下载/字幕），44dp+8dp 间距窄屏靠 FlowRow 换行，
            // 不把末尾按钮挤成一条线。
            Modifier.size(44.dp)
                // 玻璃圆按钮：未选中半透明透氛围背景，选中强调色玻璃
                .glassSurface(androidx.compose.foundation.shape.CircleShape,
                    tint = if (selected) Accent else Surface2,
                    alpha = if (selected) 0.92f
                        else GlassLogic.ICON_BUTTON_ALPHA,
                    shadowDp = 5.dp)
                .then(if (requester != null)
                    Modifier.focusRequester(requester) else Modifier)
                .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape) { if (enabled) onClick() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label,
                tint = when {
                    !enabled -> TextDim
                    selected -> Color.White
                    else -> TextMain
                },
                modifier = Modifier.size(22.dp))
        }
        if (badge != null) {
            Text(badge, color = Color.White, fontSize = 10.sp,
                modifier = Modifier.background(Accent,
                    RoundedCornerShape(8.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp))
        }
    }
}

/**
 * 收藏/想看/已看切换行：收藏/已看点击立即乐观更新界面，服务器
 * 确认后以服务器状态为准，失败回滚并给出中文提示；想看是本地
 * 清单（书签图标，与收藏爱心区分）即时生效。trailing 放投屏等
 * 附加按钮。图标行用 FlowRow：窄屏按钮多了自动换行不挤压，
 * TV 宽屏仍一行、遥控左右/上下都能到达。
 */
@Composable
private fun DetailToggleRow(api: EmbyApi, item: MediaItem,
                            onItemChanged: (MediaItem) -> Unit,
                            onPlayedChanged: () -> Unit = {},
                            // 合集不给「标记已看」：服务器对 BoxSet
                            // 标已看可能连带内含全部条目，语义不清
                            showPlayed: Boolean = true,
                            trailing: @Composable () -> Unit = {}) {
    var busy by remember(item.id) { mutableStateOf(false) }
    var actionError by remember(item.id) { mutableStateOf<String?>(null) }
    var feedback by remember(item.id) { mutableStateOf<String?>(null) }
    val detailContext = androidx.compose.ui.platform.LocalContext.current
    var inWatchlist by remember(item.id, item.serverKey) {
        mutableStateOf(PlayerSettings(detailContext)
            .isInWatchlist(item, api.accountKey))
    }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }

    fun toggleWatchlist() {
        actionError = null
        val target = PlayerSettings(detailContext)
            .toggleWatchlist(item, api.accountKey)
        inWatchlist = target
        feedback = if (target) "已加入想看，可在首页「想看清单」找到"
            else "已移出想看"
    }

    fun toggleFavorite() {
        if (busy) return
        val before = item
        val target = !item.isFavorite
        busy = true; actionError = null
        feedback = if (target) "已收藏" else "已取消收藏"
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
        feedback = if (target) "已标记已看" else "已取消已看"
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
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetailIconButton(
                if (item.isFavorite) Icons.Filled.Favorite
                else Icons.Filled.FavoriteBorder,
                DetailLogic.favoriteLabel(item.isFavorite),
                selected = item.isFavorite, enabled = !busy) {
                toggleFavorite()
            }
            if (WatchlistLogic.canAdd(item)) {
                DetailIconButton(
                    if (inWatchlist) Icons.Filled.Bookmark
                    else Icons.Filled.BookmarkBorder,
                    WatchlistLogic.detailLabel(inWatchlist),
                    selected = inWatchlist) { toggleWatchlist() }
            }
            if (showPlayed) {
                DetailIconButton(
                    if (item.played) Icons.Filled.CheckCircle
                    else Icons.Filled.RadioButtonUnchecked,
                    DetailLogic.playedLabel(item.played),
                    selected = item.played, enabled = !busy) {
                    togglePlayed() }
            }
            trailing()
        }
        feedback?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = Accent, fontSize = 13.sp)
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
            .then(if (selectable) Modifier.focusableClickable(onClick = onClick) else Modifier)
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
                                "Subtitle" -> "字幕"
                                else -> stream.type.ifBlank { "其他" }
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

/** 演职员横行：头像/姓名/角色，点进人物作品页（TV 遥控器可聚焦）。 */
@Composable
private fun PeopleRow(api: EmbyApi, people: List<Person>, isTv: Boolean,
                      onPerson: (Person) -> Unit) {
    val display = DetailLogic.displayPeople(people)
    if (display.isEmpty()) return
    Spacer(Modifier.height(20.dp))
    Text("演职员", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(display, key = {
            it.id + "|" + it.name + "|" + (it.role ?: it.type ?: "")
        }) { person ->
            Box(Modifier.width(if (isTv) 110.dp else 92.dp)) {
                PersonCard(api, person) { onPerson(person) }
            }
        }
    }
}

/** 人物卡：头像（无图显示首字）+ 姓名 + 角色/职务，整卡可聚焦点击。 */
@Composable
private fun PersonCard(api: EmbyApi, person: Person,
                       sourceLabel: String? = null, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(10.dp)).background(Surface2)
            .focusableClickable(onClick = onClick),
            contentAlignment = Alignment.Center) {
            val url = api.personImageUrl(person)
            if (url != null) {
                SafeAsyncImage(url, person.name, Modifier.matchParentSize())
            } else {
                Text(person.name.take(1), color = TextDim, fontSize = 28.sp)
            }
            SourceBadge(sourceLabel, Modifier.align(Alignment.TopStart))
        }
        Spacer(Modifier.height(6.dp))
        Text(person.name, color = TextMain, fontSize = 13.sp,
            fontWeight = FontWeight.Medium, maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp))
        person.roleLabel?.let {
            Text(it, color = TextDim, fontSize = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp))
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
    var menuItem by remember { mutableStateOf<MediaItem?>(null) }
    var restoreId by remember { mutableStateOf<String?>(null) }
    PosterRow(api, similar, isTv, contentPaddingDp = 0,
        restoreItemId = restoreId,
        onFocusRestored = { restoreId = null },
        onLongItem = { menuItem = it }) { onItem(it) }
    menuItem?.let { target ->
        ItemQuickMenu(api, target, onDismiss = {
            menuItem = null
            restoreId = target.serverKey + "|" + target.id
        }, onOpenDetail = { menuItem = null; onItem(it) })
    }
}


/**
 * 合集详情页（B2）：合集简介 + 内含电影/剧集网格（按年份升序）。
 * 点条目进各自详情（可播放/选版本），长按出快捷菜单；主按钮直接
 * 播放看到一半/第一部未看的（只有剧集时打开第一部剧）。
 * TV 焦点：进页落主按钮，从子条目详情返回落回原海报，
 * 长按菜单关闭落回原海报，空合集落返回键，焦点不丢到导航。
 * 聚合多服务器时合集与内含条目都带来源角标（同一台服务器）。
 */
@Composable
private fun CollectionDetailScreen(api: EmbyApi, collection: MediaItem,
                                   similar: List<MediaItem>, isTv: Boolean,
                                   sourceLabel: String?,
                                   onPlay: (MediaItem, MediaSource?) -> Unit,
                                   onCast: (MediaItem, MediaSource?) -> Unit,
                                   onItem: (MediaItem) -> Unit,
                                   onPerson: (Person) -> Unit,
                                   onGenre: (String, String) -> Unit,
                                   onBack: () -> Unit) {
    var collectionState by remember(collection.id) {
        mutableStateOf(collection) }
    var children by remember(collection.id) {
        mutableStateOf<List<MediaItem>?>(null) }
    var error by remember(collection.id) { mutableStateOf<String?>(null) }
    var reload by remember(collection.id) { mutableStateOf(0) }
    var menuItem by remember(collection.id) {
        mutableStateOf<MediaItem?>(null) }
    val playFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    val memoryFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    // 从子条目详情返回时焦点回原海报（saveable 跨导航保留，A1）
    var focusedKey by rememberSaveable(collection.id) {
        mutableStateOf<String?>(null) }
    var internalRestoreKey by remember(collection.id) {
        mutableStateOf<String?>(null) }
    val gridState = rememberSaveable(collection.id,
        saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState() }

    LaunchedEffect(collection.id, reload) {
        error = null
        runCatching { api.collectionChildren(collection.id) }
            .onSuccess { children = it }
            .onFailure { error = friendlyError(it) }
    }
    val list = children ?: emptyList()
    val entry = CollectionLogic.pickEntry(list)
    val playLabel = CollectionLogic.playButtonLabel(list)
    // 预取主按钮条目的播放协商，点播放直接命中（与电影详情一致）
    LaunchedEffect(entry?.id) {
        entry?.takeIf { it.isPlayable }?.let {
            api.prefetchPlayback(it.id, it.mediaSources.firstOrNull()?.id)
        }
    }
    fun openEntry() {
        val target = entry ?: return
        if (target.isPlayable) {
            onPlay(target, target.mediaSources.firstOrNull())
        } else {
            onItem(target)
        }
    }
    val targetKey = (internalRestoreKey ?: focusedKey)
        ?.takeIf { key -> list.any { it.serverKey + "|" + it.id == key } }
    // TV 初始焦点只抢一次：有返回恢复目标落原海报，
    // 否则落主按钮（空合集落返回键），不落左侧导航
    var initialFocusDone by remember(collection.id) {
        mutableStateOf(false) }
    LaunchedEffect(children, isTv) {
        if (isTv && !initialFocusDone && children != null) {
            initialFocusDone = true
            delay(80)
            when {
                targetKey != null -> {
                    val index = list.indexOfFirst {
                        it.serverKey + "|" + it.id == targetKey }
                    // 网格第 0 项是页眉，子条目从第 2 项起
                    if (index >= 0) {
                        runCatching { gridState.scrollToItem(index + 2) }
                        delay(50)
                    }
                    runCatching { restoreFocus.requestFocus() }
                }
                playLabel != null ->
                    runCatching { playFocus.requestFocus() }
                list.isNotEmpty() ->
                    runCatching { firstFocus.requestFocus() }
                else -> runCatching { backFocus.requestFocus() }
            }
        }
    }
    // 长按菜单关闭后焦点回原海报
    LaunchedEffect(internalRestoreKey) {
        if (internalRestoreKey != null) {
            delay(60)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                internalRestoreKey = null
            }
        }
    }

    when {
        error != null -> ErrorBox(error!!) { reload++ }
        children == null -> LoadingBox(SkeletonKind.Detail)
        else -> {
            val ambience = rememberAmbienceColor(
                api.imageUrl(collectionState, "Backdrop", 320))
            LazyVerticalGrid(GridCells.Adaptive(posterCellDp(isTv)),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = LocalGlassBottomInset.current),
                modifier = Modifier.fillMaxSize()
                    .ambienceBackground(ambience)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .focusProperties {
                        enter = {
                            if (focusedKey != null &&
                                gridState.layoutInfo.visibleItemsInfo
                                    .any { it.key == focusedKey })
                                memoryFocus
                            else FocusRequester.Default
                        }
                    }) {
                item(span = { GridItemSpan(maxLineSpan) },
                    key = "collection-header") {
                    Column {
                        Box(Modifier.fillMaxWidth()
                                .then(if (isTv) Modifier.height(280.dp)
                                    else Modifier.aspectRatio(16f / 9f))
                                .clip(RoundedCornerShape(16.dp))
                                .background(Surface2)) {
                            api.imageUrl(collectionState, "Backdrop",
                                if (isTv) 1280 else 960)?.let {
                                SafeAsyncImage(it, collectionState.name,
                                    Modifier.matchParentSize(),
                                    blurHash =
                                        collectionState.backdropBlurHash,
                                    placeholderSeed = collectionState.id)
                            }
                            TextButton(onClick = onBack,
                                modifier = Modifier.tvFocusHighlight().padding(8.dp)
                                    .focusRequester(backFocus)) {
                                Text("‹ 返回", color = Color.White,
                                    fontSize = 16.sp)
                            }
                            SourceBadge(sourceLabel,
                                Modifier.align(Alignment.TopEnd)
                                    .padding(8.dp))
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(collectionState.name, color = TextMain,
                            fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        val meta = listOfNotNull(
                            CollectionLogic.SECTION_TITLE,
                            CollectionLogic.summary(list).ifBlank { null },
                            collectionState.communityRating
                                ?.let { "★ %.1f".format(it) },
                            collectionState.unplayedItemCount
                                ?.takeIf { it > 0 }?.let { "未看 $it 部" },
                            collectionState.officialRating,
                        ).joinToString("  ·  ")
                        Spacer(Modifier.height(6.dp))
                        Text(meta, color = TextDim, fontSize = 14.sp)
                        GenreChips(collectionState.genres) {
                            onGenre(it, collectionState.serverKey) }
                        if (playLabel != null) {
                            Spacer(Modifier.height(18.dp))
                            Button(onClick = { openEntry() },
                                modifier = Modifier.fillMaxWidth()
                                    .height(52.dp)
                                    .focusRequester(playFocus)
                                    .tvFocusHighlight()) {
                                Text(playLabel, fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        DetailToggleRow(api, collectionState,
                            onItemChanged = { collectionState = it },
                            showPlayed = false) {
                            if (entry != null && entry.isPlayable) {
                                DetailIconButton(Icons.Filled.Cast, "投屏",
                                    selected = false) {
                                    onCast(entry,
                                        entry.mediaSources.firstOrNull())
                                }
                            }
                        }
                        collectionState.overview?.let {
                            Spacer(Modifier.height(16.dp))
                            ExpandableOverview(it)
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) },
                    key = "collection-contents-title") {
                    Text("合集内容", color = TextMain,
                        fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        modifier = Modifier.padding(top = 8.dp))
                }
                if (list.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) },
                        key = "collection-empty") {
                        Text("这个合集暂时没有内容，可能内含条目已被移除",
                            color = TextDim, fontSize = 14.sp)
                    }
                }
                items(list, key = { it.serverKey + "|" + it.id }) { item ->
                    val key = item.serverKey + "|" + item.id
                    PosterCard(item, api.imageUrl(item), isTv,
                        fillWidth = true,
                        sourceLabel = sourceLabel,
                        requester = when {
                            key == targetKey -> restoreFocus
                            key == focusedKey -> memoryFocus
                            item == list.firstOrNull() -> firstFocus
                            else -> null
                        },
                        onLongClick = {
                            focusedKey = key
                            menuItem = item
                        },
                        onFocused = { focusedKey = key },
                    ) { onItem(item) }
                }
                item(span = { GridItemSpan(maxLineSpan) },
                    key = "collection-footer") {
                    Column {
                        PeopleRow(api, collectionState.people, isTv,
                            onPerson)
                        SimilarRow(api, similar, isTv, onItem)
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
    menuItem?.let { target ->
        ItemQuickMenu(api, target,
            onDismiss = {
                menuItem = null
                focusedKey = target.serverKey + "|" + target.id
                internalRestoreKey = target.serverKey + "|" + target.id
            },
            onOpenDetail = { menuItem = null; onItem(it) })
    }
}

/** 电视剧详情页：季切换 + 集列表 + 继续观看定位到具体集。 */
@Composable
private fun SeriesDetailScreen(api: EmbyApi, series: MediaItem,
                               similar: List<MediaItem>, isTv: Boolean,
                               onPlay: (MediaItem, MediaSource?) -> Unit,
                               onCast: (MediaItem, MediaSource?) -> Unit,
                               onItem: (MediaItem) -> Unit,
                               onPerson: (Person) -> Unit,
                               onGenre: (String, String) -> Unit,
                               onBack: () -> Unit) {
    // 收藏/已看状态本地乐观更新，不等整页重拉
    var seriesState by remember(series.id) { mutableStateOf(series) }
    // 季集先显缓存：再次进入详情瞬间显示，后台并行刷新；
    // 此前季集无缓存且串行拉、整页骨架等两接口都回才显示，
    // 每次进连续剧详情都慢（wei 反馈）
    val seriesCacheKey = remember(api, series.id) {
        "series|" + api.cacheScope + "|" + series.id }
    val cachedSeries = remember(seriesCacheKey) {
        app.lumeplayer.data.PageCacheStore
            .get<Pair<List<MediaItem>, List<MediaItem>>>(seriesCacheKey)
    }
    var seasons by remember(series.id) {
        mutableStateOf(cachedSeries?.first?.first) }
    var episodes by remember(series.id) {
        mutableStateOf(cachedSeries?.first?.second) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var selectedSeasonId by remember { mutableStateOf<String?>(null) }
    // A6 选集定位/跳集状态：当前范围、已定位高亮集、焦点集、
    // 跨季待跳集、数字键输入缓冲、进详情是否已自动定位过
    var selectedRangeIndex by remember { mutableStateOf(0) }
    var highlightedEpisodeId by remember { mutableStateOf<String?>(null) }
    var focusedEpisodeId by remember { mutableStateOf<String?>(null) }
    // 顶部播放按钮跟随用户选中的集（焦点/跳集/点集/切季都更新）；
    // 没选过时为 null，顶部播继续观看集（wei 反馈选了集顶部
    // 还是播本季第一集）
    var selectedPlayEpisodeId by remember(series.id) {
        mutableStateOf<String?>(null) }
    var pendingJump by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var digitBuffer by remember { mutableStateOf("") }
    var locatedForSeriesId by remember { mutableStateOf<String?>(null) }
    var downloadHint by remember(series.id) { mutableStateOf<String?>(null) }
    var confirmSeasonDownload by remember(series.id) { mutableStateOf(false) }
    // 选集多选下载：长按单集菜单「多选下载」或点「多选」进入，
    // 点选/全选/选到此处（锚点=上次点选集），已下载自动跳过
    var episodeSelecting by remember(series.id) { mutableStateOf(false) }
    var selectedEpisodeIds by remember(series.id) {
        mutableStateOf<Set<String>>(emptySet()) }
    var episodeAnchorId by remember(series.id) {
        mutableStateOf<String?>(null) }
    val episodeListState = rememberLazyListState()
    // 多版本集：点集后先选版本再播放/投屏
    var pendingEpisode by remember { mutableStateOf<Pair<MediaItem, Boolean>?>(null) }
    // 版本弹窗关闭后焦点回被点的那一集（A1）
    val episodeFocusRequesters = remember {
        mutableMapOf<String, FocusRequester>() }
    val seriesScope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val seriesContext = androidx.compose.ui.platform.LocalContext.current
    fun closeVersionDialog(ep: MediaItem) {
        pendingEpisode = null
        seriesScope.launch {
            delay(60)
            runCatching {
                episodeFocusRequesters[ep.id]?.requestFocus() }
        }
    }

    LaunchedEffect(series.id, reload) {
        val ageMs = cachedSeries?.let {
            System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
        if (!app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                cachedSeries != null, ageMs,
                app.lumeplayer.data.PageCacheLogic.VOLATILE_FRESH_MS,
                forced = reload > 0)) {
            // 缓存还新鲜：直接用，不发请求
            if (selectedSeasonId == null) {
                val eps = episodes.orEmpty()
                val cont = SeriesLogic.pickContinueEpisode(eps)
                selectedSeasonId = cont?.seasonId
                    ?: seasons?.firstOrNull { (it.indexNumber ?: 0) > 0 }?.id
                    ?: seasons?.firstOrNull()?.id
            }
            return@LaunchedEffect
        }
        error = null
        runCatching {
            // 季与集并行拉，不再串行等
            val epsDeferred = async {
                runCatching { api.episodes(series.id) } }
            val seasDeferred = async {
                runCatching { api.seasons(series.id) }
                    .getOrDefault(emptyList()) }
            val eps = epsDeferred.await().getOrThrow()
            val seas = seasDeferred.await()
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
            app.lumeplayer.data.PageCacheStore.put(
                seriesCacheKey, (seasons ?: emptyList()) to eps,
                System.currentTimeMillis())
        }.onFailure {
            // 有缓存先显示时刷新失败不清屏
            if (cachedSeries == null) error = friendlyError(it)
        }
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
        eps == null || seas == null -> LoadingBox(SkeletonKind.Detail)
        else -> {
            val continueEp = SeriesLogic.pickContinueEpisode(eps)
            // 顶部播放/从头/投屏都对应用户选中的集
            val topEp = SeriesLogic.pickTopEpisode(
                eps, selectedPlayEpisodeId)
            // 预取顶部播放集的播放协商，点播放直接命中
            LaunchedEffect(topEp?.id) {
                topEp?.let {
                    api.prefetchPlayback(it.id,
                        it.mediaSources.firstOrNull()?.id)
                }
            }
            val seasonEpisodes = eps.filter {
                it.seasonId == selectedSeasonId ||
                    (it.seasonId == null && "s${it.parentIndexNumber}" == selectedSeasonId)
            }
            // A6：自动定位集（继续观看/下一未看）在当前季的下标与范围
            val targetIndex = EpisodeJumpLogic
                .targetIndexInSeason(seasonEpisodes, continueEp)
            val ranges = EpisodeJumpLogic.ranges(seasonEpisodes)
            val safeRangeIndex = selectedRangeIndex
                .coerceIn(0, (ranges.size - 1).coerceAtLeast(0))

            // 跳到本季某集：列表滚动到该集并高亮；focus=true 时 TV
            // 焦点也落到该集行（确认键直接播放，与点集一致）。
            fun jumpToIndex(index: Int, focus: Boolean) {
                val ep = seasonEpisodes.getOrNull(index) ?: return
                highlightedEpisodeId = ep.id
                selectedPlayEpisodeId = ep.id
                selectedRangeIndex = EpisodeJumpLogic
                    .rangeIndexFor(index, seasonEpisodes.size)
                seriesScope.launch {
                    episodeListState.scrollToItem(index)
                    if (focus) {
                        delay(80)
                        runCatching {
                            episodeFocusRequesters[ep.id]?.requestFocus() }
                    }
                }
            }
            // 跳到任意集（可跨季）：先切季，待新季列表就绪后由
            // pendingJump 效应滚动/落焦点。
            fun jumpToEpisode(ep: MediaItem, focus: Boolean) {
                highlightedEpisodeId = ep.id
                selectedPlayEpisodeId = ep.id
                val epSeasonId = ep.seasonId
                    ?: "s${ep.parentIndexNumber}"
                if (epSeasonId != selectedSeasonId &&
                    seas.any { it.id == epSeasonId }) {
                    selectedSeasonId = epSeasonId
                }
                pendingJump = ep.id to focus
            }
            LaunchedEffect(pendingJump, selectedSeasonId) {
                val (epId, focus) = pendingJump ?: return@LaunchedEffect
                val index = seasonEpisodes.indexOfFirst { it.id == epId }
                if (index >= 0) {
                    selectedRangeIndex = EpisodeJumpLogic
                        .rangeIndexFor(index, seasonEpisodes.size)
                    episodeListState.scrollToItem(index)
                    if (focus) {
                        delay(80)
                        runCatching {
                            episodeFocusRequesters[epId]?.requestFocus() }
                    }
                    pendingJump = null
                }
            }
            // 进详情自动定位：选集列表内部滚动到继续观看/下一未看集，
            // 页面顶部与播放按钮初始焦点保持不变（不抢焦点）；用户
            // 下移到选集区时该集已在可见位置并高亮。
            LaunchedEffect(series.id, selectedSeasonId, continueEp?.id) {
                if (locatedForSeriesId != series.id && targetIndex >= 0) {
                    locatedForSeriesId = series.id
                    highlightedEpisodeId = continueEp?.id
                    selectedRangeIndex = EpisodeJumpLogic
                        .rangeIndexFor(targetIndex, seasonEpisodes.size)
                    episodeListState.scrollToItem(targetIndex)
                }
            }
            // 数字键直达：停顿约 0.9 秒后按输入集号跳集（本季内）
            LaunchedEffect(digitBuffer) {
                if (digitBuffer.isEmpty()) return@LaunchedEffect
                delay(900)
                val number = digitBuffer.toIntOrNull()
                digitBuffer = ""
                if (number != null) {
                    val index = EpisodeJumpLogic
                        .indexForEpisodeNumber(seasonEpisodes, number)
                    if (index >= 0) jumpToIndex(index, focus = isTv)
                }
            }
            val ambience = rememberAmbienceColor(
                api.imageUrl(seriesState, "Backdrop", 320))
            Column(Modifier.fillMaxSize().ambienceBackground(ambience)
                // A6 遥控跳集：数字键输入集号直达；频道±/翻页键
                // 一次跳一个范围（20 集）。只在详情页生效，不拦截
                // 方向/确认键，长按菜单与直接播放不受影响。
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) {
                        false
                    } else {
                        val digit = when (event.key) {
                            Key.Zero, Key.NumPad0 -> 0
                            Key.One, Key.NumPad1 -> 1
                            Key.Two, Key.NumPad2 -> 2
                            Key.Three, Key.NumPad3 -> 3
                            Key.Four, Key.NumPad4 -> 4
                            Key.Five, Key.NumPad5 -> 5
                            Key.Six, Key.NumPad6 -> 6
                            Key.Seven, Key.NumPad7 -> 7
                            Key.Eight, Key.NumPad8 -> 8
                            Key.Nine, Key.NumPad9 -> 9
                            else -> null
                        }
                        when {
                            digit != null -> {
                                if (digitBuffer.length < 4) {
                                    digitBuffer += digit.toString()
                                }
                                true
                            }
                            event.key == Key.ChannelDown ||
                                event.key == Key.PageDown ||
                                event.key == Key.MediaNext -> {
                                val base = seasonEpisodes.indexOfFirst {
                                    it.id == focusedEpisodeId }
                                    .takeIf { it >= 0 }
                                    ?: episodeListState
                                        .firstVisibleItemIndex
                                val index = EpisodeJumpLogic.pageJumpIndex(
                                    base, seasonEpisodes.size, forward = true)
                                if (index >= 0) jumpToIndex(index, focus = true)
                                true
                            }
                            event.key == Key.ChannelUp ||
                                event.key == Key.PageUp ||
                                event.key == Key.MediaPrevious -> {
                                val base = seasonEpisodes.indexOfFirst {
                                    it.id == focusedEpisodeId }
                                    .takeIf { it >= 0 }
                                    ?: episodeListState
                                        .firstVisibleItemIndex
                                val index = EpisodeJumpLogic.pageJumpIndex(
                                    base, seasonEpisodes.size, forward = false)
                                if (index >= 0) jumpToIndex(index, focus = true)
                                true
                            }
                            else -> false
                        }
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalGlassBottomInset.current)) {
                Box(Modifier.fillMaxWidth()
                        .then(if (isTv) Modifier.height(300.dp)
                            else Modifier.aspectRatio(16f / 9f))
                    .background(Surface2)) {
                    api.imageUrl(seriesState, "Backdrop", if (isTv) 1280 else 960)?.let {
                        SafeAsyncImage(it, seriesState.name, Modifier.matchParentSize(),
                            blurHash = seriesState.backdropBlurHash,
                            placeholderSeed = seriesState.id)
                    }
                    TextButton(onClick = onBack, modifier = Modifier.tvFocusHighlight().padding(8.dp)) {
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
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(meta, color = TextDim, fontSize = 14.sp)
                    }
                    GenreChips(seriesState.genres) {
                        onGenre(it, seriesState.serverKey) }
                    if (topEp != null) {
                        Spacer(Modifier.height(18.dp))
                        // 顶部集有进度时双入口：继续观看 + 从头播放该集
                        val playFocus = remember { FocusRequester() }
                        LaunchedEffect(isTv) {
                            if (isTv) {
                                delay(80)
                                runCatching { playFocus.requestFocus() }
                            }
                        }
                        // 继续观看独占一行：集名+时间不再被从头播放
                        // 按钮挤压换行；从头播放移入下方图标行。
                        Button(onClick = { playEpisode(topEp, cast = false) },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                                .focusRequester(playFocus)
                                .tvFocusHighlight()) {
                            val label = episodeLabel(topEp)
                            Text(
                                if (DetailLogic.hasResume(topEp))
                                    "▶ 继续观看 $label ${Ticks.formatDuration(topEp.playbackPositionTicks)}"
                                else "▶ 播放 $label",
                                fontSize = 16.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    DetailToggleRow(api, seriesState,
                        onItemChanged = { seriesState = it },
                        // 整剧标已看/取消后重拉集列表，集的已看标记同步刷新
                        onPlayedChanged = { reload++ }) {
                        if (topEp != null &&
                            DetailLogic.hasResume(topEp)) {
                            DetailIconButton(Icons.Filled.Replay, "从头播放",
                                selected = false) {
                                playEpisode(
                                    DetailLogic.restartItem(topEp),
                                    cast = false)
                            }
                        }
                        if (topEp != null) {
                            DetailIconButton(Icons.Filled.Cast, "投屏",
                                selected = false) {
                                playEpisode(topEp, cast = true)
                            }
                        }
                        DetailIconButton(Icons.Filled.Share, "海报长图",
                            selected = false) {
                            seriesScope.launch {
                                val file = generatePosterLongImage(
                                    seriesContext, api, seriesState)
                                val uri = file?.let {
                                    saveImageToAlbum(seriesContext, it, it.name)
                                }
                                if (uri != null) {
                                    shareImage(seriesContext, uri,
                                        seriesState.displayTitle)
                                }
                            }
                        }
                    }
                    seriesState.overview?.let {
                        Spacer(Modifier.height(18.dp))
                        ExpandableOverview(it)
                    }
                    PeopleRow(api, seriesState.people, isTv, onPerson)
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("选集", color = TextMain,
                            fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        if (continueEp != null) {
                            Spacer(Modifier.width(12.dp))
                            // 一键回到继续观看/下一集（跨季也行）：
                            // 手机点按滚动定位，TV 确认后焦点落该集
                            Chip("⌖ ${EpisodeJumpLogic.targetBadge(continueEp)} " +
                                episodeLabel(continueEp).substringBefore(" "),
                                selected = false) {
                                // 全看完回第一集时文案是「从头看」，
                                // 点击直接从头播放（此前只定位到已在
                                // 眼前的第一集，像点不动，wei 真机反馈）；
                                // 继续观看/下一集仍是定位到该集
                                if (continueEp.played) {
                                    playEpisode(
                                        DetailLogic.restartItem(continueEp),
                                        cast = false)
                                } else {
                                    jumpToEpisode(continueEp, focus = isTv)
                                }
                            }
                        }
                        if (digitBuffer.isNotEmpty()) {
                            Spacer(Modifier.width(12.dp))
                            Text("跳到第 $digitBuffer 集…", color = Accent,
                                fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(seas) { season ->
                            Chip(season.name.ifBlank { "第 ${season.indexNumber ?: ""} 季" },
                                season.id == selectedSeasonId) {
                                if (season.id != selectedSeasonId) {
                                    episodeSelecting = false
                                    selectedEpisodeIds = emptySet()
                                    episodeAnchorId = null
                                    selectedSeasonId = season.id
                                    selectedRangeIndex = 0
                                    highlightedEpisodeId = null
                                    // 切季后顶部播放对应本季第一集，
                                    // 之后选哪集顶部就跟哪集
                                    selectedPlayEpisodeId = eps.firstOrNull {
                                        it.seasonId == season.id ||
                                            (it.seasonId == null &&
                                                "s${it.parentIndexNumber}" ==
                                                season.id)
                                    }?.id
                                    // 切季后列表回到季首（定位集在本季
                                    // 时由「定位」按钮/自动定位再跳）
                                    seriesScope.launch {
                                        episodeListState.scrollToItem(0) }
                                }
                            }
                        }
                    }
                    // 整季/多集下载（wei 要求）：已下载跳过不重复，
                    // 顺序下载，进度在本行与下载页都可见
                    if (seasonEpisodes.isNotEmpty()) {
                        val seasonContext =
                            androidx.compose.ui.platform.LocalContext.current
                        fun batchDownload(targets: List<MediaItem>,
                                          label: String) {
                            DownloadManager.init(seasonContext)
                            val result = DownloadManager.enqueueMany(api,
                                targets.map {
                                    it to it.mediaSources.firstOrNull() })
                            downloadHint = buildString {
                                append("$label：排队 ${result.queued} 集")
                                if (result.skippedDone > 0)
                                    append("，已下载跳过 ${result.skippedDone} 集")
                                if (result.skippedActive > 0)
                                    append("，进行中跳过 ${result.skippedActive} 集")
                                append("。进度见「更多 → 下载」")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement =
                                Arrangement.spacedBy(10.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(8.dp)) {
                            Chip("⬇ 下载整季", selected = false) {
                                confirmSeasonDownload = true
                            }
                            val unwatched = seasonEpisodes.filter {
                                !it.played }
                            if (unwatched.isNotEmpty() &&
                                unwatched.size < seasonEpisodes.size) {
                                Chip("⬇ 下载未看 ${unwatched.size} 集",
                                    selected = false) {
                                    batchDownload(unwatched, "未看集下载")
                                }
                            }
                            Chip(if (episodeSelecting) "退出多选"
                                else "☑ 多选下载",
                                selected = episodeSelecting) {
                                episodeSelecting = !episodeSelecting
                                if (!episodeSelecting) {
                                    selectedEpisodeIds = emptySet()
                                    episodeAnchorId = null
                                }
                            }
                        }
                        if (episodeSelecting) {
                            Spacer(Modifier.height(8.dp))
                            Text("已选 ${selectedEpisodeIds.size} 集 · " +
                                "点集勾选，长按集「选到此处」连选一段",
                                color = Accent, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement =
                                    Arrangement.spacedBy(10.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(8.dp)) {
                                Chip("全选", selected =
                                    selectedEpisodeIds.size ==
                                        seasonEpisodes.size &&
                                        seasonEpisodes.isNotEmpty()) {
                                    selectedEpisodeIds =
                                        SelectionLogic.toggleAll(
                                            selectedEpisodeIds,
                                            seasonEpisodes.map { it.id })
                                }
                                Chip("⬇ 下载所选 " +
                                    "${selectedEpisodeIds.size} 集",
                                    selected = false) {
                                    val targets = seasonEpisodes.filter {
                                        it.id in selectedEpisodeIds }
                                    if (targets.isNotEmpty()) {
                                        batchDownload(targets, "多选下载")
                                        episodeSelecting = false
                                        selectedEpisodeIds = emptySet()
                                        episodeAnchorId = null
                                    }
                                }
                                Chip("取消", selected = false) {
                                    episodeSelecting = false
                                    selectedEpisodeIds = emptySet()
                                    episodeAnchorId = null
                                }
                            }
                        }
                        val seasonKeys = seasonEpisodes.map {
                            DownloadLogic.keyFor(it.serverKey, it.id,
                                it.mediaSources.firstOrNull()?.id)
                        }.toSet()
                        val seasonDownloads = DownloadManager.entries
                            .filter { it.key in seasonKeys }
                        if (seasonDownloads.isNotEmpty()) {
                            val doneCount = seasonDownloads.count {
                                it.status == DownloadStatus.Done }
                            val activeCount = seasonDownloads.count {
                                it.status == DownloadStatus.Downloading ||
                                    it.status == DownloadStatus.Queued }
                            Spacer(Modifier.height(6.dp))
                            Text("本季已下载 $doneCount/${seasonEpisodes.size} 集" +
                                if (activeCount > 0)
                                    " · 下载/排队中 $activeCount 集" else "",
                                color = TextDim, fontSize = 13.sp)
                        }
                        downloadHint?.let { hint ->
                            Spacer(Modifier.height(6.dp))
                            Text(hint, color = Accent, fontSize = 13.sp)
                        }
                        if (confirmSeasonDownload) {
                            GlassAlertDialog(
                                onDismissRequest = {
                                    confirmSeasonDownload = false },
                                title = { Text("下载整季？") },
                                text = {
                                    Text("将下载本季共 " +
                                        "${seasonEpisodes.size} 集，" +
                                        "已下载的自动跳过不重复，" +
                                        "顺序下载，进度见「更多 → 下载」。")
                                },
                                confirmButton = {
                                    TextButton(
                                        modifier = Modifier
                                            .tvFocusHighlight(),
                                        onClick = {
                                            confirmSeasonDownload = false
                                            batchDownload(
                                                seasonEpisodes,
                                                "整季下载")
                                        }) { Text("开始下载") }
                                },
                                dismissButton = {
                                    TextButton(
                                        modifier = Modifier
                                            .tvFocusHighlight(),
                                        onClick = {
                                            confirmSeasonDownload = false
                                        }) { Text("取消") }
                                },
                            )
                        }
                    }
                    // A6 长季快速跳集：范围行（1-20/21-40…）选范围，
                    // 集数网格点集号直达该集行。100 集时范围行最多
                    // 右移 4 次选到任意范围，网格确认即落到具体集；
                    // 手机点按同样滚动定位。短季不显示，避免占版面。
                    if (EpisodeJumpLogic.showJumpUi(seasonEpisodes.size)) {
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement =
                            Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(ranges) { rangeIndex, range ->
                                Chip(range.label,
                                    rangeIndex == safeRangeIndex) {
                                    selectedRangeIndex = rangeIndex
                                    jumpToIndex(range.startIndex,
                                        focus = false)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        val range = ranges.getOrNull(safeRangeIndex)
                        if (range != null) {
                            val columns = EpisodeJumpLogic.gridColumns(isTv)
                            val rangeIndices = (range.startIndex..range.endIndex)
                                .toList()
                            rangeIndices.chunked(columns).forEach { rowIndices ->
                                Row(horizontalArrangement =
                                    Arrangement.spacedBy(8.dp)) {
                                    rowIndices.forEach { index ->
                                        val ep = seasonEpisodes[index]
                                        val isTarget = ep.id == continueEp?.id
                                        val isHighlighted =
                                            ep.id == highlightedEpisodeId
                                        Box(Modifier.weight(1f)
                                            .height(if (isTv) 44.dp else 40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(when {
                                                isTarget -> Accent
                                                isHighlighted ->
                                                    Accent.copy(alpha = 0.35f)
                                                else -> Surface2
                                            })
                                            .then(if (isHighlighted && !isTarget)
                                                Modifier.border(2.dp, Accent,
                                                    RoundedCornerShape(10.dp))
                                                else Modifier)
                                            .focusableClickable {
                                                jumpToIndex(index,
                                                    focus = isTv)
                                            },
                                            contentAlignment = Alignment.Center) {
                                            Text(
                                                EpisodeJumpLogic
                                                    .episodeNumber(ep, index)
                                                    .toString() +
                                                    if (ep.played) " ✓" else "",
                                                color = when {
                                                    isTarget -> Color.White
                                                    ep.played -> TextDim
                                                    else -> TextMain
                                                },
                                                fontSize = 14.sp,
                                                fontWeight = if (isTarget ||
                                                    isHighlighted)
                                                    FontWeight.Bold
                                                    else FontWeight.Normal)
                                        }
                                    }
                                    // 末行补齐空格，保证格子等宽
                                    repeat(columns - rowIndices.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (seasonEpisodes.isEmpty()) {
                        Text("这一季还没有集", color = TextDim, fontSize = 14.sp)
                    } else {
                        // 集列表独立滚动区：进详情已自动滚到定位集，
                        // 范围/网格/数字键跳集都只滚这里，页面顶部
                        // 与播放按钮焦点不受影响。高度按可见约 4 集，
                        // 短季按实际集数收紧不留大片空白。
                        val visibleRows = minOf(seasonEpisodes.size, 4)
                        val rowHeight = if (isTv) 142 else 128
                        LazyColumn(state = episodeListState,
                            modifier = Modifier.fillMaxWidth()
                                .height((visibleRows * rowHeight).dp),
                            verticalArrangement =
                                Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(seasonEpisodes,
                                key = { _, ep -> ep.id }) { _, ep ->
                                EpisodeRow(api, ep, isTv,
                                    requester = episodeFocusRequesters
                                        .getOrPut(ep.id) { FocusRequester() },
                                    highlighted = ep.id == continueEp?.id ||
                                        ep.id == highlightedEpisodeId ||
                                        ep.id == selectedPlayEpisodeId,
                                    badge = if (ep.id == continueEp?.id)
                                        EpisodeJumpLogic.targetBadge(ep)
                                        else null,
                                    onFocused = {
                                        focusedEpisodeId = ep.id
                                        if (!episodeSelecting) {
                                            selectedPlayEpisodeId = ep.id
                                        }
                                    },
                                    selecting = episodeSelecting,
                                    checked = ep.id in selectedEpisodeIds,
                                    onToggleSelect = {
                                        selectedEpisodeIds =
                                            SelectionLogic.toggle(
                                                selectedEpisodeIds, ep.id)
                                        episodeAnchorId = ep.id
                                    },
                                    onSelectToHere = {
                                        selectedEpisodeIds =
                                            SelectionLogic.selectToHere(
                                                selectedEpisodeIds,
                                                seasonEpisodes.map { it.id },
                                                episodeAnchorId, ep.id)
                                        episodeAnchorId = ep.id
                                    },
                                    onEnterSelection = {
                                        episodeSelecting = true
                                        selectedEpisodeIds = setOf(ep.id)
                                        episodeAnchorId = ep.id
                                    },
                                    onClick = {
                                        selectedPlayEpisodeId = ep.id
                                        playEpisode(ep, cast = false)
                                    },
                                    onRestart = {
                                        playEpisode(
                                            DetailLogic.restartItem(ep),
                                            cast = false)
                                    })
                            }
                        }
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
        GlassAlertDialog(
            onDismissRequest = { closeVersionDialog(ep) },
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
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { closeVersionDialog(ep) }) { Text("取消") }
            },
        )
    }
}

private fun episodeLabel(ep: MediaItem): String {
    val s = ep.parentIndexNumber?.let { "S$it" } ?: ""
    val e = ep.indexNumber?.let { "E$it" } ?: ""
    return listOf(s + e, ep.name).filter { it.isNotBlank() }.joinToString(" ")
}

/**
 * 单集行：剧照 + 集名/时长/进度 + 简介（两行）。
 * 下载不再常驻右侧挤压简介（真机反馈），改长按本行弹快捷菜单
 * （下载/标已看/从头播放；手机长按，TV 菜单键或长按确认键）。
 * TV 确认键短按直接播放、不弹菜单，长按判定靠按键重复事件，
 * 不拦截短按、不挡直接播放。
 * 下载中/已下载状态以剧照角标显示，不占文字宽度。
 */
@Composable
private fun EpisodeRow(api: EmbyApi, ep: MediaItem, isTv: Boolean,
                       requester: FocusRequester? = null,
                       highlighted: Boolean = false,
                       badge: String? = null,
                       onFocused: (() -> Unit)? = null,
                       selecting: Boolean = false,
                       checked: Boolean = false,
                       onToggleSelect: () -> Unit = {},
                       onSelectToHere: () -> Unit = {},
                       onEnterSelection: () -> Unit = {},
                       onClick: () -> Unit, onRestart: () -> Unit) {
    val epContext = androidx.compose.ui.platform.LocalContext.current
    val hideSpoiler = remember(ep.id) {
        PlayerSettings(epContext).hideSpoilers &&
            !ep.played && ep.progressFraction <= 0f
    }
    var showMenu by remember(ep.id) { mutableStateOf(false) }
    var menuHint by remember(ep.id) { mutableStateOf<String?>(null) }
    // 本行状态副本：长按菜单标已看/取消后即时刷新本行，不重拉整季
    var epState by remember(ep.id) { mutableStateOf(ep) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    // 长按菜单关闭后焦点回本集行（A1）；外部 requester 供版本弹窗回位
    val ownFocus = remember(ep.id) { FocusRequester() }
    val cardFocus = requester ?: ownFocus
    fun closeMenu() {
        showMenu = false
        scope.launch {
            delay(60)
            runCatching { cardFocus.requestFocus() }
        }
    }
    val epSource = ep.mediaSources.firstOrNull()
    val epDownload = DownloadManager.entryFor(ep.serverKey, ep.id, epSource?.id)
    Column {
        // A6 定位集/跳集目标集：强调色描边高亮（与 TV 焦点描边
        // 叠加时焦点放大+阴影仍可分辨）；防剧透/长按菜单不变。
        FocusableCard(modifier = Modifier.focusRequester(cardFocus)
            .then(if (highlighted || (selecting && checked))
                Modifier.border(2.dp, Accent,
                RoundedCornerShape(16.dp)) else Modifier),
            // 多选模式：点按勾选、长按「选到此处」连选；
            // 非多选：点按播放（TV 确认直达）、长按快捷菜单
            onClick = if (selecting) onToggleSelect else onClick,
            onLongClick = if (selecting) onSelectToHere
                else ({ showMenu = true }),
            onFocused = onFocused) {
            Row(Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    Text(if (checked) "☑" else "☐",
                        color = if (checked) Accent else TextDim,
                        fontSize = 22.sp)
                    Spacer(Modifier.width(10.dp))
                }
                Box(Modifier.width(if (isTv) 190.dp else 140.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)).background(Surface2)) {
                    api.imageUrl(ep, "Primary", 360)?.let {
                        SafeAsyncImage(it, epState.name,
                            Modifier.matchParentSize()
                                .then(if (hideSpoiler) Modifier.blur(18.dp)
                                      else Modifier),
                            blurHash = epState.primaryBlurHash,
                            placeholderSeed = epState.id)
                    }
                    if (epState.progressFraction > 0f && !epState.played) {
                        LinearProgressIndicator(
                            progress = { epState.progressFraction },
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            color = Accent,
                            trackColor = Color.Black.copy(alpha = 0.5f),
                        )
                    }
                    // 下载状态角标：只在下载中/已下载时出现
                    when (epDownload?.status) {
                        DownloadStatus.Downloading -> PosterBadge(
                            "⬇ ${(epDownload.progress * 100).toInt()}%",
                            Modifier.align(Alignment.TopEnd).padding(4.dp))
                        DownloadStatus.Done -> PosterBadge("⬇ 已下载",
                            Modifier.align(Alignment.TopEnd).padding(4.dp))
                        else -> Unit
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            listOfNotNull(
                                epState.indexNumber?.let { "第 $it 集" },
                                epState.name.ifBlank { null },
                            ).joinToString(" · "),
                            color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false))
                        if (badge != null) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.clip(RoundedCornerShape(8.dp))
                                .background(Accent)
                                .padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Text(badge, color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    val meta = listOfNotNull(
                        Ticks.formatDuration(epState.runTimeTicks).ifBlank { null },
                        if (epState.played) "✓ 已看" else null,
                        if (!epState.played && epState.progressFraction > 0f)
                            "看到 ${(epState.progressFraction * 100).toInt()}%"
                            else null,
                        epState.communityRating?.let { "★ %.1f".format(it) },
                    ).joinToString("  ·  ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(meta, color = if (epState.played) Accent else TextDim,
                            fontSize = 13.sp)
                    }
                    if (hideSpoiler) {
                        Spacer(Modifier.height(6.dp))
                        Text("防剧透已开启，看完解锁简介", color = TextDim,
                            fontSize = 13.sp)
                    } else epState.overview?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = TextDim, fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        menuHint?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = Accent, fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp))
        }
    }
    if (showMenu) {
        val firstFocus = remember(ep.id) { FocusRequester() }
        GlassAlertDialog(
            onDismissRequest = { closeMenu() },
            title = { Text(episodeLabel(epState).ifBlank { epState.name }) },
            text = {
                LaunchedEffect(ep.id) {
                    runCatching { firstFocus.requestFocus() }
                }
                Column {
                    DialogChoiceRow(
                        if (DetailLogic.hasResume(epState)) "继续观看" else "播放",
                        selected = false, requester = firstFocus) {
                        showMenu = false; onClick()
                    }
                    if (DetailLogic.hasResume(epState)) {
                        DialogChoiceRow("从头播放", selected = false) {
                            showMenu = false; onRestart()
                        }
                    }
                    DialogChoiceRow(
                        (if (epState.played) "✓ " else "○ ") +
                            QuickMenuLogic.playedActionLabel(epState.played),
                        selected = epState.played) {
                        // 标已看/取消：乐观更新本行，失败回滚并提示；
                        // 菜单不关，用户能看到状态变化再关闭
                        val before = epState
                        val target = !epState.played
                        epState = DetailLogic.applyPlayed(epState, target)
                        menuHint = if (target) "已标记已看" else "已取消已看"
                        scope.launch {
                            runCatching { api.setPlayed(ep.id, target) }
                                .onSuccess { confirmed ->
                                    if (confirmed != target) {
                                        epState = DetailLogic
                                            .applyPlayed(before, confirmed)
                                    }
                                }
                                .onFailure {
                                    epState = before
                                    menuHint = "已看操作失败，请检查服务器连接后重试"
                                }
                        }
                    }
                    DialogChoiceRow("☑ 多选下载（勾选多集）",
                        selected = false) {
                        closeMenu()
                        onEnterSelection()
                    }
                    DialogChoiceRow(
                        when (epDownload?.status) {
                            DownloadStatus.Done -> "已下载（离线可看）"
                            DownloadStatus.Downloading ->
                                "下载中 ${(epDownload.progress * 100).toInt()}%"
                            DownloadStatus.Paused -> "继续下载"
                            DownloadStatus.Failed -> "重试下载"
                            else -> "下载本集"
                        },
                        selected = epDownload?.status == DownloadStatus.Done) {
                        closeMenu()
                        DownloadManager.init(epContext)
                        DownloadManager.enqueue(api, ep, epSource)
                        menuHint = "已加入下载，可在「下载」页查看进度"
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { closeMenu() }) { Text("取消") }
            },
        )
    }
}

/**
 * 搜索页：输入防抖即时搜（电影/电视剧/单集/视频 + 演职员并行请求，
 * 人物接口失败只少演职员组）、结果分组显示、输入联想 Chip、
 * 空输入时显示本地搜索历史（点选重搜、单条删除、清空）、
 * 条目分页「加载更多」、空结果明确提示。海报/人物卡/Chip 均可聚焦，
 * TV 遥控器可达。历史只在明确搜索时记录（点搜索/联想/历史/结果），
 * 防抖自动搜的中间词不记录。
 */
/** 搜索结果缓存快照（先显缓存后台刷新用）。 */
private data class SearchCacheSnapshot(
    val items: List<MediaItem>,
    val people: List<Person>,
    val pageStates: Map<String, Triple<Int, Int, Int>>,
    val localExtra: Int,
)

@Composable
fun SearchScreen(hub: ServerHub, isTv: Boolean,
                 onItem: (MediaItem) -> Unit, onPerson: (Person) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val historyStore = remember { SearchHistoryStore(context) }
    var history by remember { mutableStateOf(historyStore.load()) }
    var query by remember { mutableStateOf("") }
    var hints by remember { mutableStateOf<List<app.lumeplayer.data.SearchHint>>(emptyList()) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var people by remember { mutableStateOf<List<Person>>(emptyList()) }
    // 聚合搜索分页状态按服务器分别记（key=账号键，值=总数/下一页/上页条数）
    var pageStates by remember {
        mutableStateOf<Map<String, Triple<Int, Int, Int>>>(emptyMap())
    }
    var localExtra by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    var searchedTerm by remember { mutableStateOf("") }
    var menuItem by remember { mutableStateOf<MediaItem?>(null) }
    // 弹窗关闭焦点回原结果海报（A1）；结果刷新时原条目没了落第一条
    val restoreFocus = remember { FocusRequester() }
    var restoreId by remember { mutableStateOf<String?>(null) }
    var restoredFor by remember { mutableStateOf<String?>(null) }
    val searchListState = rememberSaveable(
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    var hasSearched by remember { mutableStateOf(false) }
    // 已发起搜索的词：防抖到期时与它相同就不再重复搜（点搜索/联想已搜过）
    var pendingTerm by remember { mutableStateOf<String?>(null) }
    // 查询代次：新搜索开始后，旧请求的结果直接丢弃，不串结果
    val generation = remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val results = SearchLogic.group(items, people)
    val hasMore = pageStates.values.any { (total, next, lastSize) ->
        LibraryPaging.hasMore(next, total, lastSize)
    }
    val displayTotal = pageStates.values.sumOf { it.first } + localExtra

    fun runSearch(termRaw: String, record: Boolean,
                  forced: Boolean = false) {
        val term = termRaw.trim()
        if (term.isBlank()) return
        if (record) history = historyStore.add(term)
        generation.value += 1
        val gen = generation.value
        pendingTerm = term
        // 同词缓存先瞬间显示，过期后台刷新；手动搜索强制重拉
        val searchCacheKey = "search|" +
            hub.visibleAccounts.map { it.key }.sorted()
                .joinToString(",") + "|" + term.lowercase()
        val cachedSearch = app.lumeplayer.data.PageCacheStore
            .get<SearchCacheSnapshot>(searchCacheKey)
        if (cachedSearch != null) {
            items = cachedSearch.first.items
            people = cachedSearch.first.people
            pageStates = cachedSearch.first.pageStates
            localExtra = cachedSearch.first.localExtra
            searchedTerm = term
            hasSearched = true
        }
        val ageMs = cachedSearch?.let {
            System.currentTimeMillis() - it.second } ?: Long.MAX_VALUE
        if (!app.lumeplayer.data.PageCacheLogic.shouldRefresh(
                cachedSearch != null, ageMs,
                app.lumeplayer.data.PageCacheLogic.SEARCH_FRESH_MS,
                forced = forced)) {
            loading = false
            return
        }
        loading = cachedSearch == null; loadingMore = false
        error = null; loadMoreError = null
        scope.launch {
            // 聚合：每个可见服务器并行搜条目+演职员，再交错合并；
            // 单台失败只少它那份，全部失败才报错
            val perServer = coroutineScope {
                hub.visibleAccounts.map { account ->
                    async {
                        val api = hub.apiFor(account.key)
                        val page = async {
                            runCatching { api.searchFirstPage(term) }
                        }
                        val persons = async {
                            runCatching { api.searchPeople(term) }
                        }
                        Triple(account, page.await(), persons.await())
                    }
                }.map { it.await() }
            }
            if (gen != generation.value) return@launch
            val successes = perServer.filter { it.second.isSuccess }
            if (successes.isEmpty()) {
                if (cachedSearch == null) {
                    error = friendlyError(
                        perServer.firstOrNull()?.second
                            ?.exceptionOrNull() ?: Exception())
                }
            } else {
                items = AggregateLogic.mergeItems(
                    successes.map { it.second.getOrThrow().items })
                people = AggregateLogic.mergePeople(
                    successes.map { it.third.getOrDefault(emptyList()) })
                pageStates = successes.associate { (account, pageResult, _) ->
                    val fetch = pageResult.getOrThrow()
                    account.key to Triple(fetch.serverTotal, fetch.nextStart,
                        fetch.lastPageSize)
                }
                localExtra = successes.sumOf {
                    it.second.getOrThrow().localExtraCount
                }
                error = null
                app.lumeplayer.data.PageCacheStore.put(searchCacheKey,
                    SearchCacheSnapshot(items, people, pageStates,
                        localExtra), System.currentTimeMillis())
            }
            searchedTerm = term
            hasSearched = true
            loading = false
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore || searchedTerm.isBlank()) return
        val gen = generation.value
        val term = searchedTerm
        val targets = pageStates.filter { (_, state) ->
            LibraryPaging.hasMore(state.second, state.first, state.third)
        }
        if (targets.isEmpty()) return
        loadingMore = true; loadMoreError = null
        scope.launch {
            val results = coroutineScope {
                targets.map { (key, state) ->
                    async {
                        key to runCatching {
                            hub.apiFor(key).searchPage(term, state.second)
                        }
                    }
                }.map { it.await() }
            }
            if (gen == generation.value) {
                var merged = items
                val newStates = pageStates.toMutableMap()
                var anySuccess = false
                for ((key, result) in results) {
                    result.onSuccess { page ->
                        anySuccess = true
                        merged = LibraryPaging.mergePage(merged, page.items)
                        newStates[key] = Triple(page.totalRecordCount,
                            page.startIndex + page.items.size,
                            page.items.size)
                    }
                }
                if (anySuccess) {
                    items = merged
                    pageStates = newStates
                } else {
                    loadMoreError = "加载更多失败，点此重试"
                }
                loadingMore = false
            }
        }
    }

    // 点联想词/历史词：记入历史、填入输入框并立即搜
    fun pickTerm(term: String) {
        history = historyStore.add(term)
        query = term
        runSearch(term, record = false)
    }

    // 点结果也算一次明确搜索，把当前词记入历史
    fun openItem(item: MediaItem) {
        if (searchedTerm.isNotBlank()) history = historyStore.add(searchedTerm)
        onItem(item)
    }
    fun openPerson(person: Person) {
        if (searchedTerm.isNotBlank()) history = historyStore.add(searchedTerm)
        onPerson(person)
    }

    // 防抖即时搜：停顿 450ms 后自动搜；清空输入回到历史页
    LaunchedEffect(query) {
        val term = query.trim()
        if (term.isBlank()) {
            generation.value += 1
            pendingTerm = null; searchedTerm = ""; hasSearched = false
            items = emptyList(); people = emptyList(); hints = emptyList()
            pageStates = emptyMap(); localExtra = 0
            loading = false; loadingMore = false
            error = null; loadMoreError = null
            return@LaunchedEffect
        }
        delay(SearchLogic.DEBOUNCE_MS)
        if (term != pendingTerm) runSearch(term, record = false)
    }

    // 输入联想：比正式搜索稍早出词，接口失败就不显示联想行
    LaunchedEffect(query) {
        val term = query.trim()
        if (term.isBlank()) {
            hints = emptyList()
            return@LaunchedEffect
        }
        delay(300)
        // 联想词聚合各服务器后去重（同词只留一个 Chip）
        val fetched = coroutineScope {
            hub.visibleAccounts.map { account ->
                async {
                    runCatching {
                        hub.apiFor(account.key).searchHints(term)
                    }.getOrDefault(emptyList())
                }
            }.map { it.await() }
        }.flatten().let { SearchLogic.dedupeHints(it, term) }
        if (query.trim() == term) hints = fetched
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text("搜索", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it },
                label = { Text("片名 / 剧名 / 演员名") },
                singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { runSearch(query, record = true, forced = true) }),
                modifier = Modifier.weight(1f))
            if (query.isNotBlank()) {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { query = "" }) {
                    Text("清除", color = TextDim, fontSize = 14.sp, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(modifier = Modifier.tvFocusHighlight(), onClick = { runSearch(query, record = true, forced = true) },
                enabled = query.isNotBlank() && !loading) { Text("搜索", maxLines = 1, softWrap = false) }
        }
        // 联想词行：点选按该词重搜并记入历史
        if (query.isNotBlank() && hints.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                item { Text("联想", color = TextDim, fontSize = 13.sp) }
                items(hints) { hint ->
                    val suffix = listOfNotNull(
                        SearchLogic.typeLabel(hint.type),
                        hint.productionYear?.toString(),
                    ).joinToString(" ")
                    Chip(
                        if (suffix.isBlank()) hint.name else "${hint.name} · $suffix",
                        selected = false,
                    ) { pickTerm(hint.name) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            query.isBlank() -> {
                if (history.isEmpty()) {
                    Text("输入片名、剧名或演员名，边输入边搜；搜过的词会记在这里。",
                        color = TextDim, fontSize = 14.sp)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索历史", color = TextMain, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                            historyStore.clear(); history = emptyList()
                        }) { Text("清空", color = TextDim, fontSize = 14.sp) }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history) { term ->
                            Row(
                                Modifier.clip(RoundedCornerShape(20.dp))
                                    .background(Surface2),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.focusableClickable { pickTerm(term) }
                                    .padding(start = 14.dp, end = 4.dp,
                                        top = 7.dp, bottom = 7.dp)) {
                                    Text(term, color = TextMain, fontSize = 13.sp)
                                }
                                Box(Modifier.focusableClickable {
                                        history = historyStore.remove(term)
                                    }
                                    .padding(start = 4.dp, end = 12.dp,
                                        top = 7.dp, bottom = 7.dp)) {
                                    Text("✕", color = TextDim, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            error != null -> Box(Modifier.weight(1f)) {
                ErrorBox(error!!) { runSearch(query, record = false, forced = true) }
            }
            loading && results.isEmpty -> Box(Modifier.weight(1f)) { LoadingBox(SkeletonKind.Search) }
            hasSearched && results.isEmpty && !loading -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(SearchLogic.emptyMessage(searchedTerm),
                    color = TextDim, fontSize = 15.sp)
            }
            else -> {
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Accent,
                            modifier = Modifier.width(16.dp).height(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("搜索中…", color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                val columns = if (isTv) 6 else 3
                val restoreTarget = if (restoredFor == restoreId) null
                    else FocusMemoryLogic.fallbackKey(restoreId,
                        items.map { it.serverKey + "|" + it.id })
                LaunchedEffect(items, restoreTarget) {
                    if (restoreTarget != null && restoreId != null) {
                        restoredFor = restoreId
                        delay(50)
                        if (runCatching {
                                restoreFocus.requestFocus() }.isSuccess) {
                            restoreId = null
                        }
                    }
                }
                LazyColumn(state = searchListState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = LocalGlassBottomInset.current),
                    modifier = Modifier.weight(1f)) {
                    results.groups.forEach { group ->
                        item(key = "header-${group.key}") {
                            Text("${group.title}（${group.items.size}）",
                                color = TextMain, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 10.dp))
                        }
                        val rows = group.items.chunked(columns)
                        items(rows.size, key = { "row-${group.key}-$it" }) { rowIndex ->
                            val row = rows[rowIndex]
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(bottom = 14.dp)) {
                                row.forEach { item ->
                                    Box(Modifier.weight(1f)) {
                                        PosterCard(item,
                                            hub.apiFor(item).imageUrl(item),
                                            isTv, fillWidth = true,
                                            requester = if (
                                                item.serverKey + "|" +
                                                    item.id == restoreTarget)
                                                restoreFocus else null,
                                            sourceLabel = hub.sourceLabel(item),
                                            onLongClick = { menuItem = item },
                                        ) { openItem(item) }
                                    }
                                }
                                repeat(columns - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    if (results.people.isNotEmpty()) {
                        item(key = "header-people") {
                            Text("演职员（${results.people.size}）",
                                color = TextMain, fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 10.dp, bottom = 10.dp))
                        }
                        val rows = results.people.chunked(columns)
                        items(rows.size, key = { "row-people-$it" }) { rowIndex ->
                            val row = rows[rowIndex]
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(bottom = 14.dp)) {
                                row.forEach { person ->
                                    Box(Modifier.weight(1f)) {
                                        PersonCard(hub.apiFor(person), person,
                                            hub.sourceLabel(person)) { openPerson(person) }
                                    }
                                }
                                repeat(columns - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    if (items.isNotEmpty()) {
                        item(key = "footer") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center) {
                                when {
                                    loadingMore -> Row(
                                        verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(color = Accent,
                                            modifier = Modifier.width(20.dp)
                                                .height(20.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Text("加载中…", color = TextDim, fontSize = 13.sp)
                                    }
                                    loadMoreError != null ->
                                        TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { loadMore() }) {
                                            Text(loadMoreError!!, color = Accent,
                                                fontSize = 14.sp)
                                        }
                                    hasMore -> TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { loadMore() }) {
                                        Text("加载更多（已加载 ${items.size} / " +
                                            "$displayTotal）",
                                            color = Accent, fontSize = 14.sp)
                                    }
                                    else -> Text("已显示全部 ${items.size} 条",
                                        color = TextDim, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    menuItem?.let { target ->
        ItemQuickMenu(hub.apiFor(target), target,
            onDismiss = {
                menuItem = null
                restoreId = target.serverKey + "|" + target.id
            },
            onOpenDetail = { menuItem = null; openItem(it) })
    }
}

/**
 * 人物作品页：头像/姓名/简介（简介拿不到只少这一段）+ 按 PersonIds
 * 过滤的作品网格，分页无限滚动与媒体库一致；点海报进详情。
 */
@Composable
fun PersonWorksScreen(api: EmbyApi, person: Person, isTv: Boolean,
                      onItem: (MediaItem) -> Unit, onBack: () -> Unit) {
    var items by remember(person.id) { mutableStateOf<List<MediaItem>>(emptyList()) }
    var total by remember(person.id) { mutableStateOf<Int?>(null) }
    var nextStart by remember(person.id) { mutableStateOf(0) }
    var lastPageSize by remember(person.id) { mutableStateOf(0) }
    var loadingFirst by remember(person.id) { mutableStateOf(true) }
    var loadingMore by remember(person.id) { mutableStateOf(false) }
    var error by remember(person.id) { mutableStateOf<String?>(null) }
    var loadMoreError by remember(person.id) { mutableStateOf<String?>(null) }
    var overview by remember(person.id) { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var menuItem by remember { mutableStateOf<MediaItem?>(null) }
    val generation = remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val gridState = rememberLazyGridState()
    val hasMore = total != null &&
        LibraryPaging.hasMore(nextStart, total!!, lastPageSize)

    LaunchedEffect(person.id, reload) {
        generation.value += 1
        val gen = generation.value
        loadingFirst = true; loadingMore = false
        error = null; loadMoreError = null
        items = emptyList(); total = null; nextStart = 0; lastPageSize = 0
        // 简介单独拉：失败只是不显示，不阻断作品列表
        launch {
            val detail = api.personDetail(person.id)
            if (gen == generation.value) overview = detail?.overview
        }
        runCatching { api.personItems(person.id, 0) }
            .onSuccess { page ->
                if (gen == generation.value) {
                    items = page.items
                    total = page.totalRecordCount
                    nextStart = page.startIndex + page.items.size
                    lastPageSize = page.items.size
                }
            }
            .onFailure {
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
            runCatching { api.personItems(person.id, start) }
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

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onBack) {
                Text("‹ 返回", color = Accent, fontSize = 16.sp)
            }
            Box(Modifier.width(52.dp).aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp)).background(Surface2),
                contentAlignment = Alignment.Center) {
                val url = api.personImageUrl(person)
                if (url != null) {
                    SafeAsyncImage(url, person.name, Modifier.matchParentSize())
                } else {
                    Text(person.name.take(1), color = TextDim, fontSize = 20.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(person.name, color = TextMain, fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    person.roleLabel,
                    total?.let { "共 $it 部作品" },
                ).joinToString("  ·  ")
                if (sub.isNotBlank()) Text(sub, color = TextDim, fontSize = 13.sp)
            }
        }
        overview?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = TextDim, fontSize = 14.sp, lineHeight = 20.sp,
                maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(14.dp))
        when {
            error != null -> Box(Modifier.weight(1f)) {
                ErrorBox(error!!) { reload++ }
            }
            loadingFirst -> Box(Modifier.weight(1f)) { LoadingBox() }
            items.isEmpty() -> Text("服务器里暂无收录这位演职员的作品",
                color = TextDim, fontSize = 14.sp)
            else -> LazyVerticalGrid(GridCells.Adaptive(posterCellDp(isTv)),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = LocalGlassBottomInset.current),
                modifier = Modifier.weight(1f)) {
                items(items, key = { it.id }) { item ->
                    PosterCard(item, api.imageUrl(item), isTv, fillWidth = true,
                        onLongClick = { menuItem = item }) {
                        onItem(item)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center) {
                        when {
                            loadingMore -> Row(
                                verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = Accent,
                                    modifier = Modifier.width(20.dp).height(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("加载中…", color = TextDim, fontSize = 13.sp)
                            }
                            loadMoreError != null ->
                                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { loadMore() }) {
                                    Text(loadMoreError!!, color = Accent,
                                        fontSize = 14.sp)
                                }
                            hasMore -> TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { loadMore() }) {
                                Text("加载更多（已加载 ${items.size} / " +
                                    "${total ?: items.size}）",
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
    menuItem?.let { target ->
        ItemQuickMenu(api, target, onDismiss = { menuItem = null },
            onOpenDetail = { onItem(it) })
    }
}

/**
 * 一条线路的代理设置卡：开关 + HTTP/SOCKS + 主机 + 端口，
 * 保存后立即生效（动态代理选择器）。TV 输入走按钮行弹窗，
 * 焦点经过不弹输入法。校验不过不保存并明示原因。
 */
@Composable
private fun ProxyLineCard(title: String, desc: String, isTv: Boolean,
                          initial: ProxyConfig,
                          onSave: (ProxyConfig) -> Unit) {
    var enabled by remember(initial) { mutableStateOf(initial.enabled) }
    var type by remember(initial) { mutableStateOf(initial.type) }
    var host by remember(initial) { mutableStateOf(initial.host) }
    var portText by remember(initial) {
        mutableStateOf(if (initial.port > 0) initial.port.toString()
            else "") }
    var hint by remember { mutableStateOf<String?>(null) }
    StaticCard {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text(desc, color = TextDim, fontSize = 13.sp)
                }
                LumeSwitch(checked = enabled,
                    onCheckedChange = { enabled = it })
            }
            if (enabled) {
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("HTTP 代理", selected = type == "HTTP") {
                        type = "HTTP" }
                    Chip("SOCKS 代理", selected = type == "SOCKS") {
                        type = "SOCKS" }
                }
                Spacer(Modifier.height(12.dp))
                SettingsEditField("代理主机（IP 或域名，如 127.0.0.1）",
                    host, isTv) { host = it }
                Spacer(Modifier.height(10.dp))
                SettingsEditField("代理端口（如 7890）",
                    portText, isTv) {
                    portText = it.filter { c -> c.isDigit() }.take(5) }
            }
            Spacer(Modifier.height(12.dp))
            Button(modifier = Modifier.tvFocusHighlight(),
                onClick = {
                    val config = ProxyLogic.normalize(ProxyConfig(
                        enabled = enabled, type = type, host = host,
                        port = portText.toIntOrNull() ?: 0))
                    val error = ProxyLogic.validate(config)
                    if (error != null) {
                        hint = error
                    } else {
                        onSave(config)
                        host = config.host
                        hint = "已保存并立即生效：${ProxyLogic.describe(config)}"
                    }
                }) { Text("保存并生效", maxLines = 1, softWrap = false) }
            hint?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun SettingsScreen(hub: ServerHub, isTv: Boolean,
                   onSwitchServer: (String) -> Unit,
                   onAddServer: () -> Unit,
                   onRemoveServer: (String) -> Unit,
                   onRenameServer: (String, String?) -> Unit,
                   onAggregateChange: (Boolean) -> Unit,
                   onToggleAggregateInclude: (String, Boolean) -> Unit,
                   onLogout: () -> Unit,
                   onAnimationChange: (Boolean) -> Unit = {},
                   onInterfaceStyleChange: (InterfaceStyle) -> Unit = {},
                   onScreensaverChange: () -> Unit = {},
                   onPreviewScreensaver: () -> Unit = {},
                   onDisplayChange: () -> Unit = {},
                   onThemeChange: () -> Unit = {},
                   onConfigSynced: () -> Unit = {},
                   onPairServerAdded: (ServerSession, String?) -> Unit =
                       { _, _ -> }) {
    val session = hub.current?.session
    val context = androidx.compose.ui.platform.LocalContext.current
    val playerSettings = remember { PlayerSettings(context) }
    var autoPlayNext by remember { mutableStateOf(playerSettings.autoPlayNext) }
    var animationEnhanced by remember {
        mutableStateOf(resolveAnimationEnhanced(context, playerSettings))
    }
    var gesturesEnabled by remember { mutableStateOf(playerSettings.gesturesEnabled) }
    var hideSpoilers by remember { mutableStateOf(playerSettings.hideSpoilers) }
    var posterCompact by remember { mutableStateOf(playerSettings.posterCompact) }
    var skipEnabled by remember { mutableStateOf(playerSettings.skipIntroOutro) }
    var manualIntroSec by remember { mutableStateOf(playerSettings.manualIntroSec) }
    var manualOutroSec by remember { mutableStateOf(playerSettings.manualOutroSec) }
    var subtitleStyle by remember { mutableStateOf(playerSettings.subtitleStyle) }
    var subtitleDelayMs by remember {
        mutableStateOf(playerSettings.subtitleDelayMs)
    }
    var longPressSpeed by remember {
        mutableStateOf(PlayerGestureLogic.normalizeLongPressSpeed(
            playerSettings.longPressSpeed))
    }
    // 设置分类入口（参考同类播放器设置思路）：先选分类再进子页，
    // 不再一长页滚动；返回恢复焦点到刚才的分类卡片
    var category by remember { mutableStateOf<String?>(null) }
    var pendingCategoryFocus by remember { mutableStateOf<String?>(null) }
    val categoryFocus = remember {
        List(6) { FocusRequester() }
    }
    androidx.activity.compose.BackHandler(enabled = category != null) {
        val backTo = category
        category = null
        // 焦点恢复在入口页组合后处理（见下方 LaunchedEffect）
        pendingCategoryFocus = backTo
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 20.dp,
            bottom = 20.dp + LocalGlassBottomInset.current)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (category != null) {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                    pendingCategoryFocus = category
                    category = null
                }) { Text("‹ 设置", color = Accent, fontSize = 16.sp) }
            }
            Text(category ?: "设置", color = TextMain, fontSize = 28.sp,
                fontWeight = FontWeight.Bold)
        }
        if (category == null) {
            Text("选择分类", color = TextDim, fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            // 分类行状态摘要：不进子页也能看到当前值
            val summarySettings = PlayerSettings(context)
            val interfaceLabel = InterfaceStyle.fromStorage(
                summarySettings.interfaceStyle).label
            val endBehaviorLabel = when (summarySettings.endBehavior) {
                "Direct" -> "直接连播"
                "Stop" -> "播完停止"
                else -> "倒计时连播"
            }
            val appVersion = remember {
                runCatching {
                    context.packageManager
                        .getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: ""
            }
            val categories = listOf(
                Triple(Icons.Filled.Storage, "服务器与账号",
                    "${hub.accounts.size} 台服务器 · " +
                        if (hub.aggregate) "聚合模式" else "单服务器模式"),
                Triple(Icons.Filled.Palette, "外观与动画",
                    "$interfaceLabel · " +
                        ThemeMode.fromStorage(summarySettings.themeMode).label +
                        if (summarySettings.highContrast) " · 高对比" else ""),
                Triple(Icons.Filled.PlayCircle, "播放",
                    "Wi-Fi ${QualityLogic.label(summarySettings.qualityWifiMbps)}" +
                        " · 移动 ${QualityLogic.label(summarySettings.qualityMobileMbps)}" +
                        " · $endBehaviorLabel"),
                Triple(Icons.Filled.Subtitles, "字幕",
                    "字号${SubtitleStyleLogic.sizeLabels[summarySettings.subtitleStyle.sizeIndex]}" +
                        " · 延迟${SubtitleStyleLogic.formatDelay(summarySettings.subtitleDelayMs)}" +
                        " · 自动对齐" +
                        if (summarySettings.subtitleAutoAlign) "开" else "关"),
                Triple(Icons.Filled.Language, "网络与代理",
                    "更新代理" +
                        (if (summarySettings.updateProxy.enabled) "开" else "关") +
                        " · 服务器代理" +
                        (if (summarySettings.serverProxy.enabled) "开" else "关")),
                Triple(Icons.Filled.Info, "关于与更新",
                    "当前版本 v$appVersion"),
            )
            LaunchedEffect(Unit) {
                if (isTv) {
                    delay(80)
                    val idx = categories.indexOfFirst {
                        it.second == pendingCategoryFocus }
                    runCatching {
                        categoryFocus[idx.coerceAtLeast(0)].requestFocus()
                    }
                    pendingCategoryFocus = null
                }
            }
            categories.forEachIndexed { index, (icon, title, desc) ->
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Surface1)
                        .focusRequester(categoryFocus[index])
                        .focusableClickable { category = title }
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.background(
                                Accent.copy(alpha = 0.15f),
                                RoundedCornerShape(12.dp)).padding(10.dp)) {
                            Icon(icon, title, tint = Accent,
                                modifier = Modifier.width(24.dp)
                                    .height(24.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = TextMain, fontSize = 17.sp,
                                fontWeight = FontWeight.Bold)
                            Text(desc, color = TextDim, fontSize = 13.sp)
                        }
                        Text("›", color = TextDim, fontSize = 22.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (category == "服务器与账号") {
        SettingsSection(Icons.Filled.Storage, "服务器与账号")
        // 多服务器管理：模式开关（聚合/单服务器）+ 账号列表切换/改名/删除/添加
        var renameTarget by remember { mutableStateOf<SavedServer?>(null) }
        var renameText by remember { mutableStateOf("") }
        var deleteTarget by remember { mutableStateOf<SavedServer?>(null) }
        // 改名/删除弹窗关闭后焦点回原按钮（A1）
        val serverButtonFocus = remember {
            mutableMapOf<String, FocusRequester>() }
        val settingsScope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
        fun returnServerFocus(key: String) {
            settingsScope.launch {
                delay(60)
                runCatching { serverButtonFocus[key]?.requestFocus() }
            }
        }
        StaticCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("服务器", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("聚合模式把勾选「参与聚合」的服务器（可只选其中两三个）的首页、" +
                    "媒体库和搜索汇总展示，条目带来源标识，未勾选的不出现；" +
                    "单服务器模式只看当前切换到的服务器。两种模式随时可换。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("聚合所选服务器", selected = hub.aggregate) {
                        onAggregateChange(true)
                    }
                    Chip("单服务器", selected = !hub.aggregate) {
                        onAggregateChange(false)
                    }
                }
                Spacer(Modifier.height(14.dp))
                hub.accounts.forEach { account ->
                    val isCurrent = account.key == hub.current?.key
                    Column(Modifier.fillMaxWidth()
                        .background(
                            if (isCurrent) Accent.copy(alpha = 0.12f)
                            else Surface2,
                            RoundedCornerShape(10.dp))
                        .padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    account.title +
                                        if (isCurrent) "（当前）" else "",
                                    color = if (isCurrent) Accent
                                        else TextMain,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold)
                                Text(account.subtitle, color = TextDim,
                                    fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // 参与聚合勾选：聚合模式只汇总勾选的；至少保留一个
                        val includedCount = hub.accounts
                            .count { it.includeInAggregate }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("参与聚合", color = TextMain,
                                    fontSize = 14.sp)
                                Text(
                                    if (account.includeInAggregate &&
                                        includedCount == 1)
                                        "至少保留一个参与聚合"
                                    else if (account.includeInAggregate)
                                        "聚合模式会汇总这台服务器"
                                    else "聚合模式不显示这台服务器",
                                    color = TextDim, fontSize = 12.sp)
                            }
                            LumeSwitch(
                                checked = account.includeInAggregate,
                                enabled = !(account.includeInAggregate &&
                                    includedCount == 1),
                                onCheckedChange = { include ->
                                    onToggleAggregateInclude(
                                        account.key, include)
                                })
                        }
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(4.dp)) {
                            if (!isCurrent) {
                                Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                                    onSwitchServer(account.key)
                                }) { Text("切换到此服务器", maxLines = 1, softWrap = false) }
                            }
                            TextButton(onClick = {
                                renameTarget = account
                                renameText = account.displayName ?: ""
                            }, modifier = Modifier.tvFocusHighlight().focusRequester(
                                serverButtonFocus.getOrPut(
                                    "rename-${account.key}") {
                                    FocusRequester() })) {
                                Text("改备注名", color = TextDim, maxLines = 1, softWrap = false) }
                            TextButton(onClick = {
                                deleteTarget = account
                            }, modifier = Modifier.tvFocusHighlight().focusRequester(
                                serverButtonFocus.getOrPut(
                                    "delete-${account.key}") {
                                    FocusRequester() })) {
                                Text("删除", color = Color(0xFFFF7A7A))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Button(onClick = onAddServer,
                    modifier = Modifier.tvFocusHighlight().fillMaxWidth().height(48.dp)) {
                    Text("＋ 添加服务器 / 账号", fontSize = 15.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("设备类型", color = TextDim, fontSize = 13.sp)
                Text(if (isTv) "Android TV" else "手机/平板",
                    color = TextMain, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        // TV 扫码配置：手机扫码填服务器/改设置，免遥控器打字；
        // 内容加密传输，电视上确认后才添加/应用
        StaticCard {
            var showPairing by remember { mutableStateOf(false) }
            var pairHint by remember { mutableStateOf<String?>(null) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("扫码配置", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("电视显示二维码和 6 位码，手机扫码填写服务器或" +
                    "修改设置。内容在手机上加密发送，服务器看不到" +
                    "密码；发送后还要在电视上确认一次。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { showPairing = true },
                    modifier = Modifier.tvFocusHighlight()
                        .fillMaxWidth().height(48.dp)) {
                    Text("📱 显示二维码（手机扫码配置）", fontSize = 15.sp)
                }
                pairHint?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Accent, fontSize = 14.sp)
                }
            }
            if (showPairing) {
                PairingDialog(
                    onDismiss = { showPairing = false },
                    onServerLoggedIn = { session, displayName ->
                        onPairServerAdded(session, displayName)
                        pairHint = "已添加服务器：${session.serverUrl}"
                    },
                    onSettingsApplied = {
                        pairHint = "扫码发来的设置已应用"
                        onConfigSynced()
                        onThemeChange()
                    },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        ConfigSyncCard(onSynced = onConfigSynced)
        renameTarget?.let { target ->
            GlassAlertDialog(
                onDismissRequest = {
                    renameTarget = null
                    returnServerFocus("rename-${target.key}")
                },
                title = { Text("服务器备注名") },
                text = {
                    OutlinedTextField(renameText, { renameText = it },
                        label = { Text("备注名（留空恢复服务器名）") },
                        singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                        modifier = Modifier.fillMaxWidth())
                },
                confirmButton = {
                    TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                        onRenameServer(target.key,
                            renameText.trim().ifBlank { null })
                        renameTarget = null
                        returnServerFocus("rename-${target.key}")
                    }) { Text("保存") }
                },
                dismissButton = {
                    TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                        renameTarget = null
                        returnServerFocus("rename-${target.key}")
                    }) {
                        Text("取消")
                    }
                },
            )
        }
        deleteTarget?.let { target ->
            GlassAlertDialog(
                onDismissRequest = {
                    deleteTarget = null
                    returnServerFocus("delete-${target.key}")
                },
                title = { Text("删除这个服务器账号？") },
                text = {
                    Text("「${target.title} · ${target.session.userName}」" +
                        "的登录态会被移除，其他服务器不受影响。" +
                        if (target.key == hub.current?.key &&
                            hub.accounts.size > 1)
                            "删的是当前服务器，会自动切到列表第一个。"
                        else "")
                },
                confirmButton = {
                    TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                        onRemoveServer(target.key)
                        deleteTarget = null
                        // 账号已删：焦点回添加服务器附近的改名位不存在，
                        // 交给系统默认落点，不强行请求已消失的按钮
                    }) { Text("删除", color = Color(0xFFFF7A7A)) }
                },
                dismissButton = {
                    TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                        deleteTarget = null
                        returnServerFocus("delete-${target.key}")
                    }) {
                        Text("取消")
                    }
                },
            )
        }
        }
        if (category == "网络与代理") {
        SettingsSection(Icons.Filled.Language, "网络与代理")
        Text("更新和服务器连接可以分开走代理：比如检查/下载更新走代理、" +
            "Emby 直连；也可以反过来。保存后立即生效，不用重启。" +
            "系统 VPN 是整机级的，App 内没法按线路分开，这里分开的是代理。" +
            "代理是本机网络设置，不随配置同步到别的设备。",
            color = TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        ProxyLineCard(
            title = "更新代理",
            desc = "检查/下载更新、配置同步、在线字幕走这条；关=直连",
            isTv = isTv,
            initial = playerSettings.updateProxy,
            onSave = { config ->
                playerSettings.updateProxy = config
                SharedHttp.refresh(context)
            })
        Spacer(Modifier.height(14.dp))
        ProxyLineCard(
            title = "服务器连接代理",
            desc = "Emby/Jellyfin 接口、播放、离线下载、海报走这条；" +
                "关=直连。mpv 内核只支持 HTTP 代理，选 SOCKS 时 " +
                "mpv 直连（DV/音乐/接口仍走 SOCKS）",
            isTv = isTv,
            initial = playerSettings.serverProxy,
            onSave = { config ->
                playerSettings.serverProxy = config
                SharedHttp.refresh(context)
            })
        Spacer(Modifier.height(14.dp))
        MoviePilotSettingsCard(isTv)
        Spacer(Modifier.height(14.dp))
        StaticCard {
            var cleartextWarning by remember {
                mutableStateOf(playerSettings.cleartextWarning) }
            var customUa by remember {
                mutableStateOf(playerSettings.customUserAgent) }
            var customDevice by remember {
                mutableStateOf(playerSettings.customDeviceName) }
            var identityHint by remember { mutableStateOf<String?>(null) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("连接与身份", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("明文连接警告", color = TextMain, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold)
                        Text("添加 http（未加密）服务器时提醒：局域网可用，" +
                            "公网建议用 https 或 VPN，避免账号密码被窃听。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = cleartextWarning,
                        onCheckedChange = {
                            cleartextWarning = it
                            playerSettings.cleartextWarning = it
                        })
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(customDevice, { customDevice = it },
                    label = { Text("自定义设备名（留空默认 Android）") },
                    placeholder = { Text("如 客厅电视") },
                    singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(customUa, { customUa = it },
                    label = { Text("自定义 User-Agent（留空默认）") },
                    placeholder = { Text("LumePlayer") },
                    singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text("设备名会显示在服务器的会话/设备列表里；" +
                    "User-Agent 随接口与播放请求发送。保存后立即生效。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    playerSettings.customDeviceName = customDevice
                    playerSettings.customUserAgent = customUa
                    customDevice = playerSettings.customDeviceName
                    customUa = playerSettings.customUserAgent
                    EmbyApi.customDeviceName = customDevice
                    EmbyApi.customUserAgent = customUa
                    identityHint = "已保存，立即生效"
                }, modifier = Modifier.tvFocusHighlight()
                    .fillMaxWidth().height(46.dp)) {
                    Text("保存设备名 / User-Agent")
                }
                identityHint?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Accent, fontSize = 14.sp)
                }
            }
        }
        }
        if (category == "外观与动画") {
        SettingsSection(Icons.Filled.Palette, "外观与动画")
        StaticCard {
            var highContrast by remember {
                mutableStateOf(playerSettings.highContrast) }
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("高对比模式", color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text("纯黑底、白字、黄强调色，焦点边框更醒目，" +
                        "远距离看电视或弱视时更清楚。开启后覆盖主题配色。",
                        color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                LumeSwitch(checked = highContrast, onCheckedChange = {
                    highContrast = it
                    playerSettings.highContrast = it
                    onThemeChange()
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        // 界面风格三档（最上方显眼入口）：原始/轻量玻璃/真玻璃
        StaticCard {
            var interfaceStyle by remember {
                mutableStateOf(InterfaceStyle.fromStorage(
                    playerSettings.interfaceStyle)) }
            val (styleRamMb, styleCores) = remember {
                deviceRamCores(context) }
            val blurEffective = GlassLogic.resolveBlurEnabled(
                interfaceStyle, animationEnhanced,
                android.os.Build.VERSION.SDK_INT, styleRamMb, styleCores)
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Accent.copy(alpha = 0.15f),
                            RoundedCornerShape(10.dp)).padding(7.dp)) {
                        Icon(Icons.Filled.BlurOn, "界面风格", tint = Accent,
                            modifier = Modifier.width(20.dp)
                                .height(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("界面风格", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("原始界面恢复纯色样子；轻量玻璃半透明质感；" +
                            "真玻璃实时模糊；液态玻璃实验折射。" +
                            "选择会记住并随配置同步。",
                            color = TextDim, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InterfaceStyle.entries.forEach { entry ->
                        Chip(entry.label,
                            selected = interfaceStyle == entry) {
                            interfaceStyle = entry
                            playerSettings.interfaceStyle = entry.name
                            onInterfaceStyleChange(entry)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(interfaceStyle.desc +
                    when {
                        interfaceStyle == InterfaceStyle.LiquidGlass &&
                            !GlassLogic.resolveLiquidEnabled(
                                interfaceStyle, animationEnhanced,
                                android.os.Build.VERSION.SDK_INT,
                                styleRamMb, styleCores) ->
                            if (blurEffective) {
                                "（当前设备已自动降级为真玻璃模糊）"
                            } else {
                                "（当前设备已自动降级为轻量玻璃）"
                            }
                        interfaceStyle == InterfaceStyle.TrueGlass &&
                            !blurEffective ->
                            "（当前设备已自动降级为轻量玻璃：低性能、" +
                                "Android 11 以下或动画增强关闭）"
                        else -> ""
                    },
                    color = TextDim, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            var themeMode by remember {
                mutableStateOf(ThemeMode.fromStorage(
                    playerSettings.themeMode))
            }
            var dynamicColor by remember {
                mutableStateOf(playerSettings.dynamicColor)
            }
            var seedColor by remember {
                mutableStateOf(playerSettings.seedColor)
            }
            var showCustomColor by remember { mutableStateOf(false) }
            val customColorFocus = remember { FocusRequester() }
            val appearanceScope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
            fun closeCustomColor() {
                showCustomColor = false
                appearanceScope.launch {
                    delay(60)
                    runCatching { customColorFocus.requestFocus() }
                }
            }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Accent.copy(alpha = 0.15f),
                            RoundedCornerShape(10.dp)).padding(7.dp)) {
                        Icon(Icons.Filled.Palette, "主题", tint = Accent,
                            modifier = Modifier.width(20.dp).height(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("主题", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("亮色/暗色/跟随系统；TV 盒子默认暗色。" +
                            "选择会随配置同步。",
                            color = TextDim, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { entry ->
                        Chip(entry.label, selected = themeMode == entry) {
                            themeMode = entry
                            playerSettings.themeMode = entry.name
                            onThemeChange()
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("动态取色", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("Material You 跟随系统壁纸色（Android 12+）；" +
                            "关则用品牌色或自选颜色。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = dynamicColor, onCheckedChange = {
                        dynamicColor = it
                        playerSettings.dynamicColor = it
                        onThemeChange()
                    })
                }
                Spacer(Modifier.height(14.dp))
                Text("自选颜色（种子色生成整套配色，亮/暗都适用）",
                    color = TextMain, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                // 9 个色点一行放不下窄屏，FlowRow 自动换行不溢出
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 跟随壁纸/品牌（清自选）
                    Box(Modifier.size(40.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Surface2)
                        .then(if (seedColor == 0)
                            Modifier.border(2.dp, Accent,
                                androidx.compose.foundation.shape.CircleShape)
                            else Modifier)
                        .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape) {
                            seedColor = 0
                            playerSettings.seedColor = 0
                            onThemeChange()
                        },
                        contentAlignment = Alignment.Center) {
                        Text("壁纸", color = TextMain, fontSize = 11.sp)
                    }
                    SeedColorLogic.PRESETS.forEach { (name, argb) ->
                        Box(Modifier.size(40.dp)
                            .clip(androidx.compose.foundation.shape
                                .CircleShape)
                            .background(Color(argb))
                            .then(if (seedColor == argb)
                                Modifier.border(3.dp, TextMain,
                                    androidx.compose.foundation.shape
                                        .CircleShape)
                                else Modifier)
                            .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape) {
                                seedColor = argb
                                playerSettings.seedColor = argb
                                onThemeChange()
                            },
                            contentAlignment = Alignment.Center) {
                            if (seedColor == argb) {
                                Text("✓", color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Chip("自定义选色…", selected = false,
                    requester = customColorFocus) {
                    showCustomColor = true
                }
                if (showCustomColor) {
                    var hue by remember {
                        mutableStateOf(
                            if (seedColor != 0)
                                SeedColorLogic.hueOf(seedColor) else 210f)
                    }
                    GlassAlertDialog(
                        onDismissRequest = { closeCustomColor() },
                        title = { Text("自定义种子色") },
                        text = {
                            Column(
                                horizontalAlignment =
                                    Alignment.CenterHorizontally) {
                                Box(Modifier.size(72.dp)
                                    .clip(androidx.compose.foundation.shape
                                        .CircleShape)
                                    .background(Color(
                                        SeedColorLogic.seedFromHue(hue))))
                                Spacer(Modifier.height(16.dp))
                                Text("色相 ${hue.toInt()}°",
                                    color = TextDim, fontSize = 13.sp)
                                androidx.compose.material3.Slider(
                                    value = hue,
                                    onValueChange = { hue = it },
                                    valueRange = 0f..360f,
                                    modifier = Modifier.tvFocusHighlight().fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                                seedColor =
                                    SeedColorLogic.seedFromHue(hue)
                                playerSettings.seedColor = seedColor
                                closeCustomColor()
                                onThemeChange()
                            }) { Text("使用这个颜色") }
                        },
                        dismissButton = {
                            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                                closeCustomColor()
                            }) { Text("取消") }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(Accent.copy(alpha = 0.15f),
                        RoundedCornerShape(10.dp)).padding(7.dp)) {
                    Icon(Icons.Filled.Animation, "动画增强", tint = Accent,
                        modifier = Modifier.width(20.dp).height(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("动画增强", color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text("页面过渡、海报淡入、骨架屏微光与焦点放大动画。" +
                        "低性能设备默认关闭保流畅，可手动开启。",
                        color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                LumeSwitch(checked = animationEnhanced, onCheckedChange = {
                    animationEnhanced = it
                    playerSettings.animationEnhancedChoice = it
                    onAnimationChange(it)
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            // 首页焦点背景（A4）：默认跟随动画增强，手动拨过以手动为准
            var backdropChoice by remember {
                mutableStateOf(playerSettings.homeFocusBackdropChoice) }
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("首页焦点背景（电视）", color = TextMain,
                        fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("电视首页焦点停留片刻后，全页背景淡入该片的" +
                        "背景图并显示标题简介，快速移动不频繁切换。" +
                        "默认跟随动画增强（低性能设备默认关），" +
                        "关闭动画增强时直接切换不淡入；手机不生效。",
                        color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                LumeSwitch(
                    checked = HomeBackdropLogic.resolveEnabled(
                        backdropChoice, animationEnhanced),
                    onCheckedChange = {
                        backdropChoice = it
                        playerSettings.homeFocusBackdropChoice = it
                    })
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            // 待机海报墙屏保（A11）：闲置档位，TV 默认 5 分钟开、
            // 手机默认关，选过以手动为准；播放中不触发，
            // 任意键/触摸退出回原界面
            var screensaverChoice by remember {
                mutableStateOf(playerSettings.screensaverMinutesChoice) }
            val screensaverMinutes = ScreensaverLogic.resolveMinutes(
                screensaverChoice, isTv)
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.background(Accent.copy(alpha = 0.15f),
                            RoundedCornerShape(10.dp)).padding(7.dp)) {
                        Icon(Icons.Filled.Wallpaper, "待机海报墙屏保",
                            tint = Accent,
                            modifier = Modifier.width(20.dp)
                                .height(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("待机海报墙屏保", color = TextMain,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("闲置一段时间后进入海报墙屏保：随机/" +
                            "收藏海报缓慢漂移轮播并显示时间，" +
                            "任意键或触摸退出回原界面；播放中不触发。" +
                            "电视默认 5 分钟、手机默认关闭，" +
                            "低性能设备自动静态轮播。选择随配置同步。",
                            color = TextDim, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScreensaverLogic.OPTIONS_MINUTES.forEach { option ->
                        Chip(ScreensaverLogic.label(option),
                            selected = screensaverMinutes == option) {
                            screensaverChoice = option
                            playerSettings.screensaverMinutesChoice = option
                            onScreensaverChange()
                        }
                    }
                    Chip("立即预览", selected = false) {
                        onPreviewScreensaver()
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("海报墙紧凑密度", color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text("媒体库与查看全部网格更密，一屏看更多海报；" +
                        "关闭为舒适大海报。", color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                LumeSwitch(checked = posterCompact, onCheckedChange = {
                    posterCompact = it
                    playerSettings.posterCompact = it
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            var detailAmbience by remember {
                mutableStateOf(playerSettings.detailAmbience)
            }
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("详情页取色氛围", color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text("详情页顶部渐变带上背景图的主色调；" +
                        "低性能设备可关。", color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                LumeSwitch(checked = detailAmbience, onCheckedChange = {
                    detailAmbience = it
                    playerSettings.detailAmbience = it
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            // TV 显示适配：overscan 画面边距 + 字号三档（A8）
            var overscan by remember {
                mutableStateOf(playerSettings.overscanPercent) }
            var fontTier by remember {
                mutableStateOf(playerSettings.tvFontTier) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("画面边距（电视）", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Text("老电视画面边缘被裁掉时调大；全页生效，重启保留。" +
                    "手机上设置会随配置同步到电视。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DisplayLogic.OVERSCAN_OPTIONS.forEach { option ->
                        Chip("$option%", selected = overscan == option) {
                            overscan = option
                            playerSettings.overscanPercent = option
                            onDisplayChange()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("电视字号", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Text("只放大文字，坐在沙发上看不清时调大。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DisplayLogic.FONT_TIER_LABELS.forEachIndexed {
                            index, label ->
                        Chip(label, selected = fontTier == index) {
                            fontTier = index
                            playerSettings.tvFontTier = index
                            onDisplayChange()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                var restoreLast by remember {
                    mutableStateOf(playerSettings.restoreLastPosition) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("启动恢复上次位置", color = TextMain,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("打开 App 直接回到上次的页签或媒体库；" +
                            "关则每次从首页开始。隐藏媒体库在媒体库页长按库卡。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = restoreLast, onCheckedChange = {
                        restoreLast = it
                        playerSettings.restoreLastPosition = it
                    })
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        StaticCard {
            // 首页板块显隐/排序（参照 Infuse 板块设置思路）：
            // 开关控制显隐，↑↓ 调整顺序，改完回首页即生效，随配置同步
            var sectionConfig by remember {
                mutableStateOf(HomeSectionConfigLogic.parse(
                    playerSettings.homeSectionConfig))
            }
            fun saveConfig(next: List<Pair<String, Boolean>>) {
                sectionConfig = next
                playerSettings.homeSectionConfig =
                    HomeSectionConfigLogic.encode(next)
            }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("首页板块", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Text("开关控制板块显示/隐藏，↑↓ 调整上下顺序；" +
                    "「各库最新添加」整组一起调。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                sectionConfig.forEachIndexed { index, (key, visible) ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .padding(vertical = 4.dp)) {
                        Text(HomeSectionConfigLogic.LABELS[key] ?: key,
                            color = if (visible) TextMain else TextDim,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f))
                        Chip("↑", selected = false) {
                            saveConfig(HomeSectionConfigLogic.move(
                                sectionConfig, key, -1))
                        }
                        Spacer(Modifier.width(6.dp))
                        Chip("↓", selected = false) {
                            saveConfig(HomeSectionConfigLogic.move(
                                sectionConfig, key, 1))
                        }
                        Spacer(Modifier.width(10.dp))
                        LumeSwitch(checked = visible, onCheckedChange = {
                            saveConfig(HomeSectionConfigLogic.toggle(
                                sectionConfig, key))
                        })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Chip("恢复默认顺序", selected = false) {
                    saveConfig(HomeSectionConfigLogic.parse(null))
                }
            }
        }
        }
        if (category == "播放") {
        SettingsSection(Icons.Filled.PlayCircle, "播放")
        StaticCard {
            var qualityWifi by remember {
                mutableStateOf(playerSettings.qualityWifiMbps) }
            var qualityMobile by remember {
                mutableStateOf(playerSettings.qualityMobileMbps) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("默认画质（码率上限）", color = TextMain,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("源码率超过上限时让服务器转码到该码率，低于上限" +
                    "仍直连原画。Wi-Fi 与移动数据分别默认，播放中点" +
                    "「画质」按钮可临时切换（从当前进度续播）。" +
                    "转码时杜比视界片子走 mpv 内核、无杜比效果。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Text("Wi-Fi / 有线默认", color = TextMain, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityLogic.TIERS_MBPS.forEach { mbps ->
                        Chip(QualityLogic.label(mbps),
                            selected = qualityWifi == mbps) {
                            qualityWifi = mbps
                            playerSettings.qualityWifiMbps = mbps
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("移动数据默认（省流量）", color = TextMain,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityLogic.TIERS_MBPS.forEach { mbps ->
                        Chip(QualityLogic.label(mbps),
                            selected = qualityMobile == mbps) {
                            qualityMobile = mbps
                            playerSettings.qualityMobileMbps = mbps
                        }
                    }
                }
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
            // A9 帧率匹配+音频直通：双内核共用，下次起播生效
            var matchFrameRate by remember {
                mutableStateOf(playerSettings.matchFrameRate) }
            var audioPassthrough by remember {
                mutableStateOf(playerSettings.audioPassthrough) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("帧率匹配", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("播放时按片源帧率切换显示刷新率（如 24p " +
                            "电影切到 24Hz），减少抖动；退出播放自动恢复。" +
                            "电视/盒子不支持或当前已匹配时不切换、不黑屏，" +
                            "切换瞬间画面可能短暂黑一下。默认开。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = matchFrameRate, onCheckedChange = {
                        matchFrameRate = it
                        playerSettings.matchFrameRate = it
                    })
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("音频直通（功放/回音壁）", color = TextMain,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("把 AC3/EAC3/DTS/DTS-HD/TrueHD 原码流交给" +
                            "功放或电视解码，功放屏上会显示源码格式；" +
                            "双内核都生效。设备未报告支持的编码会自动" +
                            "改回本机解码出声，不会无声。没接功放建议关" +
                            "（默认关）；倍速播放时可能自动改回解码。" +
                            "下次起播生效。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = audioPassthrough,
                        onCheckedChange = {
                            audioPassthrough = it
                            playerSettings.audioPassthrough = it
                        })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            var endBehavior by remember {
                mutableStateOf(playerSettings.endBehavior) }
            var countdownSeconds by remember {
                mutableStateOf(playerSettings.countdownSeconds) }
            var progressRetry by remember {
                mutableStateOf(playerSettings.progressRetryCount) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("播完行为", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Text("倒计时连播：播完弹「下一集」卡倒计时切集（可跨季）；" +
                    "直接连播：播完立刻切下一集；播完停止：返回上一页。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Countdown" to "倒计时连播",
                        "Direct" to "直接连播",
                        "Stop" to "播完停止").forEach { (value, label) ->
                        Chip(label, selected = endBehavior == value) {
                            endBehavior = value
                            playerSettings.endBehavior = value
                            autoPlayNext = value != "Stop"
                        }
                    }
                }
                if (endBehavior == "Countdown") {
                    Spacer(Modifier.height(12.dp))
                    Text("下一集卡倒计时", color = TextMain, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { seconds ->
                            Chip("$seconds 秒",
                                selected = countdownSeconds == seconds) {
                                countdownSeconds = seconds
                                playerSettings.countdownSeconds = seconds
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("进度上报重试", color = TextMain, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                Text("上报失败先重试这么多次，仍失败进离线队列，" +
                    "下次启动/起播自动补报，不丢进度。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 3).forEach { count ->
                        Chip(if (count == 0) "不重试" else "$count 次",
                            selected = progressRetry == count) {
                            progressRetry = count
                            playerSettings.progressRetryCount = count
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            var preferHw by remember {
                mutableStateOf(playerSettings.preferHardwareDecode) }
            var bufferTier by remember {
                mutableStateOf(playerSettings.bufferTier) }
            var externalFallback by remember {
                mutableStateOf(playerSettings.externalPlayerFallback) }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("视频", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("优先硬解", color = TextMain, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold)
                        Text("开：硬件解码优先（省电流畅）；关：软件解码，" +
                            "个别片子硬解花屏/卡顿时试。下次起播生效。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = preferHw, onCheckedChange = {
                        preferHw = it
                        playerSettings.preferHardwareDecode = it
                    })
                }
                Spacer(Modifier.height(14.dp))
                Text("缓冲 / 预读大小", color = TextMain, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                Text("大：预读更多、弱网少卡但占内存；小：省内存、起播快。" +
                    "下次起播生效。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "小", 1 to "标准", 2 to "大")
                        .forEach { (tier, label) ->
                            Chip(label, selected = bufferTier == tier) {
                                bufferTier = tier
                                playerSettings.bufferTier = tier
                            }
                        }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("外部播放器兜底", color = TextMain,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("播放失败时显示「外部播放器」按钮，把直连地址" +
                            "交给其它播放器播（进度不回传服务器）。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = externalFallback,
                        onCheckedChange = {
                            externalFallback = it
                            playerSettings.externalPlayerFallback = it
                        })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            Row(Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("防剧透", color = TextMain, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold)
                    Text("未看单集的剧照模糊、简介隐藏；" +
                        "看过或看到一半的集不受影响。",
                        color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                LumeSwitch(checked = hideSpoilers, onCheckedChange = {
                    hideSpoilers = it
                    playerSettings.hideSpoilers = it
                })
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("播放手势", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("手机播放时横滑快进退、左半屏上下滑调亮度、右半屏调音量、长按倍速（左慢放右快放，松手恢复）。电视盒子用遥控器，不受影响。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = gesturesEnabled, onCheckedChange = {
                        gesturesEnabled = it
                        playerSettings.gesturesEnabled = it
                    })
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("长按快放倍率", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("长按右半屏时的播放速度，松手恢复原倍速；长按左半屏固定 0.5x 慢放。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        longPressSpeed =
                            PlayerGestureLogic.nextLongPressSpeed(longPressSpeed)
                        playerSettings.longPressSpeed = longPressSpeed
                    }) {
                        Text(PlayerGestureLogic.formatSpeed(longPressSpeed))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        StaticCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("跳过片头片尾", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("进入片头/片尾时段自动跳过（片尾自动连播下一集），优先用服务器标记和章节识别；没有标记时用下面的手动秒数（仅电视剧），也可在播放页左侧「记片头/记片尾」按季保存。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = skipEnabled, onCheckedChange = {
                        skipEnabled = it
                        playerSettings.skipIntroOutro = it
                    })
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("手动片头秒数", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("无标记时，开头这段时间自动跳过。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        manualIntroSec = SkipLogic.nextSeconds(manualIntroSec)
                        playerSettings.manualIntroSec = manualIntroSec
                    }) { Text(SkipLogic.formatSeconds(manualIntroSec)) }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("手动片尾秒数", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("无标记时，结尾这段时间自动跳过并连播下一集。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        manualOutroSec = SkipLogic.nextSeconds(manualOutroSec)
                        playerSettings.manualOutroSec = manualOutroSec
                    }) { Text(SkipLogic.formatSeconds(manualOutroSec)) }
                }
            }
        }
        }
        if (category == "字幕") {
        SettingsSection(Icons.Filled.Subtitles, "字幕")
        StaticCard {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("字幕", color = TextMain, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold)
                Text("播放中点「字幕」可加载服务器外挂字幕或本地 srt/ass/vtt 文件，选择会按整季记住；下面的样式与延迟双内核生效，也可在播放中调整。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("字号", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        subtitleStyle = subtitleStyle.copy(sizeIndex =
                            SubtitleStyleLogic.nextIndex(subtitleStyle.sizeIndex,
                                SubtitleStyleLogic.sizeLabels.size))
                        playerSettings.subtitleStyle = subtitleStyle
                    }) { Text(SubtitleStyleLogic.sizeLabels[subtitleStyle.sizeIndex]) }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("颜色", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        subtitleStyle = subtitleStyle.copy(colorIndex =
                            SubtitleStyleLogic.nextIndex(subtitleStyle.colorIndex,
                                SubtitleStyleLogic.colorLabels.size))
                        playerSettings.subtitleStyle = subtitleStyle
                    }) { Text(SubtitleStyleLogic.colorLabels[subtitleStyle.colorIndex]) }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("背景", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        subtitleStyle = subtitleStyle.copy(backgroundIndex =
                            SubtitleStyleLogic.nextIndex(
                                subtitleStyle.backgroundIndex,
                                SubtitleStyleLogic.backgroundLabels.size))
                        playerSettings.subtitleStyle = subtitleStyle
                    }) {
                        Text(SubtitleStyleLogic
                            .backgroundLabels[subtitleStyle.backgroundIndex])
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("位置", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        subtitleStyle = subtitleStyle.copy(positionIndex =
                            SubtitleStyleLogic.nextIndex(
                                subtitleStyle.positionIndex,
                                SubtitleStyleLogic.positionLabels.size))
                        playerSettings.subtitleStyle = subtitleStyle
                    }) {
                        Text(SubtitleStyleLogic
                            .positionLabels[subtitleStyle.positionIndex])
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("字幕延迟", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("正数让字幕晚出，负数提前，每次调整 0.5 秒。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        subtitleDelayMs = SubtitleStyleLogic.clampDelayMs(
                            subtitleDelayMs - SubtitleStyleLogic.DELAY_STEP_MS)
                        playerSettings.subtitleDelayMs = subtitleDelayMs
                    }) { Text("-0.5", maxLines = 1, softWrap = false) }
                    Spacer(Modifier.width(8.dp))
                    Text(SubtitleStyleLogic.formatDelay(subtitleDelayMs),
                        color = TextMain, fontSize = 14.sp, maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(8.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                        subtitleDelayMs = SubtitleStyleLogic.clampDelayMs(
                            subtitleDelayMs + SubtitleStyleLogic.DELAY_STEP_MS)
                        playerSettings.subtitleDelayMs = subtitleDelayMs
                    }) { Text("+0.5", maxLines = 1, softWrap = false) }
                }
                Spacer(Modifier.height(12.dp))
                Text("播放中调整的手动延迟会按季保存，同季各集自动套用；" +
                    "这里改的是全局默认延迟。",
                    color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                var autoAlign by remember {
                    mutableStateOf(playerSettings.subtitleAutoAlign) }
                var alignThreshold by remember {
                    mutableStateOf(playerSettings.subtitleAlignThreshold) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("字幕自动对齐", color = TextMain, fontSize = 16.sp,
                            fontWeight = FontWeight.Bold)
                        Text("下载/加载外挂、在线、本地字幕后，用另一条" +
                            "服务器外挂轨作参考，自动校正整体偏移与" +
                            "越播越偏的漂移；匹配度达到阈值才套用，" +
                            "不够就保持原字幕。播放页字幕菜单也可手动对齐。",
                            color = TextDim, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    LumeSwitch(checked = autoAlign, onCheckedChange = {
                        autoAlign = it
                        playerSettings.subtitleAutoAlign = it
                    })
                }
                Spacer(Modifier.height(12.dp))
                Text("对齐匹配度阈值（越高越保守）", color = TextMain,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(70, 80, 85, 90).forEach { threshold ->
                        Chip("$threshold%",
                            selected = alignThreshold == threshold) {
                            alignThreshold = threshold
                            playerSettings.subtitleAlignThreshold = threshold
                        }
                    }
                }
            }
        }
        }
        if (category == "关于与更新") {
        SettingsSection(Icons.Filled.Info, "关于与更新")
        AboutAppCard(isTv)
        Spacer(Modifier.height(14.dp))
        AboutCrashLogCard()
        Spacer(Modifier.height(14.dp))
        AboutOpenSourceCard()
        Spacer(Modifier.height(14.dp))
        AboutPrivacyCard()
        Spacer(Modifier.height(24.dp))
        Button(onClick = onLogout, modifier = Modifier.tvFocusHighlight().height(50.dp)) {
            Text(if (hub.accounts.size > 1) "退出当前服务器账号"
                else "退出登录", fontSize = 16.sp)
        }
        }
    }
}

/**
 * 离线下载管理：列表显示进度，可暂停/继续/删除，
 * 下载完成点「离线播放」走本地文件（不联网、不上报）。
 * TV 遥控器可聚焦操作全部按钮。
 */
/**
 * 观看记录页：跨服务器汇总最近播放，单集按剧聚合（看过几集、最近
 * 一集、看到哪），按今天/昨天/本周/更早分组；点剧进剧详情选集续看，
 * 点电影进电影详情；长按出快捷菜单。TV 初始焦点落第一条。
 */
@Composable
fun HistoryScreen(hub: ServerHub, isTv: Boolean,
                  onItem: (MediaItem) -> Unit,
                  onSeries: (MediaItem) -> Unit) {
    var entries by remember { mutableStateOf<List<HistoryEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var menuItem by remember { mutableStateOf<MediaItem?>(null) }
    val firstFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    var restoreId by remember { mutableStateOf<String?>(null) }
    var restoredFor by remember { mutableStateOf<String?>(null) }
    var initialFocusDone by remember { mutableStateOf(false) }
    val historyListState = rememberSaveable(
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    LaunchedEffect(reload, hub) {
        error = null
        val perServer = coroutineScope {
            hub.visibleAccounts.map { account ->
                async {
                    runCatching { hub.apiFor(account.key).watchHistory() }
                }
            }.map { it.await() }
        }
        val successes = perServer.filter { it.isSuccess }
        if (successes.isEmpty() && perServer.isNotEmpty()) {
            error = "加载失败，请检查服务器连接后重试"
            entries = emptyList()
        } else {
            val today = java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date())
            entries = HistoryLogic.group(
                successes.flatMap { it.getOrDefault(emptyList()) }, today)
        }
    }
    // 初始焦点只落一次第一条；刷新/弹窗关闭不抢回第一条（A1）
    LaunchedEffect(entries, isTv) {
        if (isTv && !initialFocusDone && !entries.isNullOrEmpty()) {
            initialFocusDone = true
            delay(80)
            runCatching { firstFocus.requestFocus() }
        }
    }
    val historyRestoreTarget = if (restoredFor == restoreId) null
        else FocusMemoryLogic.fallbackKey(restoreId,
            entries?.map { it.representative.serverKey + "|" +
                it.representative.id } ?: emptyList())
    LaunchedEffect(entries, historyRestoreTarget) {
        if (historyRestoreTarget != null && restoreId != null) {
            restoredFor = restoreId
            delay(50)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) {
                restoreId = null
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text("观看记录", color = TextMain, fontSize = 26.sp,
            fontWeight = FontWeight.Bold)
        Text("最近看过的电影和剧，同一部剧的集会合并成一条",
            color = TextDim, fontSize = 13.sp,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        when {
            error != null -> ErrorBox(error!!) { reload++ }
            entries == null -> LoadingBox(SkeletonKind.History)
            entries!!.isEmpty() -> Text(
                "还没有观看记录。看一部片或一集剧，这里就会出现。",
                color = TextDim, fontSize = 14.sp)
            else -> LazyColumn(state = historyListState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = LocalGlassBottomInset.current),
                modifier = Modifier.weight(1f)) {
                var lastLabel: String? = null
                entries!!.forEachIndexed { index, entry ->
                    if (entry.dateLabel != lastLabel) {
                        lastLabel = entry.dateLabel
                        item(key = "label-${entry.dateLabel}-$index") {
                            Text(entry.dateLabel, color = TextMain,
                                fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(
                                    top = 14.dp, bottom = 8.dp))
                        }
                    }
                    item(key = entry.key) {
                        val rep = entry.representative
                        FocusableCard(
                            modifier = when {
                                rep.serverKey + "|" + rep.id ==
                                    historyRestoreTarget ->
                                    Modifier.focusRequester(restoreFocus)
                                index == 0 ->
                                    Modifier.focusRequester(firstFocus)
                                else -> Modifier
                            },
                            onClick = {
                                if (entry.episodeCount > 0) onSeries(rep)
                                else onItem(rep)
                            },
                            onLongClick = { menuItem = rep }) {
                            Row(Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(if (isTv) 190.dp else 140.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Surface2)) {
                                    hub.apiFor(rep).wideImageUrl(rep)?.let {
                                        SafeAsyncImage(it, entry.title,
                                            Modifier.matchParentSize())
                                    }
                                    if (rep.progressFraction > 0f && !rep.played) {
                                        LinearProgressIndicator(
                                            progress = { rep.progressFraction },
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth(),
                                            color = Accent,
                                            trackColor = Color.Black
                                                .copy(alpha = 0.5f))
                                    }
                                    SourceBadge(hub.sourceLabel(rep),
                                        Modifier.align(Alignment.TopStart))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(entry.title, color = TextMain,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    val sub = HistoryLogic.subtitle(entry)
                                    if (sub.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(sub, color = TextDim,
                                            fontSize = 13.sp)
                                    }
                                    rep.overview?.takeIf { it.isNotBlank() }
                                        ?.let {
                                            Spacer(Modifier.height(6.dp))
                                            Text(it, color = TextDim,
                                                fontSize = 13.sp,
                                                lineHeight = 18.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis)
                                        }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }
    menuItem?.let { target ->
        ItemQuickMenu(hub.apiFor(target), target,
            onDismiss = {
                menuItem = null
                restoreId = target.serverKey + "|" + target.id
            },
            onOpenDetail = { menuItem = null; onItem(it) })
    }
}

@Composable
fun DownloadsScreen(hub: ServerHub, isTv: Boolean,
                    onPlay: (MediaItem, MediaSource?) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { DownloadManager.init(context) }
    // 删除当前聚焦条目后焦点落邻居条目，不丢到导航（A1）
    val entryFocus = remember { mutableMapOf<String, FocusRequester>() }
    val downloadsScope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val downloadsListState = rememberSaveable(
        saver = androidx.compose.foundation.lazy.LazyListState.Saver) {
        androidx.compose.foundation.lazy.LazyListState() }
    // 批量管理多选：长按条目或点「批量管理」进入，点选/全选/
    // 选到此处（锚点=上次点选条目），批量删除带确认
    var selecting by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var anchorKey by remember { mutableStateOf<String?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var deleteHint by remember { mutableStateOf<String?>(null) }
    fun exitSelecting() {
        selecting = false
        selectedKeys = emptySet()
        anchorKey = null
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("离线下载", color = TextMain, fontSize = 26.sp,
            fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("下载到公共下载目录 Download/LumePlayer/，按 Emby 的" +
            "媒体库/剧名/季结构存放，外挂字幕同文件夹；" +
            "支持断点续传，离线播放不联网。长按条目可多选批量删除。",
            color = TextDim, fontSize = 13.sp)
        if (!DownloadManager.canWritePublic()) {
            Spacer(Modifier.height(10.dp))
            StaticCard {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("还没授权写入公共下载目录",
                        color = TextMain, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("未授权时新下载先放应用下载目录/LumePlayer/；" +
                        "授予「所有文件访问」后，新下载自动改放 " +
                        "Download/LumePlayer/（已下载的不挪位置）。",
                        color = TextDim, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Button(modifier = Modifier.tvFocusHighlight(),
                        onClick = {
                            val opened = runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings
                                            .ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        android.net.Uri.parse(
                                            "package:" +
                                                context.packageName))
                                        .addFlags(android.content.Intent
                                            .FLAG_ACTIVITY_NEW_TASK))
                            }.isSuccess || runCatching {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings
                                            .ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                        .addFlags(android.content.Intent
                                            .FLAG_ACTIVITY_NEW_TASK))
                            }.isSuccess
                            if (!opened) {
                                deleteHint = "这台设备没有所有文件访问" +
                                    "设置页，下载继续放应用下载目录"
                            }
                        }) {
                        Text("去授权所有文件访问", maxLines = 1,
                            softWrap = false)
                    }
                }
            }
        }
        if (DownloadManager.entries.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (selecting) "退出多选" else "☑ 批量管理",
                    selected = selecting) {
                    if (selecting) exitSelecting() else selecting = true
                }
                if (!selecting && DownloadManager.entries.any {
                        it.status == DownloadStatus.Paused ||
                            it.status == DownloadStatus.Failed ||
                            it.status == DownloadStatus.Queued }) {
                    Chip("▶ 全部继续", selected = false) {
                        val n = DownloadManager.resumeAll {
                            hub.apiFor(it) }
                        deleteHint = "已继续 $n 项下载"
                    }
                }
                if (!selecting && DownloadManager.entries.any {
                        it.status == DownloadStatus.Downloading ||
                            it.status == DownloadStatus.Queued }) {
                    Chip("⏸ 全部暂停", selected = false) {
                        val n = DownloadManager.pauseAll()
                        deleteHint = "已暂停 $n 项下载"
                    }
                }
                if (selecting) {
                    Chip("全选", selected =
                        selectedKeys.size ==
                            DownloadManager.entries.size) {
                        selectedKeys = SelectionLogic.toggleAll(
                            selectedKeys,
                            DownloadManager.entries.map { it.key })
                    }
                    Chip("删除所选 ${selectedKeys.size} 项",
                        selected = false) {
                        if (selectedKeys.isNotEmpty()) {
                            confirmDeleteSelected = true
                        }
                    }
                    Chip("取消", selected = false) { exitSelecting() }
                }
            }
            if (selecting) {
                Spacer(Modifier.height(6.dp))
                Text("已选 ${selectedKeys.size} 项 · 点条目勾选，" +
                    "长按条目「选到此处」连选一段",
                    color = Accent, fontSize = 13.sp)
            }
            deleteHint?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = Accent, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        if (DownloadManager.entries.isEmpty()) {
            Text("还没有下载。去任意电影详情页点「下载」试试。",
                color = TextDim, fontSize = 15.sp)
        }
        LazyColumn(state = downloadsListState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = LocalGlassBottomInset.current),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(DownloadManager.entries, key = { it.key }) { entry ->
                val checked = entry.key in selectedKeys
                FocusableCard(
                    modifier = if (selecting && checked)
                        Modifier.border(2.dp, Accent,
                            RoundedCornerShape(16.dp)) else Modifier,
                    onClick = {
                        if (selecting) {
                            selectedKeys = SelectionLogic.toggle(
                                selectedKeys, entry.key)
                            anchorKey = entry.key
                        }
                    },
                    onLongClick = {
                        if (selecting) {
                            selectedKeys = SelectionLogic.selectToHere(
                                selectedKeys,
                                DownloadManager.entries.map { it.key },
                                anchorKey, entry.key)
                            anchorKey = entry.key
                        } else {
                            selecting = true
                            selectedKeys = setOf(entry.key)
                            anchorKey = entry.key
                        }
                    }) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment =
                            Alignment.CenterVertically) {
                            if (selecting) {
                                Text(if (checked) "☑" else "☐",
                                    color = if (checked) Accent
                                        else TextDim,
                                    fontSize = 22.sp)
                                Spacer(Modifier.width(10.dp))
                            }
                            Text(entry.item.displayTitle, color = TextMain,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold)
                        }
                        hub.sourceLabel(entry.item.serverKey)?.let { label ->
                            Text(label, color = TextDim, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(entry.progressLabel, color = TextDim,
                            fontSize = 13.sp)
                        Text(DownloadManager.locationLabel(entry),
                            color = TextDim, fontSize = 12.sp)
                        if (entry.status == DownloadStatus.Downloading ||
                            entry.status == DownloadStatus.Paused) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { entry.progress },
                                modifier = Modifier.fillMaxWidth())
                        }
                        if (!selecting) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement =
                            Arrangement.spacedBy(10.dp)) {
                            if (entry.status == DownloadStatus.Done) {
                                Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                                    val file = DownloadManager
                                        .videoFile(entry)
                                    onPlay(entry.item.copy(
                                        localPath = file.absolutePath),
                                        entry.source)
                                }) { Text("▶ 离线播放", maxLines = 1, softWrap = false) }
                            }
                            if (entry.status ==
                                DownloadStatus.Downloading) {
                                Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                                    DownloadManager.pause(entry.key)
                                }) { Text("暂停", maxLines = 1, softWrap = false) }
                            }
                            if (entry.status == DownloadStatus.Paused ||
                                entry.status == DownloadStatus.Failed ||
                                entry.status == DownloadStatus.Queued) {
                                Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                                    DownloadManager.start(
                                        hub.apiFor(entry.item.serverKey),
                                        entry.key)
                                }) { Text("继续下载", maxLines = 1, softWrap = false) }
                            }
                            TextButton(onClick = {
                                val neighbor = FocusMemoryLogic
                                    .neighborAfterRemoval(
                                        DownloadManager.entries
                                            .map { it.key }, entry.key)
                                DownloadManager.delete(entry.key)
                                if (neighbor != null) {
                                    downloadsScope.launch {
                                        delay(60)
                                        runCatching {
                                            entryFocus[neighbor]
                                                ?.requestFocus() }
                                    }
                                }
                            }, modifier = Modifier.tvFocusHighlight().focusRequester(
                                entryFocus.getOrPut(entry.key) {
                                    FocusRequester() })) {
                                Text("删除",
                                    color = androidx.compose.ui.graphics
                                        .Color(0xFFFF7A7A))
                            }
                        }
                        }
                    }
                }
            }
        }
    }
    if (confirmDeleteSelected) {
        GlassAlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("删除所选下载？") },
            text = {
                Text("将删除已选 ${selectedKeys.size} 项下载文件，" +
                    "离线文件一并清除，不能恢复。")
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = {
                        val removed = DownloadManager
                            .deleteMany(selectedKeys)
                        deleteHint = "已删除 $removed 项下载"
                        confirmDeleteSelected = false
                        exitSelecting()
                    }) {
                    Text("删除", color = Color(0xFFFF7A7A))
                }
            },
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = { confirmDeleteSelected = false }) {
                    Text("取消")
                }
            },
        )
    }
}
