package app.lumeplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.LibraryView
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.Person
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.ResumeLogic
import app.lumeplayer.data.DisplayLogic
import app.lumeplayer.data.LibraryVisibilityLogic
import app.lumeplayer.data.SavedServer
import app.lumeplayer.data.DownloadManager
import app.lumeplayer.data.SessionStore
import app.lumeplayer.data.MusicLogic
import app.lumeplayer.player.MusicPlayer
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

sealed interface Screen {
    data object Home : Screen
    data object Libraries : Screen
    data object Search : Screen
    data object Settings : Screen
    data object Downloads : Screen
    data object MoviePilot : Screen
    data object History : Screen
    data object Music : Screen
    data class MusicCollection(val item: MediaItem) : Screen
    data object MusicPlayerScreen : Screen
    data class LibraryItems(val library: LibraryView) : Screen
    data class Detail(val itemId: String,
                      val serverKey: String = "") : Screen
    data class PersonWorks(val person: Person) : Screen
    data class GenreItems(val genre: String, val serverKey: String) : Screen
    data class SectionItems(val title: String,
                            val items: List<MediaItem>,
                            val sectionKey: String = "") : Screen
    data class Player(val item: MediaItem, val source: MediaSource?) : Screen
    data class Cast(val item: MediaItem, val source: MediaSource?) : Screen
}

