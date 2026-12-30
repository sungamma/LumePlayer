package app.lumeplayer.ui

import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import android.view.WindowManager
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.Ticks
import app.lumeplayer.player.DlnaCast
import app.lumeplayer.player.DlnaDevice
import app.lumeplayer.player.EngineKind
import app.lumeplayer.player.EngineSelector
import app.lumeplayer.player.PlayRequest
import app.lumeplayer.player.PlaybackLog
import app.lumeplayer.player.PlaybackReporter
import app.lumeplayer.player.TrackSelectionLogic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 统一播放界面：按杜比判定选引擎（mpv / DV），App 内播放不跳转。
 * 手机触摸点按显隐控制层；TV 遥控器分工（见 PlayerRemoteLogic）：
 * 控制栏隐藏时左右快进退、上下/确认呼出控制栏；显示时方向键在
 * 返回/播放/音轨/字幕/倍速等按钮间移动焦点，确认键触发，
 * 无操作自动隐藏并把焦点交还根节点（恢复左右快进退）。
 */
@Composable
fun PlayerScreen(api: EmbyApi, item: MediaItem, source: MediaSource?, isTv: Boolean,
                 onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val engineKind = remember(source) { EngineSelector.select(source) }
    val engine = remember(engineKind) { EngineSelector.create(context, engineKind) }
    var reporter by remember { mutableStateOf<PlaybackReporter?>(null) }

    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0) }
    var durationMs by remember { mutableLongStateOf(0) }
    var controlsVisible by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var speed by remember { mutableFloatStateOf(1f) }
    var trackDialog by remember { mutableStateOf<String?>(null) } // "audio" / "subtitle"
    // 先按媒体源元数据（宽/高/旋转）预判宽高比与方向，竖屏视频一进来
    // 就竖屏、不先横屏闪一下；引擎报实际尺寸后校正（见 onVideoSize）
    val metadataAspect = remember(source) {
        val stream = source?.videoStream
        PlayerOrientationLogic.displayAspect(
            stream?.width, stream?.height, stream?.rotation ?: 0)
    }
    var videoAspect by remember { mutableStateOf(metadataAspect ?: 0f) }
    var retryCount by remember { mutableStateOf(0) }
    // DV 内核字幕叠加层（mpv 自渲染，不建此层）；引擎回调 cue 后直接喂给它
    var subtitleView by remember { mutableStateOf<SubtitleView?>(null) }
    val rootFocus = remember { FocusRequester() }
    // TV 焦点：控制栏呼出时焦点进按钮区（默认播放/暂停按钮），
    // 隐藏时交还根节点；音轨/字幕对话框关闭后焦点回原按钮
    val playButtonFocus = remember { FocusRequester() }
    val audioButtonFocus = remember { FocusRequester() }
    val subtitleButtonFocus = remember { FocusRequester() }
    val retryButtonFocus = remember { FocusRequester() }
    var focusButtonsOnShow by remember { mutableStateOf(isTv) }
    var controlsInteraction by remember { mutableStateOf(0) }
    var lastTrackDialogKind by remember { mutableStateOf<String?>(null) }

    fun showControls(focusButtons: Boolean) {
        controlsVisible = true
        controlsInteraction++
        if (focusButtons) focusButtonsOnShow = true
    }

    // 方向跟随视频：竖屏视频竖屏播、横屏/方形横屏播（传感器版可翻转
    // 180 度）；TV 不干预。宽高比变化（引擎校正/尺寸变化）时跟随调整，
    // 目标方向没变就不重复设置，避免无谓的配置变更。
    LaunchedEffect(videoAspect, isTv) {
        val target = when (PlayerOrientationLogic.decide(
            isTv, videoAspect.takeIf { it > 0f })) {
            PlayerOrientation.Portrait ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            PlayerOrientation.Landscape ->
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            PlayerOrientation.Unspecified -> null
        }
        if (target != null && activity?.requestedOrientation != target) {
            PlaybackLog.log("orientation aspect=$videoAspect target=$target")
            activity?.requestedOrientation = target
        }
    }

    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // 记下进入播放前的方向策略，退出时恢复，不锁死详情页等页面
        val prevOrientation = activity?.requestedOrientation
        // 播放沉浸式全屏：隐藏状态栏/导航栏，边缘滑动可短暂呼出
        val controller = activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        // 引擎回调可能来自 mpv 事件线程，统一切回主线程再动界面/导航
        val main = Handler(Looper.getMainLooper())
        engine.onStateChanged = { p, b -> main.post { playing = p; buffering = b } }
        engine.onVideoSize = { w, h, par, rot ->
            main.post {
                // 实际尺寸校正预判：宽高比与方向都跟随（双内核都回调，
                // mpv 报的是含旋转的显示尺寸 dwidth/dheight）
                PlayerOrientationLogic.displayAspect(w, h, rot, par)
                    ?.let { videoAspect = it }
            }
        }
        engine.onEnded = {
            main.post {
                val pos = engine.positionMs(); val dur = engine.durationMs()
                PlaybackLog.log("ended pos=$pos dur=$dur")
                if (dur > 0 && pos < dur - 30_000) {
                    // 远未播完就结束：不当作播完退出，提示重试
                    error = "播放提前结束（${Ticks.formatMs(pos)} / ${Ticks.formatMs(dur)}），可点重试"
                } else onBack()
            }
        }
        engine.onError = { msg ->
            main.post { PlaybackLog.log("error shown: $msg"); error = msg; buffering = false }
        }
        engine.onSubtitleCues = { cues -> main.post { subtitleView?.setCues(cues) } }
        onDispose {
            PlaybackLog.log("player dispose")
            if (!isTv && prevOrientation != null)
                activity?.requestedOrientation = prevOrientation
            controller?.show(WindowInsetsCompat.Type.systemBars())
            reporter?.stop(engine)
            engine.release()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    LaunchedEffect(retryCount) {
        // 控制栏显示时焦点在按钮区，不抢回根节点
        if (!controlsVisible) runCatching { rootFocus.requestFocus() }
        // 对照原版：先 PlaybackInfo 协商拿服务器 PlaySessionId，再直连+上报
        val negotiation = if (retryCount == 0)
            api.negotiatePlayback(item.id, source?.id) else null
        val url = api.directStreamUrl(item.id,
            negotiation?.mediaSourceId ?: source?.id, negotiation?.playSessionId)
        if (retryCount == 0) {
            PlaybackLog.start(context, engineKind, url)
            PlaybackLog.log("negotiation=" +
                if (negotiation != null) "ok" else "fallback-no-session")
        } else PlaybackLog.log("retry #$retryCount")
        error = null; buffering = true
        engine.load(PlayRequest(
            url = url,
            headers = api.streamHeaders(),
            title = item.displayTitle,
            startPositionMs = if (retryCount == 0)
                Ticks.ticksToMs(item.playbackPositionTicks) else positionMs,
        ))
        if (retryCount == 0) {
            val r = PlaybackReporter(api, item.id,
                negotiation?.mediaSourceId ?: source?.id, scope,
                negotiation?.playSessionId)
            reporter = r
            r.start(engine)
        }
        while (true) {
            positionMs = engine.positionMs()
            durationMs = engine.durationMs()
            delay(500)
        }
    }
    // 无操作 5 秒自动隐藏控制栏；按键/点击都会重置倒计时，
    // 对话框打开期间不隐藏（选完轨道回来控制栏还在）
    LaunchedEffect(controlsVisible, playing, controlsInteraction, trackDialog) {
        if (PlayerRemoteLogic.shouldAutoHide(
                controlsVisible, playing, trackDialog != null)) {
            delay(5000)
            controlsVisible = false
        }
    }
    // 焦点进出按钮区：遥控器呼出控制栏时聚焦播放/暂停按钮，
    // 控制栏隐藏后焦点交还根节点（左右键恢复快进退）
    LaunchedEffect(controlsVisible, focusButtonsOnShow, error) {
        when {
            controlsVisible && focusButtonsOnShow -> {
                runCatching { playButtonFocus.requestFocus() }
                focusButtonsOnShow = false
            }
            !controlsVisible && error == null ->
                runCatching { rootFocus.requestFocus() }
        }
    }
    // 音轨/字幕对话框关闭后，焦点回到打开它的按钮
    LaunchedEffect(trackDialog) {
        if (trackDialog == null && lastTrackDialogKind != null) {
            controlsInteraction++
            delay(50)
            runCatching {
                if (lastTrackDialogKind == "audio") audioButtonFocus.requestFocus()
                else subtitleButtonFocus.requestFocus()
            }
        }
    }
    // 播放失败时 TV 焦点落到「重试」，遥控器可直接确认
    LaunchedEffect(error) {
        if (error != null && isTv) {
            delay(50)
            runCatching { retryButtonFocus.requestFocus() }
        }
    }
    LaunchedEffect(controlsVisible, subtitleView) {
        subtitleView?.setBottomPaddingFraction(if (controlsVisible) 0.20f else 0.05f)
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus).focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val remoteKey = when (event.key) {
                    Key.DirectionLeft -> RemoteKey.Left
                    Key.DirectionRight -> RemoteKey.Right
                    Key.DirectionUp -> RemoteKey.Up
                    Key.DirectionDown -> RemoteKey.Down
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
                    Key.Spacebar -> RemoteKey.Center
                    Key.MediaPlayPause -> RemoteKey.PlayPause
                    else -> RemoteKey.Other
                }
                // 分工判定在 PlayerRemoteLogic：控制栏显示时方向键/确认键
                // 放行给按钮区做焦点移动与触发，根节点不再拦截
                when (PlayerRemoteLogic.decide(
                    controlsVisible, trackDialog != null, remoteKey)) {
                    PlayerKeyAction.SeekBack -> {
                        engine.seekTo(positionMs - 10_000)
                        showControls(focusButtons = true); true
                    }
                    PlayerKeyAction.SeekForward -> {
                        engine.seekTo(positionMs + 10_000)
                        showControls(focusButtons = true); true
                    }
                    PlayerKeyAction.ShowControls -> {
                        showControls(focusButtons = true); true
                    }
                    PlayerKeyAction.TogglePlayAndShow -> {
                        if (playing) engine.pause() else engine.play()
                        showControls(focusButtons = true); true
                    }
                    PlayerKeyAction.TogglePlay -> {
                        if (playing) engine.pause() else engine.play()
                        controlsInteraction++; true
                    }
                    PlayerKeyAction.PassToControls -> {
                        // 放行前先重置自动隐藏倒计时
                        controlsInteraction++; false
                    }
                    PlayerKeyAction.Ignore -> false
                }
            }
            .pointerInput(Unit) {
                // 手机触摸不变：点按显隐控制栏（不抢按钮焦点）
                detectTapGestures(onTap = {
                    if (controlsVisible) controlsVisible = false
                    else showControls(focusButtons = false)
                })
            }
    ) {
        // 视频容器占满全屏并居中：按视频宽高比等比 fit，只保留必要的
        // 对称黑边。此前 AspectRatioFrameLayout 作为 AndroidView 根节点时
        // 会把自身测量尺寸缩小并靠左上放置，四周黑边不对称、画面不居中；
        // 改为 Compose 层算好等比尺寸并居中，SurfaceView 填满该区域。
        // 竖屏视频在竖屏下铺满宽度、上下黑边；宽高比未知（0）时全屏。
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val videoModifier = if (videoAspect > 0f) {
                val containerAspect = maxWidth.value / maxHeight.value
                if (videoAspect > containerAspect) {
                    Modifier.fillMaxWidth().height(maxWidth / videoAspect)
                } else {
                    Modifier.height(maxHeight).width(maxHeight * videoAspect)
                }
            } else Modifier.fillMaxSize()
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { engine.attach(it) }
                },
                modifier = videoModifier,
            )
        }
        if (engineKind == EngineKind.DV) {
            // DV 字幕叠加层：SubtitleView 同时画文本字幕与 PGS 位图字幕
            // （杜比原盘常见 PGS，纯文本叠加会漏）。白字黑描边 + 半透明底，
            // 字号按画面高度比例（手机/TV 都适配），底部居中。
            AndroidView(
                factory = { ctx ->
                    SubtitleView(ctx).apply {
                        isClickable = false
                        isFocusable = false
                        setStyle(CaptionStyleCompat(
                            android.graphics.Color.WHITE,
                            android.graphics.Color.argb(102, 0, 0, 0),
                            android.graphics.Color.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            android.graphics.Color.BLACK,
                            null,
                        ))
                        setApplyEmbeddedStyles(true)
                        setApplyEmbeddedFontSizes(false)
                        setFractionalTextSize(if (isTv) 0.055f else 0.06f)
                        setBottomPaddingFraction(0.20f)
                        subtitleView = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (buffering && error == null) {
            CircularProgressIndicator(color = Accent, modifier = Modifier.align(Alignment.Center))
        }
        error?.let {
            Column(Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("播放失败：$it", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text("日志：Android/data/app.lumeplayer/files/playback-*.log",
                    color = Color.Gray, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayerControlButton("重试", requester = retryButtonFocus,
                        primary = true) { retryCount++ }
                    PlayerControlButton("返回") { onBack() }
                }
            }
        }
        if (controlsVisible && error == null) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f)).padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlayerControlButton("‹ 返回") { onBack() }
                    Spacer(Modifier.width(10.dp))
                    Text(item.displayTitle, color = Color.White, fontSize = 17.sp,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (engineKind == EngineKind.DV) "DV 内核" else "mpv 内核",
                        color = Accent, fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Ticks.formatMs(positionMs), color = Color.White, fontSize = 13.sp)
                    Slider(
                        value = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f,
                        onValueChange = { fraction ->
                            if (durationMs > 0) engine.seekTo((fraction * durationMs).toLong())
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    )
                    Text(Ticks.formatMs(durationMs), color = Color.White, fontSize = 13.sp)
                }
                // 竖屏时按钮一行放不下，允许横向滑动（横屏/TV 不溢出、无影响）
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    PlayerControlButton(
                        if (playing) "⏸ 暂停" else "▶ 播放",
                        requester = playButtonFocus, primary = true) {
                        if (playing) engine.pause() else engine.play()
                        controlsInteraction++
                    }
                    PlayerControlButton("-10s") {
                        engine.seekTo(positionMs - 10_000); controlsInteraction++
                    }
                    PlayerControlButton("+10s") {
                        engine.seekTo(positionMs + 10_000); controlsInteraction++
                    }
                    PlayerControlButton("音轨", requester = audioButtonFocus) {
                        lastTrackDialogKind = "audio"; trackDialog = "audio"
                    }
                    PlayerControlButton("字幕", requester = subtitleButtonFocus) {
                        lastTrackDialogKind = "subtitle"; trackDialog = "subtitle"
                    }
                    PlayerControlButton("${speed}x") {
                        speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; else -> 1f }
                        engine.setSpeed(speed)
                        controlsInteraction++
                    }
                }
            }
        }
    }

    trackDialog?.let { kind ->
        val tracks = if (kind == "audio") engine.audioTracks() else engine.subtitleTracks()
        // 对话框打开时焦点先落到当前选中条目（遥控器上下移动、确认选择）；
        // requester 只挂一条，避免同一 requester 挂多个焦点节点
        val selectedRowFocus = remember(kind) { FocusRequester() }
        val offSelected = kind == "subtitle" &&
            TrackSelectionLogic.subtitleOffSelected(tracks)
        val firstSelectedIndex = tracks.indexOfFirst { it.selected }
        AlertDialog(
            onDismissRequest = { trackDialog = null },
            title = { Text(if (kind == "audio") "选择音轨" else "选择字幕") },
            text = {
                LaunchedEffect(kind) {
                    runCatching { selectedRowFocus.requestFocus() }
                }
                LazyColumn {
                    if (kind == "subtitle") {
                        item {
                            // 一条字幕都没选中 = 当前关闭字幕，标 ✓
                            DialogChoiceRow(
                                TrackSelectionLogic.displayLabel("关闭字幕", offSelected),
                                selected = offSelected,
                                requester = if (offSelected) selectedRowFocus else null,
                            ) {
                                engine.selectSubtitleTrack(null); trackDialog = null
                            }
                        }
                    }
                    if (tracks.isEmpty()) {
                        item { Text("暂无可选轨道（播放开始后重试）", color = TextDim) }
                    }
                    itemsIndexed(tracks) { index, track ->
                        DialogChoiceRow(
                            TrackSelectionLogic.displayLabel(track.label, track.selected),
                            selected = track.selected,
                            requester = if (!offSelected && index == firstSelectedIndex)
                                selectedRowFocus else null,
                        ) {
                            if (kind == "audio") engine.selectAudioTrack(track.id)
                            else engine.selectSubtitleTrack(track.id)
                            trackDialog = null
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackDialog = null }) { Text("关闭") }
            },
        )
    }
}