@Composable
fun LumePlayerApp() {
    val themeContext = LocalContext.current
    var themeMode by remember {
        mutableStateOf(ThemeMode.fromStorage(
            PlayerSettings(themeContext).themeMode))
    }
    var dynamicColor by remember {
        mutableStateOf(PlayerSettings(themeContext).dynamicColor)
    }
    var seedColor by remember {
        mutableStateOf(PlayerSettings(themeContext).seedColor)
    }
    var interfaceStyle by remember {
        mutableStateOf(InterfaceStyle.fromStorage(
            PlayerSettings(themeContext).interfaceStyle))
    }
    var highContrast by remember {
        mutableStateOf(PlayerSettings(themeContext).highContrast)
    }
    // 自定义 UA/设备名注入 API 层（设置→网络与代理可改）
    remember {
        val ps = PlayerSettings(themeContext)
        app.lumeplayer.data.EmbyApi.customUserAgent = ps.customUserAgent
        app.lumeplayer.data.EmbyApi.customDeviceName = ps.customDeviceName
        true
    }
    LumePlayerTheme(themeMode, dynamicColor, seedColor, highContrast) {
      CompositionLocalProvider(
          LocalInterfaceStyle provides interfaceStyle) {
        val context = LocalContext.current
        val store = remember { SessionStore(context) }
        remember { DownloadManager.init(context) }
        val playerSettings = remember { PlayerSettings(context) }
        // 多服务器状态：账号列表 + 当前键 + 聚合/单服务器模式
        var accounts by remember {
            mutableStateOf(store.loadAccounts().first)
        }
        var currentKey by remember {
            mutableStateOf(store.loadAccounts().second)
        }
        var aggregate by remember {
            mutableStateOf(playerSettings.aggregateServers)
        }
        var animationEnhanced by remember {
            mutableStateOf(resolveAnimationEnhanced(context, playerSettings))
        }
        // 界面风格三档：真玻璃才实时模糊，低性能/API<31/动画
        // 增强关自动降级轻量玻璃（GlassLogic），设置页可切换
        val (deviceRamMb, deviceCores) = remember {
            deviceRamCores(context) }
        val glassBlurEnabled = GlassLogic.resolveBlurEnabled(
            interfaceStyle, animationEnhanced,
            android.os.Build.VERSION.SDK_INT, deviceRamMb, deviceCores)
        val glassLiquidEnabled = GlassLogic.resolveLiquidEnabled(
            interfaceStyle, animationEnhanced,
            android.os.Build.VERSION.SDK_INT, deviceRamMb, deviceCores)
        val hazeState = rememberHazeState()
        // 待机海报墙屏保（A11）：档位选择（null=没选过，TV 默认开/
        // 手机默认关）+ 设置页「立即预览」计数
        var screensaverChoice by remember {
            mutableStateOf(playerSettings.screensaverMinutesChoice)
        }
        var screensaverPreviewTick by remember {
            androidx.compose.runtime.mutableIntStateOf(0)
        }
        // TV 显示适配：画面边距 + 字号档（设置改完即时生效，重启保留）
        var overscanPercent by remember {
            mutableStateOf(playerSettings.overscanPercent) }
        var tvFontTier by remember {
            mutableStateOf(playerSettings.tvFontTier) }
        fun refreshDisplaySettings() {
            overscanPercent = playerSettings.overscanPercent
            tvFontTier = playerSettings.tvFontTier
        }
        var addingServer by remember { mutableStateOf(false) }
        val hub = remember(accounts, currentKey, aggregate) {
            ServerHub(accounts, currentKey, aggregate)
        }
        fun applyAccounts(result: Pair<List<SavedServer>, String?>) {
            accounts = result.first
            currentKey = result.second
        }
        val isTv = rememberIsTv()
        // 启动恢复上次位置（B8）：上次媒体库直达（库还在且未隐藏），
        // 否则回上次页签；关开关或无记录从首页开始
        val backStack = remember {
            val initial = mutableListOf<Screen>(Screen.Home)
            if (accounts.isNotEmpty() &&
                playerSettings.restoreLastPosition) {
                val last = LibraryVisibilityLogic.decodeLastPosition(
                    playerSettings.lastPosition)
                val lib = last?.library
                val account = lib?.let { l ->
                    accounts.firstOrNull { it.key == l.serverKey } }
                when {
                    lib != null && account != null &&
                        LibraryVisibilityLogic.keyFor(lib) !in
                            playerSettings.hiddenLibraryKeys -> {
                        initial.clear()
                        initial.add(Screen.Libraries)
                        initial.add(Screen.LibraryItems(
                            lib.copy(serverLabel = account.title)))
                    }
                    last != null -> {
                        initial.clear()
                        initial.add(when (last.tab) {
                            "Libraries" -> Screen.Libraries
                            "Search" -> Screen.Search
                            "History" -> Screen.History
                            "Music" -> Screen.Music
                            "Downloads" -> Screen.Downloads
                            "Settings" -> Screen.Settings
                            else -> Screen.Home
                        })
                    }
                }
            }
            mutableStateListOf<Screen>().apply { addAll(initial) }
        }
        val current = backStack.last()
        // 焦点恢复记忆（只记最近点过的海报，存在导航层才能跨页面保留）：
        // 首页记 "板块:条目id"，媒体库按库记条目id；恢复成功后清除，
        // 切页签回来不会又把焦点拽回海报。搜索页结果不保留，不做恢复。
        var homeRestoreKey by remember { mutableStateOf<String?>(null) }
        var libraryRestoreIds by remember {
            mutableStateOf<Map<String, String>>(emptyMap())
        }
        // 从媒体库返回媒体库页时焦点回刚进的那个库（A1）
        var librariesRestoreKey by remember { mutableStateOf<String?>(null) }
        // 音乐卡返回恢复（点艺术家/专辑进详情，返回焦点回原卡）
        var musicRestoreKey by remember { mutableStateOf<String?>(null) }
        // 主界面返回退出确认（防连续返回误退，默认取消）
        var showExitConfirm by remember { mutableStateOf(false) }

        fun tabName(screen: Screen): String = when (screen) {
            Screen.Libraries -> "Libraries"
            Screen.Search -> "Search"
            Screen.History -> "History"
            Screen.Music -> "Music"
            Screen.Downloads -> "Downloads"
            Screen.Settings -> "Settings"
            else -> "Home"
        }
        fun navigate(screen: Screen) {
            backStack.add(screen)
            // 记住上次媒体库，启动直达（B8）
            if (screen is Screen.LibraryItems) {
                playerSettings.lastPosition = LibraryVisibilityLogic
                    .encodeLastPosition("Libraries", screen.library)
            }
        }
        fun goBack() {
            if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
            // 从媒体库退回媒体库页后，上次位置更新为媒体库页
            if (backStack.last() == Screen.Libraries) {
                playerSettings.lastPosition = LibraryVisibilityLogic
                    .encodeLastPosition("Libraries", null)
            }
        }
        fun switchTab(screen: Screen) {
            backStack.clear(); backStack.add(screen)
            playerSettings.lastPosition = LibraryVisibilityLogic
                .encodeLastPosition(tabName(screen), null)
        }

        BackHandler(enabled = backStack.size > 1) { goBack() }
        // 根层级（主界面）返回不直接退出：弹确认框，焦点默认取消
        BackHandler(enabled = backStack.size == 1 &&
            accounts.isNotEmpty() && !addingServer) {
            showExitConfirm = true
        }

        // 启动自动检查更新（24 小时节流），发现新版弹窗提示并可在线更新
        AutoUpdateHost()
        // 启动补报进度离线队列（上次断网欠的进度/已看标记）
        LaunchedEffect(Unit) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    app.lumeplayer.data.ReportQueueFlusher.flush(context)
                }
            }
        }

        if (accounts.isEmpty() || addingServer) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                Modifier.fillMaxSize().background(Bg)
                    .statusBarsPadding().navigationBarsPadding()) {
              Box(Modifier.fillMaxSize().padding(
                  horizontal = if (isTv) DisplayLogic.paddingDp(
                      maxWidth.value, overscanPercent).dp else 0.dp,
                  vertical = if (isTv) DisplayLogic.paddingDp(
                      maxHeight.value, overscanPercent).dp else 0.dp)) {
                LoginScreen(
                    onLoggedIn = { s ->
                        applyAccounts(store.addOrUpdate(s))
                        addingServer = false
                        homeRestoreKey = null
                        libraryRestoreIds = emptyMap()
                        switchTab(Screen.Home)
                    },
                    title = if (addingServer) "添加服务器" else "LumePlayer",
                    subtitle = if (addingServer)
                        "登录另一台 Emby / Jellyfin，或同服务器的另一个账号"
                    else "连接你的 Emby / Jellyfin 服务器",
                    submitLabel = if (addingServer) "添加并切换" else "登录",
                    onCancel = if (addingServer) {
                        { addingServer = false }
                    } else null,
                    // 首次登录给账号同步入口（添加服务器时不给，
                    // 下载会覆盖本机服务器列表）
                    onSyncImported = if (addingServer) null else {
                        {
                            applyAccounts(store.loadAccounts())
                            homeRestoreKey = null
                            libraryRestoreIds = emptyMap()
                            switchTab(Screen.Home)
                        }
                    },
                    onPairLoggedIn = { session, displayName ->
                        applyAccounts(store.addOrUpdate(session, displayName))
                        addingServer = false
                        homeRestoreKey = null
                        libraryRestoreIds = emptyMap()
                        switchTab(Screen.Home)
                    },
                )
              }
            }
            return@CompositionLocalProvider
        }
        val inPlayer = current is Screen.Player || current is Screen.Cast

        val baseDensity = androidx.compose.ui.platform.LocalDensity.current
        // 玻璃导航叠在内容之上：滚动列表底部留白避开导航/迷你条，
        // 内容从半透明玻璃下透出来（海报墙透导航）。TV 侧栏占左，
        // 底部只有迷你条时留迷你条高度；播放页全屏不留。
        val showMiniBar = !inPlayer &&
            current !is Screen.MusicPlayerScreen && MusicPlayer.hasQueue
        val navBarBottomDp = with(baseDensity) {
            WindowInsets.navigationBars.getBottom(this).toDp()
        }
        val glassBottomInset = when {
            inPlayer -> 0.dp
            isTv -> if (showMiniBar) 64.dp else 0.dp
            // 液态浮岛贴近屏幕底部（不再叠加导航栏 inset），
            // 内容留白按浮岛实际高度算，避免底部空一大截
            else -> (if (glassLiquidEnabled) 64.dp
                else 68.dp + navBarBottomDp) +
                if (showMiniBar) 64.dp else 0.dp
        }
        CompositionLocalProvider(
            LocalAnimationEnhanced provides animationEnhanced,
            LocalGlassBottomInset provides glassBottomInset,
            LocalGlassBlurEnabled provides glassBlurEnabled,
            LocalGlassLiquidEnabled provides glassLiquidEnabled,
            LocalGlassHazeState provides
                if (glassBlurEnabled) hazeState else null,
            // TV 字号三档：只放大文字（sp），布局 dp 不变；手机不生效
            androidx.compose.ui.platform.LocalDensity provides
                if (isTv) androidx.compose.ui.unit.Density(
                    baseDensity.density,
                    baseDensity.fontScale *
                        DisplayLogic.fontScale(tvFontTier))
                else baseDensity) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize().background(Bg)) {
        val overscanH = if (isTv && !inPlayer)
            DisplayLogic.paddingDp(maxWidth.value, overscanPercent).dp
            else 0.dp
        val overscanV = if (isTv && !inPlayer)
            DisplayLogic.paddingDp(maxHeight.value, overscanPercent).dp
            else 0.dp
        // 玻璃导航叠层：内容铺满全屏从玻璃导航下透出，TV 内容
        // 左侧留侧栏宽（焦点目标不被侧栏遮住），手机底部靠列表
        // contentPadding 留白（LocalGlassBottomInset）。
        Box(Modifier.fillMaxSize()
            .padding(horizontal = overscanH, vertical = overscanV)) {
                // 播放页沉浸全屏不加 insets；其余页面顶部避开状态栏，
                // TV 加 overscan 安全边距
                Box(Modifier.fillMaxSize()
                    // 实时模糊背景捕获：只在玻璃模糊生效时挂一层，
                    // 导航/弹窗采样它；降级轻量版时零额外开销
                    .then(if (glassBlurEnabled && !inPlayer) {
                        Modifier.hazeSource(hazeState)
                    } else Modifier)
                    .padding(start = if (isTv && !inPlayer) 176.dp else 0.dp)
                    .then(if (inPlayer) Modifier else Modifier.statusBarsPadding())) {
                    val screenContent: @Composable (Screen) -> Unit = { screen ->
                    when (screen) {
                        Screen.Home -> HomeScreen(hub, isTv,
                            restoreFocusKey = homeRestoreKey,
                            onFocusRestored = { homeRestoreKey = null },
                            onItem = { section, item ->
                                homeRestoreKey = "$section:${item.serverKey}|${item.id}"
                                navigate(Screen.Detail(item.id, item.serverKey))
                            },
                            onPlayNextUp = { item ->
                                playerSettings.clearHiddenResume(
                                    ResumeLogic.keyFor(item))
                                homeRestoreKey = "nextup:${item.serverKey}|${item.id}"
                                // 有版本信息直接播放该集；没有则进详情选集，
                                // 与继续观看进详情的行为一致、不崩
                                if (item.mediaSources.isNotEmpty()) {
                                    navigate(Screen.Player(
                                        item, item.mediaSources.first()))
                                } else {
                                    navigate(Screen.Detail(item.seriesId ?: item.id,
                                            item.serverKey))
                                }
                            },
                            onSectionAll = { sectionKey, title, items ->
                                navigate(Screen.SectionItems(title, items,
                                    sectionKey)) },
                            onLibrary = { lib ->
                                homeRestoreKey =
                                    "libraries:${lib.serverKey}|${lib.id}"
                                if (MusicLogic.isMusicLibrary(lib.collectionType)) switchTab(Screen.Music) else navigate(Screen.LibraryItems(lib)) })
                        Screen.Libraries -> LibrariesScreen(hub, isTv,
                            restoreLibraryKey = librariesRestoreKey,
                            onFocusRestored = { librariesRestoreKey = null },
                            onLibrary = { lib ->
                                librariesRestoreKey =
                                    lib.serverKey + "|" + lib.id
                                if (MusicLogic.isMusicLibrary(lib.collectionType)) switchTab(Screen.Music) else navigate(Screen.LibraryItems(lib)) })
                        Screen.Search -> SearchScreen(hub, isTv,
                            onItem = { navigate(Screen.Detail(it.id, it.serverKey)) },
                            onPerson = { navigate(Screen.PersonWorks(it)) })
                        Screen.Music -> MusicScreen(hub, isTv,
                            restoreKey = musicRestoreKey,
                            onFocusRestored = { musicRestoreKey = null },
                            onCollection = {
                                musicRestoreKey =
                                    it.serverKey + "|" + it.id
                                navigate(Screen.MusicCollection(it)) })
                        is Screen.MusicCollection -> MusicCollectionScreen(
                            hub, screen.item, isTv,
                            onCollection = { navigate(Screen.MusicCollection(it)) },
                            onBack = ::goBack)
                        Screen.MusicPlayerScreen -> MusicPlayerScreen(
                            hub, isTv, onBack = ::goBack)
                        Screen.History -> HistoryScreen(hub, isTv,
                            onItem = { navigate(
                                Screen.Detail(it.id, it.serverKey)) },
                            onSeries = { navigate(Screen.Detail(
                                it.seriesId ?: it.id, it.serverKey)) })
                        Screen.Downloads -> DownloadsScreen(hub, isTv,
                            onPlay = { item, source ->
                                navigate(Screen.Player(item, source))
                            })
                        Screen.MoviePilot -> MoviePilotScreen(isTv)
                        Screen.Settings -> SettingsScreen(hub, isTv,
                            onSwitchServer = { key ->
                                applyAccounts(store.setCurrent(key))
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                                switchTab(Screen.Home)
                            },
                            onAddServer = { addingServer = true },
                            onRemoveServer = { key ->
                                applyAccounts(store.remove(key))
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                            },
                            onRenameServer = { key, name ->
                                applyAccounts(store.rename(key, name))
                            },
                            onToggleAggregateInclude = { key, include ->
                                applyAccounts(store.setIncludeInAggregate(
                                    key, include))
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                            },
                            onAggregateChange = { value ->
                                aggregate = value
                                playerSettings.aggregateServers = value
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                            },
                            onLogout = {
                                hub.current?.let {
                                    applyAccounts(store.remove(it.key))
                                }
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                                switchTab(Screen.Home)
                            },
                            onAnimationChange = { animationEnhanced = it },
                            onInterfaceStyleChange = {
                                interfaceStyle = it },
                            onScreensaverChange = {
                                screensaverChoice =
                                    playerSettings.screensaverMinutesChoice
                            },
                            onPreviewScreensaver = {
                                screensaverPreviewTick++
                            },
                            onDisplayChange = { refreshDisplaySettings() },
                            onThemeChange = {
                                val ps = PlayerSettings(themeContext)
                                themeMode = ThemeMode.fromStorage(ps.themeMode)
                                dynamicColor = ps.dynamicColor
                                seedColor = ps.seedColor
                                highContrast = ps.highContrast
                            },
                            onConfigSynced = {
                                // 同步下载/合并后刷新账号与聚合模式
                                applyAccounts(store.loadAccounts())
                                aggregate = playerSettings.aggregateServers
                                interfaceStyle = InterfaceStyle.fromStorage(
                                    playerSettings.interfaceStyle)
                                screensaverChoice =
                                    playerSettings.screensaverMinutesChoice
                                refreshDisplaySettings()
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                            },
                            onPairServerAdded = { session, displayName ->
                                applyAccounts(store.addOrUpdate(
                                    session, displayName))
                                homeRestoreKey = null
                                libraryRestoreIds = emptyMap()
                            })
                        is Screen.GenreItems -> GenreItemsScreen(
                            hub, screen.genre, screen.serverKey, isTv,
                            onItem = { navigate(
                                Screen.Detail(it.id, it.serverKey)) },
                            onBack = ::goBack)
                        is Screen.SectionItems -> ItemGridScreen(
                            hub, screen.title, screen.items, isTv,
                            onItem = { navigate(
                                Screen.Detail(it.id, it.serverKey)) },
                            onBack = ::goBack,
                            sectionKey = screen.sectionKey)
                        is Screen.LibraryItems -> LibraryItemsScreen(
                            hub.apiFor(screen.library), screen.library, isTv,
                            restoreItemId = libraryRestoreIds[screen.library.id],
                            onFocusRestored = {
                                libraryRestoreIds = libraryRestoreIds - screen.library.id
                            },
                            onItem = { item ->
                                libraryRestoreIds =
                                    libraryRestoreIds + (screen.library.id to item.id)
                                navigate(Screen.Detail(item.id, item.serverKey))
                            }, onBack = ::goBack)
                        is Screen.Detail -> DetailScreen(hub.apiFor(screen.serverKey),
                            screen.itemId, isTv,
                            // 聚合时合集详情带来源角标（单服务器为 null）
                            sourceLabel = hub.sourceLabel(screen.serverKey),
                            onPlay = { item, source ->
                                // 主动点播解除继续观看隐藏（A5）
                                playerSettings.clearHiddenResume(
                                    ResumeLogic.keyFor(item))
                                MusicPlayer.stopAndClear()
                                navigate(Screen.Player(item, source)) },
                            onCast = { item, source ->
                                playerSettings.clearHiddenResume(
                                    ResumeLogic.keyFor(item))
                                MusicPlayer.stopAndClear()
                                navigate(Screen.Cast(item, source)) },
                            // 相似推荐点进详情：压栈新详情，返回回到当前详情
                            onItem = { item -> navigate(
                                Screen.Detail(item.id, item.serverKey)) },
                            // 演职员点进人物作品页，返回回到当前详情
                            onPerson = { person ->
                                navigate(Screen.PersonWorks(person))
                            },
                            onGenre = { genre, serverKey -> navigate(
                                Screen.GenreItems(genre, serverKey)) },
                            onBack = ::goBack)
                        is Screen.PersonWorks -> PersonWorksScreen(
                            hub.apiFor(screen.person), screen.person, isTv,
                            onItem = { navigate(
                                Screen.Detail(it.id, it.serverKey)) },
                            onBack = ::goBack)
                        is Screen.Player -> PlayerScreen(hub.apiFor(screen.item),
                            screen.item, screen.source, isTv,
                            onBack = ::goBack,
                            onCast = { item, source ->
                                navigate(Screen.Cast(item, source)) })
                        is Screen.Cast -> CastScreen(hub.apiFor(screen.item),
                            screen.item, screen.source, isTv,
                            onBack = ::goBack)
                    }
                    }
                    if (inPlayer || !animationEnhanced) {
                        screenContent(current)
                    } else {
                        AnimatedContent(
                            targetState = current,
                            transitionSpec = {
                                (fadeIn(tween(220)) +
                                    slideInHorizontally(tween(220)) { it / 24 })
                                    .togetherWith(fadeOut(tween(160)))
                            },
                            label = "pageTransition",
                        ) { screen -> screenContent(screen) }
                    }
                }
                // 底部玻璃叠层：迷你播放条+手机底部导航同一块玻璃，
                // 海报墙从半透明染色下透出来
                if (showMiniBar || (!isTv && !inPlayer)) {
                    // 液态玻璃：导航栏悬浮成浮岛（四边留白+大圆角+阴影）
                    val floating = glassLiquidEnabled && !isTv
                    Column(Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = if (isTv && !inPlayer)
                            176.dp else if (floating) 16.dp else 0.dp,
                            end = if (floating) 16.dp else 0.dp,
                            bottom = if (floating) 6.dp else 0.dp)
                        .then(if (floating) Modifier
                            .shadow(18.dp,
                                RoundedCornerShape(28.dp))
                            .clip(
                                RoundedCornerShape(28.dp))
                            else Modifier)
                        .glassBlurBar()) {
                        if (showMiniBar) {
                            MusicMiniBar(hub,
                                onOpen = {
                                    navigate(Screen.MusicPlayerScreen) })
                        }
                        if (!isTv && !inPlayer) {
                            PhoneBottomNav(current,
                                onSelect = ::switchTab,
                                floating = floating)
                        }
                    }
                }
                if (isTv && !inPlayer) {
                    Box(Modifier.align(Alignment.CenterStart)) {
                        TvSideNav(current, onSelect = ::switchTab)
                    }
                }
        }
        if (showExitConfirm) {
            val cancelFocus = remember {
                androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(80)
                runCatching { cancelFocus.requestFocus() }
            }
            GlassAlertDialog(
                onDismissRequest = { showExitConfirm = false },
                title = { Text("退出 LumePlayer？") },
                text = { Text("确定要退出应用吗？") },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        modifier = Modifier.tvFocusHighlight(),
                        onClick = {
                            showExitConfirm = false
                            (context as? android.app.Activity)?.finish()
                        }) { Text("退出") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(
                        modifier = Modifier.tvFocusHighlight()
                            .focusRequester(cancelFocus),
                        onClick = { showExitConfirm = false }) {
                        Text("取消") }
                })
        }
        // 待机海报墙屏保（A11）：覆盖层盖住整页（含侧边/底部导航），
        // 底下界面不销毁，任意键/触摸退出回原界面焦点不丢；
        // 播放页/投屏页/音乐播放中不触发
        ScreensaverHost(
            hub = hub,
            isTv = isTv,
            timeoutMinutes = ScreensaverLogic.resolveMinutes(
                screensaverChoice, isTv),
            blocked = inPlayer || MusicPlayer.isPlaying,
            animationEnhanced = animationEnhanced,
            previewTick = screensaverPreviewTick,
        )
        }
        }
      }
    }
}

private data class NavEntry(val screen: Screen, val label: String, val icon: ImageVector)

private val navEntries = listOf(
    NavEntry(Screen.Home, "首页", Icons.Filled.Home),
    NavEntry(Screen.Libraries, "媒体库", Icons.Filled.LibraryBooks),
    NavEntry(Screen.Search, "搜索", Icons.Filled.Search),
    NavEntry(Screen.History, "观看记录", Icons.Filled.History),
    NavEntry(Screen.Music, "音乐", Icons.Filled.MusicNote),
    NavEntry(Screen.Downloads, "下载", Icons.Filled.Download),
    NavEntry(Screen.MoviePilot, "找片", Icons.Filled.Movie),
    NavEntry(Screen.Settings, "设置", Icons.Filled.Settings),
)

@Composable
private fun TvSideNav(current: Screen, onSelect: (Screen) -> Unit) {
    val floating = LocalGlassLiquidEnabled.current
    Column(
        Modifier.width(176.dp).fillMaxHeight()
            .then(if (floating) Modifier.padding(16.dp)
                .shadow(18.dp,
                    RoundedCornerShape(28.dp))
                .clip(
                    RoundedCornerShape(28.dp))
                else Modifier)
            .glassBlurSideBar().padding(16.dp)
    ) {
        Text("LumePlayer", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Native", color = Accent, fontSize = 13.sp)
        Spacer(Modifier.height(28.dp))
        navEntries.forEach { entry ->
            val selected = current == entry.screen
            Row(
                Modifier.fillMaxWidth()
                    .background(
                        if (selected) Accent.copy(alpha = 0.16f)
                        else Color.Transparent,
                        RoundedCornerShape(12.dp))
                    .focusableClickable { onSelect(entry.screen) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(entry.icon, entry.label, tint = if (selected) Accent else TextDim)
                Spacer(Modifier.width(12.dp))
                Text(entry.label, color = if (selected) TextMain else TextDim, fontSize = 16.sp)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PhoneBottomNav(current: Screen, onSelect: (Screen) -> Unit,
    floating: Boolean = false) {
    // 底部只留 4 个高频入口（首页/媒体库/搜索/更多），音乐/下载/设置
    // 收进「更多」面板：6 个并排太挤、误触多。TV 侧边栏竖排空间够，
    // 保留全部入口遥控器直达。
    var showMore by remember { mutableStateOf(false) }
    val moreFocus = remember {
        androidx.compose.ui.focus.FocusRequester() }
    val moreScope = androidx.compose.runtime.rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    fun closeMore() {
        showMore = false
        moreScope.launch {
            kotlinx.coroutines.delay(60)
            runCatching { moreFocus.requestFocus() }
        }
    }
    val mainEntries = navEntries.take(3)
    val moreEntries = navEntries.drop(3)
    val moreSelected = moreEntries.any { it.screen == current }
    Row(
        // 浮岛模式外层已留底部边距，内层不再叠 navigationBarsPadding，
        // 否则浮岛被顶得过高、遮挡内容且下方空一大截
        Modifier.fillMaxWidth()
            .then(if (floating) Modifier
                else Modifier.navigationBarsPadding())
            .padding(vertical = if (floating) 4.dp else 6.dp)
    ) {
        mainEntries.forEach { entry ->
            val selected = current == entry.screen
            Column(
                Modifier.weight(1f)
                    .background(
                        if (selected) Accent.copy(alpha = 0.16f)
                        else Color.Transparent,
                        RoundedCornerShape(16.dp))
                    .focusableClickable { onSelect(entry.screen) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(entry.icon, entry.label,
                    tint = if (selected) Accent else TextDim)
                Text(entry.label,
                    color = if (selected) Accent else TextDim, fontSize = 11.sp)
            }
        }
        Column(
            Modifier.weight(1f)
                .background(
                    if (moreSelected) Accent.copy(alpha = 0.16f)
                    else Color.Transparent,
                    RoundedCornerShape(16.dp))
                .then(Modifier.focusRequester(moreFocus))
                .focusableClickable { showMore = true }
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.MoreHoriz, "更多",
                tint = if (moreSelected) Accent else TextDim)
            Text("更多", color = if (moreSelected) Accent else TextDim,
                fontSize = 11.sp)
        }
    }
    if (showMore) {
        GlassAlertDialog(
            onDismissRequest = { closeMore() },
            title = { Text("更多") },
            text = {
                Column {
                    moreEntries.forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(
                                    if (current == entry.screen)
                                        Accent.copy(alpha = 0.16f)
                                    else Color.Transparent,
                                    androidx.compose.foundation.shape
                                        .RoundedCornerShape(12.dp))
                                .focusableClickable {
                                    showMore = false
                                    onSelect(entry.screen)
                                }
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(entry.icon, entry.label,
                                tint = if (current == entry.screen) Accent
                                    else TextDim)
                            Spacer(Modifier.width(14.dp))
                            Text(entry.label, color = TextMain,
                                fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                androidx.compose.material3.TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = { showMore = false }) { Text("关闭") }
            },
        )
    }
}