/**
 * 播放控制栏按钮：手机触摸 + TV 遥控器统一，焦点放大描边可见，
 * 确认键触发（不用 Material Button，它在 TV 上焦点态不明显）。
 */
@Composable
private fun PlayerControlButton(text: String, requester: FocusRequester? = null,
                                primary: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .then(if (requester != null) Modifier.focusRequester(requester)
                  else Modifier)
            .background(if (primary) Accent else Surface2, RoundedCornerShape(12.dp))
            .focusableClickable(onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(text, color = Color.White, fontSize = 14.sp,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal)
    }
}

/** 投屏界面：发现 DLNA 设备 → 推送直连地址 → 播放/暂停/停止/拖动/状态同步。 */
@Composable
fun CastScreen(api: EmbyApi, item: MediaItem, source: MediaSource?, isTv: Boolean,
               onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var devices by remember { mutableStateOf<List<DlnaDevice>?>(null) }
    var selected by remember { mutableStateOf<DlnaDevice?>(null) }
    var status by remember { mutableStateOf("") }
    var castPosition by remember { mutableLongStateOf(0) }
    var castDuration by remember { mutableLongStateOf(0) }
    var transportState by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        status = "正在搜索局域网投屏设备…"
        devices = runCatching { DlnaCast.discover() }.getOrElse { emptyList() }
        status = if (devices.isNullOrEmpty()) "没找到投屏设备，确认电视/盒子已开机且在同一局域网"
                 else "选择要投屏的设备"
    }
    LaunchedEffect(selected) {
        val device = selected ?: return@LaunchedEffect
        while (true) {
            runCatching { DlnaCast.state(device) }.onSuccess { state ->
                transportState = state.transportState
                castPosition = state.positionMs
                castDuration = state.durationMs
            }
            delay(2000)
        }
    }

    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ 返回", color = Accent, fontSize = 16.sp) }
            Text("投屏", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Text(item.displayTitle, color = TextDim, fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        Text(status, color = TextDim, fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        if (devices == null) {
            CircularProgressIndicator(color = Accent)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(devices!!) { device ->
                    FocusableCard(onClick = {
                        selected = device
                        status = "正在推送到 ${device.name}…"
                        scope.launch {
                            runCatching {
                                DlnaCast.cast(device, api.directStreamUrl(item.id, source?.id),
                                    item.displayTitle)
                            }.onSuccess { status = "已投屏到 ${device.name}" }
                             .onFailure { status = "投屏失败，请确认电视与手机在同一局域网后重试" }
                        }
                    }) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text(device.name, color = TextMain, fontSize = 17.sp,
                                fontWeight = FontWeight.Bold)
                            Text(device.location, color = TextDim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        selected?.let { device ->
            Spacer(Modifier.height(24.dp))
            Text("状态：$transportState", color = TextMain, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Ticks.formatMs(castPosition), color = TextDim, fontSize = 13.sp)
                Slider(
                    value = if (castDuration > 0) castPosition.toFloat() / castDuration else 0f,
                    onValueChange = { fraction ->
                        if (castDuration > 0) scope.launch {
                            runCatching { DlnaCast.seek(device, (fraction * castDuration).toLong()) }
                        }
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text(Ticks.formatMs(castDuration), color = TextDim, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { scope.launch { runCatching { DlnaCast.play(device) } } }) {
                    Text("▶ 播放")
                }
                Button(onClick = { scope.launch { runCatching { DlnaCast.pause(device) } } }) {
                    Text("⏸ 暂停")
                }
                Button(onClick = {
                    scope.launch { runCatching { DlnaCast.stop(device) } }
                    selected = null; status = "已停止投屏"
                }) { Text("停止") }
            }
        }
    }
}
