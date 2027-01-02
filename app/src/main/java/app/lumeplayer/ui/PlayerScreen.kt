package app.lumeplayer.ui

import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceView
import android.view.WindowManager
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.Chapter
import app.lumeplayer.data.ChapterLogic
import app.lumeplayer.data.MediaSegment
import app.lumeplayer.data.ExternalSubtitleLogic
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.SubtitleChoice
import app.lumeplayer.data.SubtitleChoiceLogic
import app.lumeplayer.data.SubtitleCue
import app.lumeplayer.data.SubtitleParser
import app.lumeplayer.data.SubtitleStyle
import app.lumeplayer.data.SubtitleStyleLogic
import app.lumeplayer.data.SubtitleAlignLogic
import app.lumeplayer.data.QualityLogic
import app.lumeplayer.data.NetworkKindDetector
import app.lumeplayer.data.SkipLogic
import app.lumeplayer.data.TrickplayLogic
import app.lumeplayer.data.EndsAtLogic
import app.lumeplayer.data.NextUpLogic
import app.lumeplayer.data.OnlineSubtitleClient
import app.lumeplayer.data.OnlineSubtitleLogic
import app.lumeplayer.data.AudioTrackCandidate
import app.lumeplayer.data.PlaybackPreferenceLogic
import app.lumeplayer.data.SeriesLogic
import app.lumeplayer.data.Ticks
import app.lumeplayer.player.CastLogic
import app.lumeplayer.player.DlnaCast
import app.lumeplayer.player.DlnaDevice
import app.lumeplayer.player.EndedLogic
import app.lumeplayer.player.EngineKind
import app.lumeplayer.player.ExternalSubtitle
import app.lumeplayer.player.EngineSelector
import app.lumeplayer.player.PlayRequest
import app.lumeplayer.player.PlaybackLog
import app.lumeplayer.player.PlaybackReporter
import app.lumeplayer.player.PlaybackTuningLogic
import app.lumeplayer.player.TrackSelectionLogic
import app.lumeplayer.player.FrameRateLogic
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.layout.ContentScale

// 画中画远程操作广播
private const val PIP_ACTION = "app.lumeplayer.PIP_ACTION"
private const val PIP_EXTRA = "pip_code"
private const val PIP_TOGGLE = 1
private const val PIP_REWIND = 2
private const val PIP_FORWARD = 3

/**
 * 统一播放界面：按杜比判定选引擎（mpv / DV），App 内播放不跳转。
 * 手机触摸点按显隐控制层；TV 遥控器分工（见 PlayerRemoteLogic）：
 * 控制栏隐藏时左右快进退、上下/确认呼出控制栏；显示时方向键在
 * 返回/播放/音轨/字幕/倍速等按钮间移动焦点，确认键触发，
 * 无操作自动隐藏并把焦点交还根节点（恢复左右快进退）。
 * 剧集连播：进入时后台拉全季集列表，播完弹「下一集」卡片倒计时
 * 自动切集（跨季，设置里可关）；控制栏「选集」可手动换集。
 * 切集不退出播放页：上一集停止上报/标已看，新集重新协商上报，
 * 版本沿用同名版本，内核不同（DV/mpv）时换引擎并重新挂画面。
 */
@Composable
fun PlayerScreen(api: EmbyApi, item: MediaItem, source: MediaSource?, isTv: Boolean,
                 onBack: () -> Unit,
                 onCast: (MediaItem, MediaSource?) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    // 当前播放的集/版本可变（连播/选集切集），初始值来自进入参数
    var currentItem by remember { mutableStateOf(item) }
    var currentSource by remember { mutableStateOf(source) }
    val engineKind = EngineSelector.select(currentSource)
    var engine by remember {
        mutableStateOf(EngineSelector.create(context, EngineSelector.select(source)))
    }
    var reporter by remember { mutableStateOf<PlaybackReporter?>(null) }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    // 全季集列表（连播找下一集 + 选集面板共用），进入剧集时后台拉取
    var episodes by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var episodesSeriesId by remember { mutableStateOf<String?>(null) }
    val playerSettings = remember { PlayerSettings(context) }
    val gesturesEnabled = remember { playerSettings.gesturesEnabled }
    val skipEnabled = remember { playerSettings.skipIntroOutro }
    val manualIntroSec = remember { playerSettings.manualIntroSec }
    val manualOutroSec = remember { playerSettings.manualOutroSec }
    // A9 帧率匹配：开关进播放页时读一次；引擎探到的帧率兜底元数据
    val matchFrameRate = remember { playerSettings.matchFrameRate }
    var engineFps by remember { mutableStateOf<Float?>(null) }
    var appliedModeId by remember { mutableStateOf(0) }
    // 跳过片头片尾：服务器片段 + 章节（条目没带章节时补拉详情）
    var serverSegments by remember { mutableStateOf<List<MediaSegment>>(emptyList()) }
    var itemChapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    var seasonIntroSec by remember { mutableStateOf(0) }
    var seasonOutroSec by remember { mutableStateOf(0) }
    val longPressFastSpeed = remember {
        PlayerGestureLogic.normalizeLongPressSpeed(playerSettings.longPressSpeed)
    }
    var nextPrompt by remember { mutableStateOf<MediaItem?>(null) }
    var nextCountdown by remember { mutableStateOf(10) }
    // 片尾提前出卡（播完前）与播完后兜底卡区分：提前卡倒计时=
    // 剩余播放时间，播完直接切集不二次倒计时；用户取消提前卡后
    // 本集不再自动跳片尾/连播（nextDismissedItemId 记本集 id）
    var nextPromptPreEnd by remember { mutableStateOf(false) }
    var nextDismissedItemId by remember { mutableStateOf<String?>(null) }
    var nextFetchAttemptedItemId by remember { mutableStateOf<String?>(null) }
    // Trickplay 档位（切集刷新，详情补拉）；拖动预览目标/增量/序号
    // （序号驱动自动消失，连续拖动/连按左右键不断刷新显示时长）
    var trickplayInfos by remember { mutableStateOf(item.trickplay) }
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var seekPreviewDeltaMs by remember { mutableStateOf<Long?>(null) }
    var seekPreviewSeq by remember { mutableStateOf(0) }
    // 遥控快速跳转本轮状态：连点/长按递增步长，预览累积增量
    var lastRemoteSeekAtMs by remember { mutableLongStateOf(0) }
    var remoteSeekStreak by remember { mutableStateOf(0) }
    var remoteSeekDirection by remember { mutableStateOf(0) }
    var remoteSeekSessionDeltaMs by remember { mutableLongStateOf(0) }
    var remoteSeekTargetMs by remember { mutableStateOf<Long?>(null) }
    var episodeDialog by remember { mutableStateOf(false) }
    var chapterDialog by remember { mutableStateOf(false) }
    var loadGeneration by remember { mutableStateOf(0) }
    var endedItemId by remember { mutableStateOf<String?>(null) }

    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    // 缓冲下载速度与本次缓冲起始时刻（提示分级用）
    var downloadSpeedBps by remember { mutableLongStateOf(0L) }
    var bufferingSinceMs by remember { mutableLongStateOf(0L) }
    var hasStartedPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0) }
    var durationMs by remember { mutableLongStateOf(0) }
    // 本集峰值位置/最后已知时长：播完后引擎位置可能归零、轮询会把
    // positionMs 冲成 0，结束判定靠峰值兜底（见 EndedLogic）；
    // 切集/重新起播时清零。userPaused 区分用户手动暂停与 EOF 暂停：
    // 集尾兜底只对后者触发连播，用户暂停在片尾不抢播下一集。
    var peakPositionMs by remember { mutableLongStateOf(0) }
    var lastKnownDurationMs by remember { mutableLongStateOf(0) }
    var userPaused by remember { mutableStateOf(false) }
    // 防连播连跳（v0.4.9 真机：12→13→14 集十几秒连跳）：切集后
    // 协商期间引擎里还是上一集停在片尾的画面，轮询读它的位置会把
    // 新集位置/峰值污染成片尾。engineLoadedItemId 标记引擎真正
    // 加载的是哪一集，未加载新集时轮询不读位置、结束回调忽略；
    // episodeLoadStartedAtMs/episodeStartPositionMs 供起播保护期判定。
    var engineLoadedItemId by remember { mutableStateOf<String?>(null) }
    var episodeLoadStartedAtMs by remember { mutableLongStateOf(0) }
    var episodeStartPositionMs by remember { mutableLongStateOf(0) }
    // 轮询节拍：保护期过后即使位置冻结在片尾，也能重新判定集尾
    var pollTick by remember { mutableLongStateOf(0) }
    var controlsVisible by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    // 倍速记住上次档位，下次打开沿用
    var speed by remember {
        mutableFloatStateOf(
            PlayerGestureLogic.normalizeSpeed(playerSettings.playbackSpeed))
    }
    // 播放方向模式（自动/横屏/竖屏）：手动覆盖自动判定并记住选择
    var orientationMode by remember {
        mutableStateOf(OrientationMode.fromStorage(
            playerSettings.orientationMode))
    }
    // 画中画：小窗中隐藏控制栏/手势，只留画面与字幕
    var isInPip by remember { mutableStateOf(false) }
    // 锁屏：锁定后隐藏控制栏与手势，点按只显示解锁按钮，防误触
    var locked by remember { mutableStateOf(false) }
    var unlockVisible by remember { mutableStateOf(false) }
    // 手势提示浮层（seek 目标/亮度/音量/长按倍速），手势结束自动消失
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var trackDialog by remember { mutableStateOf<String?>(null) } // "audio" / "subtitle"
    var onlineSubtitleDialog by remember { mutableStateOf(false) }
    // 字幕样式/延迟（双内核共用，播放中改即时生效并记住）
    var subtitleStyle by remember { mutableStateOf(playerSettings.subtitleStyle) }
    var subtitleDelayMs by remember {
        mutableLongStateOf(playerSettings.subtitleDelayMs)
    }
    // DV 外挂字幕叠加层 cue（mpv 走原生 sub-add，不用此层）与当前外挂标签
    var externalCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var externalLabel by remember { mutableStateOf<String?>(null) }
    // 当前外挂字幕原始来源（自动对齐/手动再对齐用；对齐后加载的是
    // 校正副本，原始来源保留以便换参考轨重算）
    var currentExternalSubtitle by remember {
        mutableStateOf<ExternalSubtitle?>(null) }
    var currentExternalChoice by remember {
        mutableStateOf<SubtitleChoice?>(null) }
    var subtitleAutoAlign by remember {
        mutableStateOf(playerSettings.subtitleAutoAlign) }
    // 先按媒体源元数据（宽/高/旋转）预判宽高比与方向，竖屏视频一进来
    // 就竖屏、不先横屏闪一下；引擎报实际尺寸后校正（见 onVideoSize）
    val metadataAspect = remember(currentSource) {
        val stream = currentSource?.videoStream
        PlayerOrientationLogic.displayAspect(
            stream?.width, stream?.height, stream?.rotation ?: 0)
    }
    var videoAspect by remember { mutableStateOf(metadataAspect ?: 0f) }
    var retryCount by remember { mutableStateOf(0) }
    // 整剧音轨记忆只自动套用一次；用户手动选过后不再被轮询覆盖
    var manualAudioItemId by remember { mutableStateOf<String?>(null) }
    // 当前条目是否已切到服务器转码；直连失败只自动回退一次，防死循环
    var transcodingItemId by remember { mutableStateOf<String?>(null) }
    // 画质档位：null=按当前网络默认（Wi-Fi/移动分别默认），
    // 播放中手动切换后本会话沿用所选档位（含连播下一集）
    var qualityOverrideMbps by remember { mutableStateOf<Int?>(null) }
    var qualityDialog by remember { mutableStateOf(false) }
    val qualityButtonFocus = remember { FocusRequester() }
    fun effectiveQualityMbps(): Int = qualityOverrideMbps
        ?: NetworkKindDetector.defaultQualityMbps(context, playerSettings)
    var transcodeFallbackItemId by remember { mutableStateOf<String?>(null) }
    var playerDisposed by remember { mutableStateOf(false) }
    // DV 内核字幕叠加层（mpv 自渲染，不建此层）；引擎回调 cue 后直接喂给它
    var subtitleView by remember { mutableStateOf<SubtitleView?>(null) }
    val rootFocus = remember { FocusRequester() }
    // TV 焦点：控制栏呼出时焦点进按钮区（默认播放/暂停按钮），
    // 隐藏时交还根节点；音轨/字幕对话框关闭后焦点回原按钮
    val playButtonFocus = remember { FocusRequester() }
    val audioButtonFocus = remember { FocusRequester() }
    val subtitleButtonFocus = remember { FocusRequester() }
    val retryButtonFocus = remember { FocusRequester() }
    val episodeButtonFocus = remember { FocusRequester() }
    val chapterButtonFocus = remember { FocusRequester() }
    val nextPlayButtonFocus = remember { FocusRequester() }
    val skipButtonFocus = remember { FocusRequester() }
    var focusButtonsOnShow by remember { mutableStateOf(isTv) }
    var controlsInteraction by remember { mutableStateOf(0) }
    var lastTrackDialogKind by remember { mutableStateOf<String?>(null) }
    var episodeDialogOpened by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    fun showControls(focusButtons: Boolean) {
        controlsVisible = true
        controlsInteraction++
        if (focusButtons) focusButtonsOnShow = true
    }

    /** 显示拖动预览（Trickplay/章节图/剧照/纯时间，见下方浮层）。 */
    fun showSeekPreview(targetMs: Long, deltaMs: Long? = null) {
        seekPreviewMs = if (durationMs > 0)
            targetMs.coerceIn(0, durationMs) else targetMs.coerceAtLeast(0)
        seekPreviewDeltaMs = deltaMs
        seekPreviewSeq++
    }

    /**
     * 遥控左右键跳转：单点 ±10 秒；1.5 秒内连点步长递增
     * （10→20→30→60→120 秒）；长按重复事件按住越久步长越大。
     * 目标以本轮上次目标为基准累加（引擎 seek 异步、位置轮询
     * 有滞后），Trickplay 预览显示本轮累积增量与目标画面。
     * 跳转只呼出控制栏不抢焦点，连点期间左右键继续跳转而不是
     * 移焦点（此前快进一下控制栏弹出、再按就移焦点，只能
     * 10 秒 10 秒点，是 wei 反馈的根源）。
     */
    fun remoteSeek(direction: Int, repeatCount: Int) {
        val now = System.currentTimeMillis()
        val inWindow = RemoteSeekLogic.inStreakWindow(
            lastRemoteSeekAtMs, now, remoteSeekDirection, direction)
        val step = if (repeatCount >= 1)
            RemoteSeekLogic.longPressStepMs(repeatCount)
        else {
            remoteSeekStreak = if (inWindow) remoteSeekStreak + 1 else 1
            RemoteSeekLogic.streakStepMs(remoteSeekStreak)
        }
        if (!inWindow) remoteSeekSessionDeltaMs = 0
        val base = if (inWindow) remoteSeekTargetMs ?: positionMs
            else positionMs
        val rawTarget = base + direction * step
        val target = if (durationMs > 0)
            rawTarget.coerceIn(0, durationMs)
        else rawTarget.coerceAtLeast(0)
        remoteSeekSessionDeltaMs += target - base
        remoteSeekTargetMs = target
        remoteSeekDirection = direction
        lastRemoteSeekAtMs = now
        positionMs = target
        engine.seekTo(target)
        showSeekPreview(target, remoteSeekSessionDeltaMs)
        showControls(focusButtons = false)
    }

    // 手势检测器读最新状态（不因状态变化重启检测器）
    val lockedState = rememberUpdatedState(locked)
    val pipState = rememberUpdatedState(isInPip)
    val controlsVisibleState = rememberUpdatedState(controlsVisible)
    val nextPromptState = rememberUpdatedState(nextPrompt)
    val positionState = rememberUpdatedState(positionMs)
    val durationState = rememberUpdatedState(durationMs)
    val speedState = rememberUpdatedState(speed)
    val errorState = rememberUpdatedState(error)
    val trackDialogState = rememberUpdatedState(trackDialog)
    val episodeDialogState = rememberUpdatedState(episodeDialog)

    /** 手势是否生效：手机、设置开启、未锁屏、无对话框/下一集卡片/错误页。 */
    fun gesturesActive(): Boolean =
        !isTv && gesturesEnabled && !lockedState.value && !pipState.value &&
            nextPromptState.value == null && errorState.value == null &&
            trackDialogState.value == null && !episodeDialogState.value && !chapterDialog

    fun aspectOf(src: MediaSource?): Float? {
        val stream = src?.videoStream
        return PlayerOrientationLogic.displayAspect(
            stream?.width, stream?.height, stream?.rotation ?: 0)
    }

    /** 拉全季集列表（已拉过同一部剧直接用缓存）；失败返回空，不阻断播放。 */
    suspend fun ensureEpisodes(seriesId: String?): List<MediaItem> {
        if (seriesId.isNullOrBlank()) return emptyList()
        if (episodesSeriesId == seriesId && episodes.isNotEmpty()) return episodes
        val eps = runCatching { api.episodes(seriesId) }.getOrDefault(emptyList())
        if (eps.isNotEmpty()) { episodes = eps; episodesSeriesId = seriesId }
        return eps
    }

    /** DV 外挂字幕：下载/读本地文件并解析成 cue 叠加渲染。 */
    fun loadExternalCues(subtitle: ExternalSubtitle) {
        scope.launch {
            val content = if (subtitle.location.startsWith("http")) {
                api.downloadText(subtitle.location)
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        api.decodeSubtitleBytes(File(subtitle.location).readBytes())
                    }.getOrNull()
                }
            }
            val cues = content?.let {
                SubtitleParser.parse(it, subtitle.format)
            } ?: emptyList()
            externalCues = cues
            if (cues.isEmpty()) {
                gestureHint = "外挂字幕加载失败或格式不支持"
            }
            PlaybackLog.log("external cues=${cues.size} ${subtitle.label}")
        }
    }

    /** 取一条外挂字幕的 cue（URL 下载或本地文件，失败返回空）。 */
    suspend fun fetchSubtitleCues(subtitle: ExternalSubtitle):
            List<SubtitleCue> {
        val content = if (subtitle.location.startsWith("http")) {
            api.downloadText(subtitle.location)
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    api.decodeSubtitleBytes(
                        File(subtitle.location).readBytes())
                }.getOrNull()
            }
        }
        return content?.let {
            SubtitleParser.parse(it, subtitle.format)
        } ?: emptyList()
    }

    /**
     * 自动对齐：用另一条服务器外挂轨作参考（优先不同语言，
     * 其次默认标记轨），校正目标字幕偏移与漂移；匹配度达到
     * 设置阈值（默认 85%）才套用校正副本，否则保持原字幕。
     * 无参考轨/解析失败静默跳过（手动触发时给提示）。
     */
    fun alignExternalSubtitle(subtitle: ExternalSubtitle,
                              manual: Boolean = false) {
        val itemId = currentItem.id
        scope.launch {
            val targetCues = fetchSubtitleCues(subtitle)
            if (targetCues.size < SubtitleAlignLogic.MIN_CUES) {
                if (manual) gestureHint = "当前字幕太短或解析失败，无法自动对齐"
                return@launch
            }
            val candidates = (currentSource?.subtitleStreams ?: emptyList())
                .filter {
                    it.isExternal &&
                        ExternalSubtitleLogic.isTextSubtitle(it.codec) &&
                        ExternalSubtitleLogic.label(it) != subtitle.label
                }
                .sortedWith(compareByDescending<app.lumeplayer.data.MediaStream> {
                    // 不同语言的轨更可能是独立对轴的参考；同语言次之
                    val lang = it.language?.lowercase()
                    val targetLang = subtitle.language?.lowercase()
                    if (lang != null && targetLang != null &&
                        lang != targetLang) 1 else 0
                }.thenByDescending { it.isDefault })
            var referenceCues: List<SubtitleCue> = emptyList()
            var referenceLabel: String? = null
            for (stream in candidates) {
                val url = api.externalSubtitleUrl(
                    currentItem.id, currentSource?.id, stream) ?: continue
                val cues = fetchSubtitleCues(ExternalSubtitle(url,
                    ExternalSubtitleLogic.label(stream), stream.language,
                    ExternalSubtitleLogic.streamFormat(stream.codec)))
                if (cues.size >= SubtitleAlignLogic.MIN_CUES) {
                    referenceCues = cues
                    referenceLabel = ExternalSubtitleLogic.label(stream)
                    break
                }
            }
            if (referenceCues.isEmpty()) {
                if (manual) {
                    gestureHint = "没有可作参考的另一条外挂字幕轨，无法自动对齐"
                }
                return@launch
            }
            val result = withContext(Dispatchers.Default) {
                SubtitleAlignLogic.align(referenceCues, targetCues,
                    playerSettings.subtitleAlignThreshold)
            }
            PlaybackLog.log("subtitle align match=${result.matchPercent}% " +
                "offset=${result.offsetMs} slope=${result.slope} " +
                "applied=${result.applied} ref=$referenceLabel")
            // 用户已切走/切集：结果作废，不覆盖当前字幕
            if (currentItem.id != itemId ||
                currentExternalSubtitle?.location != subtitle.location) {
                return@launch
            }
            if (!result.applied) {
                gestureHint = "自动对齐匹配度 ${result.matchPercent}%，" +
                    "未达 ${playerSettings.subtitleAlignThreshold}% 阈值，未套用"
                return@launch
            }
            val alignedCues = SubtitleAlignLogic.applyTo(targetCues, result)
            val alignedFile = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "subtitles")
                        .apply { mkdirs() }
                    val name = "aligned_" +
                        (subtitle.location + itemId).hashCode()
                            .toUInt().toString(16) + ".srt"
                    File(dir, name).apply {
                        writeText(SubtitleAlignLogic.toSrt(alignedCues),
                            Charsets.UTF_8)
                    }
                }.getOrNull()
            } ?: return@launch
            val aligned = ExternalSubtitle(alignedFile.absolutePath,
                subtitle.label + " · 已对齐", subtitle.language, "srt")
            externalLabel = aligned.label
            if (engine.kind == EngineKind.DV) externalCues = alignedCues
            engine.loadExternalSubtitle(aligned)
            gestureHint = "字幕已自动对齐（${result.describe()}）"
        }
    }

    /** 手动选外挂字幕（服务器/本地/在线共用）：挂载 + 整季/条目记忆
     *  + 下载后自动对齐（设置开启时）。 */
    fun applyExternalSubtitle(subtitle: ExternalSubtitle,
                              choice: SubtitleChoice) {
        externalLabel = subtitle.label
        currentExternalSubtitle = subtitle
        currentExternalChoice = choice
        if (engine.kind == EngineKind.DV) loadExternalCues(subtitle)
        else externalCues = emptyList()
        engine.loadExternalSubtitle(subtitle)
        val key = if (choice is SubtitleChoice.LocalFile) {
            SubtitleChoiceLogic.memoryKey(null, null, currentItem.id)
        } else {
            SubtitleChoiceLogic.memoryKey(currentItem.seriesId,
                currentItem.parentIndexNumber, currentItem.id)
        }
        playerSettings.setSubtitleChoice(key, choice)
        gestureHint = "已加载${subtitle.label}"
        if (playerSettings.subtitleAutoAlign) {
            alignExternalSubtitle(subtitle)
        }
    }

    fun saveSubtitleChoice(choice: SubtitleChoice) {
        externalCues = emptyList()
        externalLabel = null
        currentExternalSubtitle = null
        currentExternalChoice = null
        playerSettings.setSubtitleChoice(
            SubtitleChoiceLogic.memoryKey(currentItem.seriesId,
                currentItem.parentIndexNumber, currentItem.id), choice)
    }

    fun applySubtitleStyle(style: SubtitleStyle) {
        subtitleStyle = style
        playerSettings.subtitleStyle = style
        engine.setSubtitleStyle(style)
    }

    fun applySubtitleDelay(delayMs: Long) {
        subtitleDelayMs = SubtitleStyleLogic.clampDelayMs(delayMs)
        // 全局默认 + 按季保存：同季各集自动套用本季延迟，
        // 自动对齐校正后仍可用手动延迟微调（两者叠加）
        playerSettings.subtitleDelayMs = subtitleDelayMs
        playerSettings.setSeasonSubtitleDelayMs(
            SubtitleChoiceLogic.memoryKey(currentItem.seriesId,
                currentItem.parentIndexNumber, currentItem.id),
            subtitleDelayMs)
        engine.setSubtitleDelayMs(subtitleDelayMs)
    }

    // 本地字幕文件选择：复制到缓存目录（mpv/DV 都能读路径），
    // 电视盒子若无文件选择器则此入口点了没反应，服务器外挂不受影响
    val localSubtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                }.getOrNull() ?: "subtitle.srt"
            }
            val format = ExternalSubtitleLogic.localFormat(name)
            if (format == null) {
                gestureHint = "只支持 srt/ass/vtt 字幕文件"
                return@launch
            }
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
                    val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val dest = File(dir, safeName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { input.copyTo(it) }
                    } ?: error("open failed")
                    dest
                }.getOrNull()
            }
            if (copied == null) {
                gestureHint = "本地字幕读取失败"
            } else {
                applyExternalSubtitle(
                    ExternalSubtitle(copied.absolutePath, "本地 · $name",
                        null, format),
                    SubtitleChoice.LocalFile(copied.absolutePath, name))
            }
            trackDialog = null
        }
    }

    /**
     * 加载一集/一部片并上报开始：先 PlaybackInfo 协商拿服务器
     * PlaySessionId，再直连+上报（对照原版）。generation 防快速切集时
     * 旧协商晚到覆盖新集。重试时不重新协商、不新建上报。
     */
    fun startPlayback(target: MediaItem, targetSource: MediaSource?,
                      startPositionMs: Long, isRetry: Boolean = false,
                      forceTranscode: Boolean = false,
                      qualityMbps: Int? = null) {
        if (!isRetry) {
            // 新一集：峰值/时长/位置立刻清零，结束判定不串集；
            // 引擎尚未加载新集前轮询不读旧集片尾位置（防连跳）
            peakPositionMs = startPositionMs
            lastKnownDurationMs =
                target.runTimeTicks?.let { Ticks.ticksToMs(it) } ?: 0
            positionMs = startPositionMs
            durationMs = lastKnownDurationMs
            userPaused = false
            hasStartedPlaying = false
            engineLoadedItemId = null
            engineFps = null
            episodeLoadStartedAtMs = SystemClock.elapsedRealtime()
            episodeStartPositionMs = startPositionMs
        }
        loadGeneration++
        val generation = loadGeneration
        scope.launch {
            // 离线播放：本地文件直放，不协商、不上报、不转码回退
            val localPath = target.localPath
            // 画质：手动档位优先，其次按当前网络默认；源码率超
            // 上限才转码，低于上限仍直连原画不无谓转码
            val mbps = qualityMbps ?: effectiveQualityMbps()
            val transcode = localPath == null && (forceTranscode ||
                QualityLogic.needsTranscode(mbps, targetSource?.bitrate))
            // 转码流走 mpv（DV 内核不支持 HLS 转码，该次无杜比）；
            // 切回原画且是杜比片时换回 DV 内核
            val neededKind = if (transcode) EngineKind.MPV
                else EngineSelector.select(targetSource)
            if (neededKind != engine.kind) {
                engine.release()
                val newEngine = EngineSelector.create(context, neededKind)
                engine = newEngine
                surfaceView?.let { newEngine.attach(it) }
                subtitleView?.setCues(emptyList())
            }
            val eng = engine
            val negotiation = if (localPath != null) null
                else if (!isRetry || transcode)
                api.negotiatePlayback(target.id, targetSource?.id,
                    forceTranscode = transcode,
                    maxBitrateMbps = mbps) else null
            if (generation != loadGeneration) return@launch
            val url = if (localPath != null) {
                localPath
            } else if (transcode) {
                negotiation?.transcodingUrl
            } else {
                api.directStreamUrl(target.id,
                    negotiation?.mediaSourceId ?: targetSource?.id,
                    negotiation?.playSessionId)
            }
            if (url.isNullOrBlank()) {
                PlaybackLog.log("transcode unavailable ${target.id}")
                error = if (mbps > 0 && !forceTranscode)
                    "服务器转码（${QualityLogic.label(mbps)}）不可用，" +
                        "可切回原画或点重试"
                else "直连失败，服务器转码也不可用，可点重试"
                buffering = false
                return@launch
            }
            transcodingItemId = if (transcode) target.id else null
            if (!isRetry) {
                PlaybackLog.start(context, eng.kind, url)
                PlaybackLog.log("play ${target.id} mode=" +
                    (if (transcode) "transcode" else "direct") +
                    " negotiation=" +
                    if (negotiation != null) "ok" else "fallback-no-session")
            } else PlaybackLog.log("retry ${target.id} mode=" +
                if (transcode) "transcode" else "direct")
            error = null; buffering = true
            // 整季记住的字幕选择：本地文件按条目、其余按整季（电影按条目）
            val itemKey = SubtitleChoiceLogic.memoryKey(null, null, target.id)
            val seasonKey = SubtitleChoiceLogic.memoryKey(
                target.seriesId, target.parentIndexNumber, target.id)
            val remembered = playerSettings.subtitleChoice(itemKey)
                ?.takeIf { it is SubtitleChoice.LocalFile }
                ?: playerSettings.subtitleChoice(seasonKey)
            var rememberedExternal: ExternalSubtitle? = null
            when (remembered) {
                is SubtitleChoice.ServerExternal -> {
                    val stream = SubtitleChoiceLogic.matchServerExternal(
                        targetSource?.subtitleStreams ?: emptyList(),
                        remembered.language)
                    val url = stream?.let {
                        api.externalSubtitleUrl(target.id,
                            negotiation?.mediaSourceId ?: targetSource?.id, it)
                    }
                    if (stream != null && url != null) {
                        rememberedExternal = ExternalSubtitle(url,
                            ExternalSubtitleLogic.label(stream), stream.language,
                            ExternalSubtitleLogic.streamFormat(stream.codec))
                    }
                }
                is SubtitleChoice.LocalFile -> {
                    if (File(remembered.path).exists()) {
                        rememberedExternal = ExternalSubtitle(remembered.path,
                            "本地 · ${remembered.name}", null,
                            ExternalSubtitleLogic.localFormat(remembered.name))
                    }
                }
                else -> Unit
            }
            externalLabel = rememberedExternal?.label
            currentExternalSubtitle = rememberedExternal
            currentExternalChoice = remembered
            // 本季手动延迟优先于全局默认（同季字幕源一致整季套用）
            subtitleDelayMs = playerSettings
                .seasonSubtitleDelayMs(seasonKey)
                ?: playerSettings.subtitleDelayMs
            if (eng.kind == EngineKind.DV && rememberedExternal != null) {
                loadExternalCues(rememberedExternal)
            } else if (eng.kind != EngineKind.DV) {
                externalCues = emptyList()
            }
            positionMs = startPositionMs
            durationMs = target.runTimeTicks?.let { Ticks.ticksToMs(it) } ?: 0
            // 整剧倍速优先；没记过的剧沿用全局上次倍速
            speed = PlayerGestureLogic.normalizeSpeed(
                playerSettings.seriesPlaybackSpeed(target.seriesId)
                    ?: playerSettings.playbackSpeed)
            if (generation != loadGeneration) return@launch
            // 引擎真正加载本集后，轮询位置与结束回调才可信；
            // 此前引擎里是上一集片尾，读了会误判新集播完连跳
            engineLoadedItemId = target.id
            eng.load(PlayRequest(
                url = url,
                headers = if (localPath != null) emptyMap()
                    else api.streamHeaders(),
                title = target.displayTitle,
                startPositionMs = startPositionMs,
                externalSubtitle = rememberedExternal,
                subtitleStyle = subtitleStyle,
                subtitleDelayMs = subtitleDelayMs,
                subtitleOff = remembered == SubtitleChoice.Off,
                audioPassthrough = playerSettings.audioPassthrough,
            ))
            // 整季记忆的外挂字幕同样自动对齐（下载后校正偏移/漂移，
            // 匹配度够才套用；在线字幕在下载完成挂载时对齐）
            if (rememberedExternal != null &&
                playerSettings.subtitleAutoAlign) {
                alignExternalSubtitle(rememberedExternal)
            }
            // 整季记忆在线字幕：自动按本集片名搜最佳匹配下载挂载，
            // 失败静默（不阻断播放，用户可手动再搜）
            if (remembered is SubtitleChoice.Online) {
                scope.launch {
                    val client = OnlineSubtitleClient()
                    val outcome = client.search(
                        OnlineSubtitleLogic.defaultKeyword(target))
                    val best = (outcome as?
                        OnlineSubtitleClient.SearchOutcome.Ok)?.results?.let {
                        OnlineSubtitleLogic.rank(it,
                            target.runTimeTicks?.let { t -> Ticks.ticksToMs(t) },
                            remembered.language).firstOrNull()
                    }
                    val file = best?.let {
                        client.download(it,
                            File(context.filesDir, "subtitles")) { bytes ->
                            api.decodeSubtitleBytes(bytes)
                        }
                    }
                    if (best != null && file != null &&
                        generation == loadGeneration) {
                        applyExternalSubtitle(
                            ExternalSubtitle(file.absolutePath,
                                "在线 · ${best.simpleName}",
                                best.languages.firstOrNull(), best.ext),
                            SubtitleChoice.Online(
                                best.languages.firstOrNull()
                                    ?: remembered.language))
                    }
                }
            }
            // 整季记忆内嵌轨：轨道就绪后按语言选中（轮询几秒，选到即停）
            if (remembered is SubtitleChoice.Internal) {
                scope.launch {
                    repeat(10) {
                        delay(500)
                        if (generation != loadGeneration) return@launch
                        val track = eng.subtitleTracks().firstOrNull {
                            remembered.language == null ||
                                it.language.equals(remembered.language, true)
                        }
                        if (track != null) {
                            if (!track.selected) eng.selectSubtitleTrack(track.id)
                            return@launch
                        }
                    }
                }
            }
            // 整剧音轨记忆：轨道就绪后按语言/编码/声道匹配；
            // 用户已手动选过本集音轨时不覆盖
            val rememberedAudio =
                playerSettings.seriesAudioChoice(target.seriesId)
            if (rememberedAudio != null && manualAudioItemId != target.id) {
                scope.launch {
                    repeat(12) {
                        delay(500)
                        if (generation != loadGeneration ||
                            manualAudioItemId == target.id) return@launch
                        val tracks = eng.audioTracks()
                        if (tracks.isNotEmpty()) {
                            val pick = PlaybackPreferenceLogic.pickAudioIndex(
                                rememberedAudio,
                                tracks.map {
                                    AudioTrackCandidate(
                                        it.language, it.codec, it.channels)
                                })
                            if (pick >= 0 && !tracks[pick].selected) {
                                eng.selectAudioTrack(tracks[pick].id)
                                PlaybackLog.log(
                                    "series audio preference applied index=$pick")
                            }
                            return@launch
                        }
                    }
                }
            }
            eng.setSpeed(speed)
            if (localPath == null && (!isRetry || transcode || reporter == null)) {
                if (transcode && isRetry) {
                    reporter?.stopForTranscodeFallback(startPositionMs)
                }
                val r = PlaybackReporter(api, target.id,
                    negotiation?.mediaSourceId ?: targetSource?.id, scope,
                    negotiation?.playSessionId,
                    playMethod = if (transcode) "Transcode"
                    else "DirectPlay",
                    context = context,
                    accountKey = api.accountKey,
                    retryCount = playerSettings.progressRetryCount)
                reporter = r
                r.start(eng)
            }
        }
    }

    /**
     * 切到另一集（连播/选集共用），不退出播放页：
     * 上一集停止上报（接近片尾自动标已看），版本沿用同名版本，
     * DV/mpv 内核不同时换引擎并把现有画面重新挂上。
     */
    fun switchToEpisode(next: MediaItem,
                        markCurrentFinished: Boolean = false) {
        if (next.id == currentItem.id) return
        val nextSource = SeriesLogic.pickEpisodeSource(next, currentSource?.name)
        // 从下一集卡立即播放：本集按播完上报标已看（片尾段可能
        // 还剩 >30 秒且未到 90%，普通 stop 不会标）
        if (markCurrentFinished) {
            val dur = maxOf(durationMs, lastKnownDurationMs)
            reporter?.stopAt(dur, dur)
        } else reporter?.stop(engine)
        reporter = null
        nextPrompt = null; nextPromptPreEnd = false
        seekPreviewMs = null; seekPreviewDeltaMs = null
        episodeDialog = false; chapterDialog = false; trackDialog = null
        endedItemId = null; error = null
        manualAudioItemId = null
        transcodingItemId = null; transcodeFallbackItemId = null
        val neededKind = EngineSelector.select(nextSource)
        if (neededKind != engine.kind) {
            engine.release()
            val newEngine = EngineSelector.create(context, neededKind)
            engine = newEngine
            surfaceView?.let { newEngine.attach(it) }
            subtitleView?.setCues(emptyList())
        }
        currentItem = next; currentSource = nextSource
        aspectOf(nextSource)?.let { videoAspect = it }
        controlsVisible = true; controlsInteraction++
        val startMs = if (next.played) 0
            else Ticks.ticksToMs(next.playbackPositionTicks)
        startPlayback(next, nextSource, startMs)
    }

    /**
     * 一集播完：先以结束位置停止上报/标已看；自动连播开且有下一集时
     * 弹「下一集」卡片倒计时（跨季），否则正常退出（最后一集/电影/关连播）。
     */
    /** 用户手动播放/暂停（遥控器/按钮/画中画共用）：记 userPaused，
     *  集尾兜底据此区分用户暂停与 EOF 暂停。 */
    fun togglePlayPause() {
        if (playing) { userPaused = true; engine.pause() }
        else { userPaused = false; engine.play() }
    }

    fun handleEnded(rawPos: Long, rawDur: Long) {
        if (endedItemId == currentItem.id) return
        // 防连跳：引擎还没加载当前集时来的结束信号是上一集残留
        // EOF；起播保护期内峰值未到片尾的结束信号同理忽略，
        // 不当播完也不弹提前结束（见 EndedLogic.isGuardedEnded）
        if (engineLoadedItemId != currentItem.id) {
            PlaybackLog.log("ended ignored stale-engine " +
                "loaded=$engineLoadedItemId current=${currentItem.id}")
            return
        }
        val elapsedSinceLoad =
            SystemClock.elapsedRealtime() - episodeLoadStartedAtMs
        if (EndedLogic.isGuardedEnded(elapsedSinceLoad, peakPositionMs,
                maxOf(durationMs, lastKnownDurationMs))) {
            PlaybackLog.log("ended ignored start-guard " +
                "elapsed=$elapsedSinceLoad peak=$peakPositionMs " +
                "dur=${maxOf(durationMs, lastKnownDurationMs)}")
            return
        }
        // 引擎结束回调时位置可能已归零（mpv EOF）或时长不可用，
        // 且轮询可能已把 positionMs 冲成 0：用本集峰值位置与最后
        // 已知时长兜底，避免误判「提前结束」把连播拦下（见 EndedLogic）。
        val decision = EndedLogic.decide(rawPos, positionMs,
            peakPositionMs, rawDur,
            maxOf(durationMs, lastKnownDurationMs))
        val pos: Long; val dur: Long
        when (decision) {
            is EndedLogic.Decision.TooEarly -> {
                pos = decision.posMs; dur = decision.durMs
                PlaybackLog.log("ended too-early pos=$pos dur=$dur " +
                    "peak=$peakPositionMs")
                // 远未播完就结束：不当作播完退出，提示重试
                error = "播放提前结束（${Ticks.formatMs(pos)} / ${Ticks.formatMs(dur)}），可点重试"
                return
            }
            is EndedLogic.Decision.Finished -> {
                pos = decision.posMs; dur = decision.durMs
            }
        }
        endedItemId = currentItem.id
        reporter?.stopAt(pos, dur); reporter = null
        val finished = currentItem
        // 片尾提前卡已在显示：播完直接切集，不再二次弹卡倒计时；
        // 用户取消过提前卡：看完片尾正常退出，不再自动连播
        val promptNext = nextPrompt
        if (nextDismissedItemId == finished.id) {
            nextPrompt = null; nextPromptPreEnd = false
            onBack(); return
        }
        if (nextPromptPreEnd && promptNext != null && userPaused) {
            // 手动暂停在片尾：留在卡片上等用户选择，不抢播
            return
        }
        if (nextPromptPreEnd && promptNext != null) {
            PlaybackLog.log("ended switch from pre-end card " +
                "next=${promptNext.id}")
            switchToEpisode(promptNext, markCurrentFinished = true)
            return
        }
        // 播完行为现读设置（配置同步可能在播放期间改过），不用进页快照：
        // Stop=播完停止，Direct=直接切下一集，Countdown=倒计时卡连播
        val endBehavior = playerSettings.endBehavior
        val autoNext = endBehavior != "Stop"
        PlaybackLog.log("ended finished pos=$pos dur=$dur " +
            "autoNext=$autoNext type=${finished.type} " +
            "series=${finished.seriesId}")
        if (!autoNext || finished.type != "Episode" ||
            finished.seriesId.isNullOrBlank()) {
            onBack(); return
        }
        scope.launch {
            var eps = ensureEpisodes(finished.seriesId)
            if (eps.isEmpty()) {
                // 集列表拉取失败不直接退出：等一会儿重试一次，
                // 否则一次网络抖动就断连播且无任何提示
                delay(800)
                eps = ensureEpisodes(finished.seriesId)
            }
            if (currentItem.id != finished.id) return@launch
            val next = SeriesLogic.nextEpisode(eps, finished)
            PlaybackLog.log("ended next=${next?.id} eps=${eps.size}")
            when {
                next == null -> onBack()
                endBehavior == "Direct" ->
                    switchToEpisode(next, markCurrentFinished = true)
                else -> {
                    controlsVisible = false
                    nextCountdown = playerSettings.countdownSeconds
                    nextPromptPreEnd = false
                    nextPrompt = next
                }
            }
        }
    }

    // 跳过片头片尾数据：切集时拉服务器片段，章节缺失时补拉详情；
    // 按季手动秒数随当前集刷新。失败不阻断播放，判定自动回退手动秒数
    LaunchedEffect(currentItem.id) {
        serverSegments = emptyList()
        itemChapters = currentItem.chapters
        trickplayInfos = currentItem.trickplay
        seasonIntroSec = playerSettings.seasonIntroSec(
            currentItem.seriesId, currentItem.parentIndexNumber)
        seasonOutroSec = playerSettings.seasonOutroSec(
            currentItem.seriesId, currentItem.parentIndexNumber)
        val targetId = currentItem.id
        if (skipEnabled) {
            val segs = runCatching { api.mediaSegments(targetId) }
                .getOrDefault(emptyList())
            if (currentItem.id == targetId) serverSegments = segs
        }
        // 章节图（跳过/降级预览）与 Trickplay 档位缺失时补拉详情；
        // 与跳过开关无关，关跳过也要有拖动预览。本地文件不拉。
        if (currentItem.localPath == null &&
            (itemChapters.isEmpty() ||
                (api.isJellyfin && trickplayInfos.isEmpty()))) {
            val detail = runCatching { api.itemDetail(targetId) }.getOrNull()
            if (detail != null && currentItem.id == targetId) {
                if (detail.chapters.isNotEmpty())
                    itemChapters = detail.chapters
                if (detail.trickplay.isNotEmpty())
                    trickplayInfos = detail.trickplay
            }
        }
    }
    // 拖动预览自动消失：每次拖动/连按刷新序号，停手 2.5 秒后收起
    LaunchedEffect(seekPreviewSeq) {
        if (seekPreviewSeq == 0) return@LaunchedEffect
        val seq = seekPreviewSeq
        delay(2_500)
        if (seekPreviewSeq == seq) {
            seekPreviewMs = null
            seekPreviewDeltaMs = null
        }
    }
    val skipSegments = remember(serverSegments, itemChapters, durationMs,
        currentItem.type, seasonIntroSec, seasonOutroSec) {
        if (!skipEnabled) emptyList() else SkipLogic.resolve(
            segments = serverSegments,
            chapters = itemChapters,
            durationMs = durationMs,
            isEpisode = currentItem.type == "Episode",
            seasonIntroSec = seasonIntroSec,
            seasonOutroSec = seasonOutroSec,
            globalIntroSec = manualIntroSec,
            globalOutroSec = manualOutroSec,
        )
    }
    val nextEpisodeForCard =
        if (currentItem.type == "Episode" && episodes.isNotEmpty())
            SeriesLogic.nextEpisode(episodes, currentItem) else null
    val activeSkipRaw = if (error == null && nextPrompt == null && !locked &&
        !isInPip)
        SkipLogic.activeAt(skipSegments, positionMs) else null
    // 片尾段将出下一集卡时不显示「跳过片尾」按钮，避免与卡片抢
    // 焦点/重复触发；用户取消卡片后按钮恢复，可手动跳过片尾
    val activeSkip = if (activeSkipRaw?.kind == "outro" &&
        nextDismissedItemId != currentItem.id &&
        NextUpLogic.outroSkipYieldsToCard(
            isEpisode = currentItem.type == "Episode",
            autoPlayNext = playerSettings.autoPlayNext,
            hasNext = nextEpisodeForCard != null,
            dismissed = false))
        null else activeSkipRaw
    // 自动跳过片头/片尾：进入标记时段且正在播放就自动跳（此前只有
    // 跳过按钮、从不自动跳，真机反馈标记后不能自动跳过）。
    // 每集每种只自动跳一次，用户手动倒回片头不会被再次拽走；
    // 片尾自动跳直接走播完流程（自动连播下一集/退出），
    // 不依赖引擎结束回调。按钮保留作兜底（暂停时不自动跳）。
    var autoSkipped by remember(currentItem.id) {
        mutableStateOf<Set<String>>(emptySet())
    }
    // 本集刚手动标记的种类不立即自动跳（记片尾时正站在片尾起点，
    // 立即跳走会让标记动作本身把人送走）；下一集起正常自动跳。
    var justMarked by remember(currentItem.id) {
        mutableStateOf<Set<String>>(emptySet())
    }
    LaunchedEffect(activeSkip?.kind, activeSkip?.startMs, playing,
        currentItem.id) {
        val skip = activeSkip ?: return@LaunchedEffect
        if (!playing || skip.kind in autoSkipped ||
            skip.kind in justMarked) return@LaunchedEffect
        autoSkipped = autoSkipped + skip.kind
        if (skip.kind == "outro") {
            // 集列表还没拉到时先补拉再决定：有下一集且连播开时
            // 片尾改为出下一集卡倒计时，不直接跳走；用户取消过
            // 卡片同样不自动跳（他要看片尾）。无下一集/关连播
            // 保持原自动跳片尾。提前卡触发见下方 effect。
            if (currentItem.type == "Episode" &&
                playerSettings.autoPlayNext && episodes.isEmpty()) {
                ensureEpisodes(currentItem.seriesId)
            }
            val hasNext = SeriesLogic.nextEpisode(
                episodes, currentItem) != null
            if (NextUpLogic.outroSkipYieldsToCard(
                    isEpisode = currentItem.type == "Episode",
                    autoPlayNext = playerSettings.autoPlayNext,
                    hasNext = hasNext,
                    dismissed = nextDismissedItemId == currentItem.id)) {
                PlaybackLog.log("outro yields to next-up card " +
                    "hasNext=$hasNext")
                return@LaunchedEffect
            }
        }
        PlaybackLog.log("auto skip ${skip.kind} " +
            "${skip.startMs}->${skip.endMs} pos=$positionMs")
        gestureHint = if (skip.kind == "intro") "已自动跳过片头"
            else "已自动跳过片尾"
        if (skip.kind == "outro") {
            val dur = maxOf(durationMs, lastKnownDurationMs)
            handleEnded(dur, dur)
        } else {
            engine.seekTo(skip.endMs)
            positionMs = skip.endMs
        }
    }
    // 片尾下一集卡提前展示：进片尾段（或最后 20 秒）出卡，倒计时
    // =剩余播放时间（按倍速），播完 handleEnded 直接切集；手动
    // 暂停不弹卡，倒回正片收起（不算取消），取消后本集不再弹。
    LaunchedEffect(positionMs, durationMs, playing, userPaused,
        episodes, currentItem.id, skipSegments, nextPrompt) {
        val outroStart = skipSegments
            .firstOrNull { it.kind == "outro" }?.startMs
        if (nextPrompt != null && nextPromptPreEnd) {
            if (NextUpLogic.shouldHidePreEnd(
                    positionMs, durationMs, outroStart)) {
                nextPrompt = null; nextPromptPreEnd = false
            }
            return@LaunchedEffect
        }
        if (nextPrompt != null) return@LaunchedEffect
        val nextEp = nextEpisodeForCard
        if (NextUpLogic.shouldShowPreEnd(
                isEpisode = currentItem.type == "Episode",
                autoPlayNext = playerSettings.autoPlayNext,
                hasNext = nextEp != null,
                hasStartedPlaying = hasStartedPlaying,
                playing = playing,
                userPaused = userPaused,
                dismissed = nextDismissedItemId == currentItem.id ||
                    "outro" in justMarked,
                alreadyEnded = endedItemId == currentItem.id,
                positionMs = positionMs,
                durationMs = durationMs,
                outroStartMs = outroStart) && nextEp != null) {
            PlaybackLog.log("next-up pre-end card next=${nextEp.id} " +
                "pos=$positionMs dur=$durationMs outro=$outroStart")
            controlsVisible = false
            nextPromptPreEnd = true
            nextPrompt = nextEp
        } else if (episodes.isEmpty() &&
            currentItem.type == "Episode" &&
            playerSettings.autoPlayNext &&
            nextFetchAttemptedItemId != currentItem.id &&
            NextUpLogic.triggerAtMs(durationMs, outroStart)
                ?.let { positionMs >= it } == true) {
            // 进片尾窗口但集列表还没拉到/拉取失败过：补拉一次，
            // 拉到后本 effect 因 episodes 变化重新判定出卡
            nextFetchAttemptedItemId = currentItem.id
            scope.launch { ensureEpisodes(currentItem.seriesId) }
        }
    }
    // 集尾兜底检测：结束回调没来时（mpv keep-open 旧行为、DV 结束
    // 位置异常）轮询到片尾就走播完流程。不要求当下正在播放——
    // EOF 时引擎先暂停、playing 已变 false，旧条件（playing 且最后
    // 1 秒）因此永远漏触发；只排除用户手动暂停在片尾的情况。
    // handleEnded 有 endedItemId 防重入。
    LaunchedEffect(positionMs, durationMs, playing, userPaused,
        hasStartedPlaying, currentItem.id, pollTick) {
        if (EndedLogic.shouldTriggerTail(
                isEpisode = currentItem.type == "Episode",
                hasStartedPlaying = hasStartedPlaying,
                positionMs = positionMs,
                durationMs = maxOf(durationMs, lastKnownDurationMs),
                userPaused = userPaused,
                alreadyEnded = endedItemId == currentItem.id,
                elapsedSinceLoadMs = SystemClock.elapsedRealtime() -
                    episodeLoadStartedAtMs,
                startPositionMs = episodeStartPositionMs)) {
            PlaybackLog.log("tail trigger pos=$positionMs " +
                "dur=$durationMs playing=$playing")
            handleEnded(positionMs,
                maxOf(durationMs, lastKnownDurationMs))
        }
    }
    // TV：跳过按钮出现时焦点落上去（确认键即跳），消失后交还根节点/控制栏
    LaunchedEffect(activeSkip?.kind, isTv) {
        if (!isTv) return@LaunchedEffect
        delay(50)
        if (activeSkip != null) runCatching { skipButtonFocus.requestFocus() }
        else if (!controlsVisible) runCatching { rootFocus.requestFocus() }
    }
    // 缓冲时轮询下载速度（双内核），缓冲结束自动隐藏
    LaunchedEffect(buffering) {
        if (buffering) {
            bufferingSinceMs = System.currentTimeMillis()
            while (true) {
                downloadSpeedBps = runCatching {
                    engine.downloadSpeedBps()
                }.getOrDefault(0)
                delay(500)
            }
        } else {
            downloadSpeedBps = 0
            hasStartedPlaying = true
        }
    }

    // 手势/记录提示自动消失
    LaunchedEffect(gestureHint) {
        if (gestureHint != null) {
            delay(1600)
            gestureHint = null
        }
    }

    // A9 帧率匹配：元数据帧率优先、引擎报告兜底；挑同分辨率
    // 整数倍刷新率模式切换（当前已匹配/无合适模式不切，不黑屏），
    // 同时给 Surface 标固定源帧率（API 30+，系统据此选刷新率）。
    // 全程 runCatching：设备不支持只记日志，绝不崩/黑屏卡死。
    val metadataFps = currentSource?.videoStream?.frameRate
    val effectiveFps = metadataFps?.takeIf {
        FrameRateLogic.isUsableFps(it) } ?: engineFps
    LaunchedEffect(matchFrameRate, effectiveFps, surfaceView) {
        if (!matchFrameRate || effectiveFps == null) return@LaunchedEffect
        val fps = effectiveFps
        runCatching {
            val window = activity?.window ?: return@runCatching
            @Suppress("DEPRECATION")
            val display = if (android.os.Build.VERSION.SDK_INT >= 30) {
                activity.display
            } else {
                @Suppress("DEPRECATION") window.windowManager.defaultDisplay
            } ?: return@runCatching
            fun option(m: android.view.Display.Mode) =
                FrameRateLogic.ModeOption(m.modeId, m.physicalWidth,
                    m.physicalHeight, m.refreshRate)
            val current = option(display.mode)
            val pick = FrameRateLogic.pickMode(fps,
                display.supportedModes.map(::option), current)
            if (pick != null && pick.modeId != appliedModeId) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = pick.modeId
                    preferredRefreshRate = pick.refreshRate
                }
                appliedModeId = pick.modeId
                PlaybackLog.log("frame rate match fps=" +
                    FrameRateLogic.formatFps(fps) + " " +
                    "${current.refreshRate}Hz -> ${pick.refreshRate}Hz " +
                    "mode=${pick.modeId}")
            } else {
                PlaybackLog.log("frame rate keep fps=" +
                    FrameRateLogic.formatFps(fps) + " current=" +
                    "${current.refreshRate}Hz modes=" +
                    display.supportedModes.joinToString(",") {
                        it.refreshRate.toString() })
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                surfaceView?.holder?.surface?.takeIf { it.isValid }
                    ?.setFrameRate(fps,
                        android.view.Surface
                            .FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            }
        }.onFailure {
            PlaybackLog.log("frame rate match failed: ${it.message}")
        }
    }

    // 方向：自动模式跟随视频（竖屏视频竖屏播、横屏/方形横屏播，
    // 传感器版可翻转 180 度）；手动横屏/竖屏锁定不再跟随。
    // 180 度）；TV 不干预。宽高比变化（引擎校正/尺寸变化）时跟随调整，
    // 目标方向没变就不重复设置，避免无谓的配置变更。
    LaunchedEffect(videoAspect, isTv, orientationMode) {
        val target = when (PlayerOrientationLogic.decide(
            orientationMode, isTv, videoAspect.takeIf { it > 0f })) {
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

    // 亮度：只改本窗口亮度（不改系统设置），退出播放恢复跟随系统
    fun currentBrightness(): Float {
        val attr = activity?.window?.attributes?.screenBrightness ?: -1f
        if (attr in 0f..1f) return attr
        val system = runCatching {
            Settings.System.getInt(context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return (system / 255f).coerceIn(0.01f, 1f)
    }
    fun applyBrightness(fraction: Float) {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply {
            screenBrightness = fraction.coerceIn(0.01f, 1f)
        }
    }
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    fun currentVolumeFraction(): Float {
        val am = audioManager ?: return 0f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) return 0f
        return am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }
    fun applyVolume(fraction: Float) {
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        am.setStreamVolume(AudioManager.STREAM_MUSIC,
            (fraction.coerceIn(0f, 1f) * max).toInt(), 0)
    }

    // 画中画：远程操作（播放/暂停、±10 秒）经广播回调到引擎；
    // 参数随播放状态更新，小窗按钮图标跟随播放/暂停
    fun pipParams(): PictureInPictureParams {
        val (num, den) = PipLogic.aspectRational(
            videoAspect.takeIf { it > 0f })
        fun action(code: Int, title: String, iconRes: Int): RemoteAction {
            val intent = Intent(PIP_ACTION).setPackage(context.packageName)
                .putExtra(PIP_EXTRA, code)
            val pending = PendingIntent.getBroadcast(
                context, code, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE)
            return RemoteAction(
                Icon.createWithResource(context, iconRes), title, title,
                pending)
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(Rational(num, den))
            .setActions(listOf(
                action(PIP_REWIND, "后退10秒",
                    android.R.drawable.ic_media_rew),
                action(PIP_TOGGLE, if (playing) "暂停" else "播放",
                    if (playing) android.R.drawable.ic_media_pause
                    else android.R.drawable.ic_media_play),
                action(PIP_FORWARD, "快进10秒",
                    android.R.drawable.ic_media_ff),
            ))
            .build()
    }
    fun enterPip() {
        if (isTv) return
        runCatching { activity?.enterPictureInPictureMode(pipParams()) }
            .onFailure { PlaybackLog.log("pip enter failed: ${it.message}") }
    }
    // 播放状态变化时刷新 PiP 参数（按钮图标/宽高比）
    LaunchedEffect(playing, isInPip, videoAspect) {
        if (isInPip) runCatching {
            activity?.setPictureInPictureParams(pipParams())
        }
    }
    DisposableEffect(Unit) {
        PipBridge.shouldAutoEnter = {
            PipLogic.shouldAutoEnter(isTv, playing, locked)
        }
        PipBridge.enterPip = { enterPip() }
        PipBridge.onPipModeChanged = { inPip ->
            isInPip = inPip
            if (inPip) controlsVisible = false
            PlaybackLog.log("pip mode=$inPip")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.getIntExtra(PIP_EXTRA, 0)) {
                    PIP_TOGGLE ->
                        togglePlayPause()
                    PIP_REWIND -> engine.seekTo(positionMs - 10_000)
                    PIP_FORWARD -> engine.seekTo(positionMs + 10_000)
                }
            }
        }
        runCatching {
            context.registerReceiver(receiver, IntentFilter(PIP_ACTION),
                Context.RECEIVER_NOT_EXPORTED)
        }
        onDispose {
            PipBridge.reset()
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    // shouldAutoEnter 读的是注册时捕获的状态，播放/锁屏变化时刷新
    SideEffect {
        PipBridge.shouldAutoEnter = {
            PipLogic.shouldAutoEnter(isTv, playing, locked)
        }
        PipBridge.enterPip = { enterPip() }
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
        onDispose {
            playerDisposed = true
            PlaybackLog.log("player dispose")
            if (!isTv && prevOrientation != null)
                activity?.requestedOrientation = prevOrientation
            controller?.show(WindowInsetsCompat.Type.systemBars())
            // 亮度恢复跟随系统（-1 = 系统默认）
            activity?.window?.let { window ->
                window.attributes = window.attributes.apply {
                    screenBrightness =
                        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
            // A9：退出恢复默认刷新率（模式/偏好/Surface 帧率全清）
            runCatching {
                activity?.window?.let { window ->
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = 0
                        preferredRefreshRate = 0f
                    }
                }
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    surfaceView?.holder?.surface
                        ?.takeIf { it.isValid }?.setFrameRate(0f,
                            android.view.Surface
                                .FRAME_RATE_COMPATIBILITY_DEFAULT)
                }
            }
            reporter?.stop(engine)
            engine.release()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    // 引擎回调每次重组重新绑定：切集可能换引擎（DV/mpv），回调里读到的
    // currentItem/episodes 等状态也始终是最新值。回调可能来自 mpv 事件
    // 线程，统一切回主线程再动界面/导航。
    SideEffect {
        val eng = engine
        eng.onStateChanged = { p, b -> mainHandler.post { playing = p; buffering = b } }
        eng.onVideoFrameRate = { fps ->
            mainHandler.post {
                if (FrameRateLogic.isUsableFps(fps) && engineFps != fps) {
                    engineFps = fps
                    PlaybackLog.log("engine fps=" +
                        FrameRateLogic.formatFps(fps))
                }
            }
        }
        eng.onVideoSize = { w, h, par, rot ->
            mainHandler.post {
                // 实际尺寸校正预判：宽高比与方向都跟随（双内核都回调，
                // mpv 报的是含旋转的显示尺寸 dwidth/dheight）
                PlayerOrientationLogic.displayAspect(w, h, rot, par)
                    ?.let { videoAspect = it }
            }
        }
        eng.onEnded = {
            mainHandler.post {
                val pos = eng.positionMs(); val dur = eng.durationMs()
                PlaybackLog.log("ended pos=$pos dur=$dur")
                if (eng === engine) handleEnded(pos, dur)
            }
        }
        eng.onError = { msg ->
            mainHandler.post {
                if (eng !== engine || playerDisposed) return@post
                // 直连失败自动转码回退一次：从当前进度续播；
                // DV 内核不支持 HLS 转码流，切 mpv（该次无杜比效果）
                if (currentItem.localPath == null &&
                    transcodingItemId != currentItem.id &&
                    transcodeFallbackItemId != currentItem.id) {
                    transcodeFallbackItemId = currentItem.id
                    val pos = eng.positionMs().takeIf { it > 0 }
                        ?: positionMs
                    PlaybackLog.log(
                        "direct failed, transcode fallback pos=$pos: $msg")
                    error = null; buffering = true
                    gestureHint = "直连失败，正在切换服务器转码…"
                    if (engine.kind != EngineKind.MPV) {
                        reporter?.stopForTranscodeFallback(pos); reporter = null
                        engine.release()
                        val newEngine = EngineSelector.create(
                            context, EngineKind.MPV)
                        engine = newEngine
                        surfaceView?.let { newEngine.attach(it) }
                        subtitleView?.setCues(emptyList())
                    }
                    startPlayback(currentItem, currentSource, pos,
                        isRetry = true, forceTranscode = true)
                } else {
                    PlaybackLog.log("error shown: $msg")
                    error = msg; buffering = false
                }
            }
        }
        eng.onSubtitleCues = { cues ->
            // DV 内嵌字幕延迟：正延迟（晚出）延后投递；提前方向受
            // Media3 cue 到达时机限制无法预知，外挂字幕叠加层双向可调
            val delay = subtitleDelayMs
            if (delay > 0) {
                mainHandler.postDelayed({ subtitleView?.setCues(cues) }, delay)
            } else {
                mainHandler.post { subtitleView?.setCues(cues) }
            }
        }
    }
    LaunchedEffect(Unit) {
        // 控制栏显示时焦点在按钮区，不抢回根节点
        if (!controlsVisible) runCatching { rootFocus.requestFocus() }
        startPlayback(currentItem, currentSource,
            Ticks.ticksToMs(currentItem.playbackPositionTicks))
        // 剧集后台拉全季集列表，供播完连播与选集面板用（不阻断播放）
        if (currentItem.type == "Episode") {
            scope.launch { ensureEpisodes(currentItem.seriesId) }
        }
        while (true) {
            // 引擎未加载当前集（切集协商中）时不读位置：引擎里是
            // 上一集片尾，读了会污染新集位置/峰值误判播完连跳
            if (engineLoadedItemId == currentItem.id) {
                val pos = engine.positionMs()
                val dur = engine.durationMs()
                positionMs = pos
                durationMs = dur
                // 峰值/最后已知时长只增不减：播完后引擎归零不冲掉，
                // 结束判定靠它兜底（见 EndedLogic）
                if (endedItemId != currentItem.id) {
                    peakPositionMs =
                        EndedLogic.updatedPeak(peakPositionMs, pos)
                    if (dur > 0) lastKnownDurationMs =
                        maxOf(lastKnownDurationMs, dur)
                    if (playing && pos > 0) hasStartedPlaying = true
                }
            }
            pollTick++
            delay(500)
        }
    }
    LaunchedEffect(retryCount) {
        if (retryCount > 0) {
            endedItemId = null
            startPlayback(currentItem, currentSource, positionMs,
                isRetry = true,
                forceTranscode = transcodingItemId == currentItem.id)
        }
    }
    // 「下一集」卡片：TV 焦点落在「立即播放」。播完后兜底卡走
    // 10 秒倒计时切集；片尾提前卡倒计时由剩余播放时间驱动，
    // 播完 handleEnded 直接切集，这里不另起计时（不重复触发），
    // 手动暂停时位置冻结、倒计时自然停住。
    LaunchedEffect(nextPrompt, nextPromptPreEnd) {
        val next = nextPrompt ?: return@LaunchedEffect
        if (isTv) {
            delay(50)
            runCatching { nextPlayButtonFocus.requestFocus() }
        }
        if (nextPromptPreEnd) return@LaunchedEffect
        while (nextCountdown > 0) {
            delay(1000)
            if (nextPrompt?.id != next.id) return@LaunchedEffect
            nextCountdown--
        }
        if (nextPrompt?.id == next.id) switchToEpisode(next)
    }
    // 无操作 5 秒自动隐藏控制栏；按键/点击都会重置倒计时，
    // 对话框打开期间不隐藏（选完轨道回来控制栏还在）
    LaunchedEffect(controlsVisible, playing, controlsInteraction, trackDialog,
                   episodeDialog, chapterDialog, nextPrompt) {
        if (PlayerRemoteLogic.shouldAutoHide(
                controlsVisible, playing,
                trackDialog != null || episodeDialog || chapterDialog || nextPrompt != null)) {
            delay(5000)
            controlsVisible = false
        }
    }
    // 焦点进出按钮区：遥控器呼出控制栏时聚焦播放/暂停按钮，
    // 控制栏隐藏后焦点交还根节点（左右键恢复快进退）
    LaunchedEffect(controlsVisible, focusButtonsOnShow, error, nextPrompt) {
        when {
            controlsVisible && focusButtonsOnShow -> {
                runCatching { playButtonFocus.requestFocus() }
                focusButtonsOnShow = false
            }
            // 下一集卡片显示时焦点在卡片按钮上，不抢回根节点
            !controlsVisible && error == null && nextPrompt == null ->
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
    // 选集面板关闭后，焦点回到「选集」按钮
    LaunchedEffect(episodeDialog) {
        if (!episodeDialog && episodeDialogOpened) {
            episodeDialogOpened = false
            controlsInteraction++
            delay(50)
            runCatching { episodeButtonFocus.requestFocus() }
        }
    }
    // 章节面板关闭后焦点回「章节」按钮（与音轨/选集一致，A1）
    var chapterDialogOpened by remember { mutableStateOf(false) }
    LaunchedEffect(chapterDialog) {
        if (chapterDialog) chapterDialogOpened = true
        else if (chapterDialogOpened) {
            chapterDialogOpened = false
            controlsInteraction++
            delay(50)
            runCatching { chapterButtonFocus.requestFocus() }
        }
    }
    // 播放失败时 TV 焦点落到「重试」，遥控器可直接确认
    LaunchedEffect(error) {
        if (error != null && isTv) {
            delay(50)
            runCatching { retryButtonFocus.requestFocus() }
        }
    }
    // DV 内嵌字幕样式跟随设置：字号/颜色/背景/位置即时生效
    LaunchedEffect(controlsVisible, subtitleView, subtitleStyle) {
        val view = subtitleView ?: return@LaunchedEffect
        val style = SubtitleStyleLogic.normalize(subtitleStyle)
        view.setStyle(CaptionStyleCompat(
            SubtitleStyleLogic.colorValues[style.colorIndex],
            android.graphics.Color.argb(
                SubtitleStyleLogic.backgroundAlphas[style.backgroundIndex],
                0, 0, 0),
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            android.graphics.Color.BLACK,
            null,
        ))
        view.setApplyEmbeddedStyles(false)
        view.setApplyEmbeddedFontSizes(false)
        view.setFractionalTextSize(
            (if (isTv) 0.055f else 0.06f) *
                SubtitleStyleLogic.sizeScales[style.sizeIndex])
        val basePadding = SubtitleStyleLogic
            .bottomPaddingFractions[style.positionIndex]
        view.setBottomPaddingFraction(
            if (controlsVisible) maxOf(basePadding, 0.20f) else basePadding)
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(rootFocus).focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val remoteKey = when (event.key) {
                    Key.DirectionLeft, Key.MediaRewind -> RemoteKey.Left
                    Key.DirectionRight, Key.MediaFastForward -> RemoteKey.Right
                    Key.DirectionUp -> RemoteKey.Up
                    Key.DirectionDown -> RemoteKey.Down
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
                    Key.Spacebar -> RemoteKey.Center
                    Key.MediaPlayPause -> RemoteKey.PlayPause
                    else -> RemoteKey.Other
                }
                // 下一集卡显示时媒体播放/暂停键仍可暂停/继续（倒计时
                // 随位置冻结，不抢播）；方向/确认键交给卡片按钮
                if (nextPrompt != null &&
                    remoteKey == RemoteKey.PlayPause) {
                    togglePlayPause(); return@onPreviewKeyEvent true
                }
                // 长按左右键 / 连点窗口内再按：直接快速跳转，控制栏
                // 显示时也生效（对话框/下一集卡打开时不抢键）
                val dialogOpen = trackDialog != null || episodeDialog ||
                    chapterDialog || nextPrompt != null
                if (!dialogOpen &&
                    (remoteKey == RemoteKey.Left ||
                        remoteKey == RemoteKey.Right)) {
                    val direction = if (remoteKey == RemoteKey.Right) 1 else -1
                    val repeat = event.nativeKeyEvent.repeatCount
                    if (repeat >= 1 || RemoteSeekLogic.inStreakWindow(
                            lastRemoteSeekAtMs,
                            System.currentTimeMillis(),
                            remoteSeekDirection, direction)) {
                        remoteSeek(direction, repeat)
                        return@onPreviewKeyEvent true
                    }
                }
                // 分工判定在 PlayerRemoteLogic：控制栏显示时方向键/确认键
                // 放行给按钮区做焦点移动与触发，根节点不再拦截
                when (PlayerRemoteLogic.decide(
                    controlsVisible,
                    trackDialog != null || episodeDialog || chapterDialog || nextPrompt != null,
                    remoteKey)) {
                    PlayerKeyAction.SeekBack -> {
                        remoteSeek(-1, 0); true
                    }
                    PlayerKeyAction.SeekForward -> {
                        remoteSeek(1, 0); true
                    }
                    PlayerKeyAction.ShowControls -> {
                        showControls(focusButtons = true); true
                    }
                    PlayerKeyAction.TogglePlayAndShow -> {
                        togglePlayPause()
                        showControls(focusButtons = true); true
                    }
                    PlayerKeyAction.TogglePlay -> {
                        togglePlayPause()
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
                // 手机手势（TV 不启用）：单击显隐控制栏；横滑 seek 预览
                // 松手跳转；左半屏上下滑亮度、右半屏音量；长按左慢放
                // 右快放、松手恢复。锁屏后只认单击呼出解锁按钮。
                // 状态用 rememberUpdatedState 读最新值，避免手势中途
                // 因 positionMs 等变化重启检测器。
                detectTapGestures(
                    onTap = {
                        if (pipState.value) {
                            // PiP 小窗点按由系统接管，不呼出控制栏
                        } else if (lockedState.value) {
                            unlockVisible = !unlockVisible
                        } else if (nextPromptState.value == null) {
                            // 下一集卡片显示时点按不呼出控制栏，避免盖住卡片
                            if (controlsVisibleState.value) controlsVisible = false
                            else showControls(focusButtons = false)
                        }
                    },
                    onLongPress = { offset ->
                        if (gesturesActive()) {
                            val rate = PlayerGestureLogic.longPressSpeed(
                                offset.x, size.width.toFloat(), longPressFastSpeed)
                            engine.setSpeed(rate)
                            gestureHint =
                                "${PlayerGestureLogic.formatSpeed(rate)} 长按倍速中"
                        }
                    },
                    onPress = {
                        tryAwaitRelease()
                        // 长按松手恢复原倍速并收起提示
                        if (gestureHint?.contains("长按倍速") == true) {
                            engine.setSpeed(speedState.value)
                            gestureHint = null
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                if (isTv || !gesturesEnabled) return@pointerInput
                val thresholdPx = 18.dp.toPx()
                var kind = GestureKind.None
                var totalDx = 0f
                var totalDy = 0f
                var startX = 0f
                var startPositionMs = 0L
                var startFraction = 0f
                var seekTargetMs = 0L
                var lastDragUptimeMs = 0L
                detectDragGestures(
                    onDragStart = { offset ->
                        kind = GestureKind.None
                        totalDx = 0f; totalDy = 0f; startX = offset.x
                        startPositionMs = positionState.value
                        seekTargetMs = startPositionMs
                        lastDragUptimeMs = 0L
                    },
                    onDragEnd = {
                        if (kind == GestureKind.Seek) {
                            engine.seekTo(seekTargetMs)
                            showControls(focusButtons = false)
                        }
                        kind = GestureKind.None
                        gestureHint = null
                        seekPreviewMs = null
                        seekPreviewDeltaMs = null
                    },
                    onDragCancel = {
                        kind = GestureKind.None
                        gestureHint = null
                        seekPreviewMs = null
                        seekPreviewDeltaMs = null
                    },
                ) { change, dragAmount ->
                    if (!gesturesActive()) return@detectDragGestures
                    change.consume()
                    totalDx += dragAmount.x
                    totalDy += dragAmount.y
                    if (kind == GestureKind.None) {
                        kind = PlayerGestureLogic.classify(
                            totalDx, totalDy, startX,
                            size.width.toFloat(), thresholdPx)
                        startFraction = when (kind) {
                            GestureKind.Brightness -> currentBrightness()
                            GestureKind.Volume -> currentVolumeFraction()
                            else -> 0f
                        }
                    }
                    when (kind) {
                        GestureKind.Seek -> {
                            // 速度感应增量 seek：按本次滑动速度算增益，
                            // 慢滑精细、快滑大跨度（见 PlayerGestureLogic）
                            val nowMs = change.uptimeMillis
                            val dtMs = if (lastDragUptimeMs > 0)
                                (nowMs - lastDragUptimeMs).coerceAtLeast(1)
                                else 16L
                            lastDragUptimeMs = nowMs
                            val velocity = dragAmount.x / dtMs * 1000f
                            seekTargetMs = (seekTargetMs +
                                PlayerGestureLogic.seekDeltaMs(
                                    dragAmount.x, size.width.toFloat(),
                                    durationState.value, velocity))
                                .coerceIn(0L,
                                    durationState.value.coerceAtLeast(0L))
                            // 画面预览浮层显示目标画面+时间+增量，
                            // 不再用纯文字提示（无图时浮层只显时间）
                            showSeekPreview(seekTargetMs,
                                seekTargetMs - startPositionMs)
                        }
                        GestureKind.Brightness -> {
                            val fraction = PlayerGestureLogic.adjustedFraction(
                                startFraction, totalDy, size.height.toFloat())
                            applyBrightness(fraction)
                            gestureHint = "☀ 亮度 ${(fraction * 100).toInt()}%"
                        }
                        GestureKind.Volume -> {
                            val fraction = PlayerGestureLogic.adjustedFraction(
                                startFraction, totalDy, size.height.toFloat())
                            applyVolume(fraction)
                            gestureHint = "🔊 音量 ${(fraction * 100).toInt()}%"
                        }
                        GestureKind.None -> Unit
                    }
                }
            }
    ) {
        // 视频容器占满全屏并居中：按视频宽高比等比 fit，只保留必要的
        // 对称黑边。此前 AspectRatioFrameLayout 作为 AndroidView 根节点时
        // 会把自身测量尺寸缩小并靠左上放置，四周黑边不对称、画面不居中；
        // 改为 Compose 层算好等比尺寸并居中，SurfaceView 填满该区域。
        // 竖屏视频在竖屏下铺满宽度、上下黑边；宽高比未知（0）时全屏。
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // 手动方向与视频比例冲突（竖拍视频被报成横屏等）：旋转画面
            // 90 度并按倒数宽高比 fit，铺满新方向，不再是中间一小条。
            // 布局尺寸先按旋转后视觉宽高算，再把 SurfaceView 宽高互换
            // 并 graphicsLayer 旋转，视觉边界正好落回 fit 区域。
            val rotateVideo = PlayerOrientationLogic.shouldRotateVideo(
                orientationMode, isTv, videoAspect.takeIf { it > 0f })
            val effectiveAspect = PlayerOrientationLogic.effectiveAspect(
                orientationMode, isTv, videoAspect.takeIf { it > 0f })
            val videoModifier = if (effectiveAspect != null) {
                val containerAspect = maxWidth.value / maxHeight.value
                val fitWidth: androidx.compose.ui.unit.Dp
                val fitHeight: androidx.compose.ui.unit.Dp
                if (effectiveAspect > containerAspect) {
                    fitWidth = maxWidth
                    fitHeight = maxWidth / effectiveAspect
                } else {
                    fitHeight = maxHeight
                    fitWidth = maxHeight * effectiveAspect
                }
                if (rotateVideo) {
                    Modifier.width(fitHeight).height(fitWidth)
                        .graphicsLayer {
                            rotationZ = 90f
                        }
                } else {
                    Modifier.width(fitWidth).height(fitHeight)
                }
            } else Modifier.fillMaxSize()
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { surfaceView = it; engine.attach(it) }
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
                onRelease = { if (subtitleView === it) subtitleView = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // DV 外挂字幕叠加层：按播放位置-延迟取当前 cue，样式跟随设置
        if (engineKind == EngineKind.DV && externalCues.isNotEmpty()) {
            val style = SubtitleStyleLogic.normalize(subtitleStyle)
            val text = SubtitleParser.textAt(
                externalCues, positionMs - subtitleDelayMs)
            if (text != null) {
                val bottomPad = when {
                    controlsVisible -> 170.dp
                    style.positionIndex == 2 -> 150.dp
                    style.positionIndex == 1 -> 90.dp
                    else -> 36.dp
                }
                Box(Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = bottomPad, start = 24.dp, end = 24.dp)) {
                    Text(text,
                        color = Color(SubtitleStyleLogic
                            .colorValues[style.colorIndex]),
                        fontSize = ((if (isTv) 28 else 20) *
                            SubtitleStyleLogic.sizeScales[style.sizeIndex]).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha =
                                SubtitleStyleLogic.backgroundAlphas[
                                    style.backgroundIndex] / 255f),
                                RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
        if (buffering && error == null) {
            Column(Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Accent)
                Spacer(Modifier.height(12.dp))
                val bufferingMs = if (bufferingSinceMs > 0)
                    System.currentTimeMillis() - bufferingSinceMs else 0
                Text(
                    PlaybackTuningLogic.bufferingLabel(
                        hasStartedPlaying, bufferingMs),
                    color = Color.White, fontSize = 15.sp)
                PlaybackTuningLogic.formatSpeed(downloadSpeedBps)
                    ?.let { speedLabel ->
                        Spacer(Modifier.height(4.dp))
                        Text("下载速度 $speedLabel", color = Color.LightGray,
                            fontSize = 13.sp)
                    }
            }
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
                    if (playerSettings.externalPlayerFallback &&
                        currentItem.localPath == null) {
                        PlayerControlButton("外部播放器") {
                            // 兜底：把直连地址交给外部播放器（带鉴权头），
                            // 进度不回传服务器，仅作播不了时的退路
                            runCatching {
                                val url = api.directStreamUrl(
                                    currentItem.id, currentSource?.id)
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(url), "video/*")
                                    putExtra("title",
                                        currentItem.displayTitle)
                                    putExtra("headers",
                                        api.streamHeaders().entries
                                            .flatMap { listOf(it.key, it.value) }
                                            .toTypedArray())
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                gestureHint = "没有找到外部播放器"
                            }
                        }
                    }
                    PlayerControlButton("返回") { onBack() }
                }
            }
        }
        if (controlsVisible && error == null && !locked && !isInPip) {
            // 控制层重排（参考主流播放器布局思路，自行实现）：
            // 顶部一排（返回/标题/内核/方向/画中画/锁定）、中央大按钮
            // （快退/播放暂停/快进）、右侧竖排倍速、底部进度条+
            // 音轨/字幕/选集。按钮统一圆形尺寸与半透明底，播放/暂停
            // 同尺寸不再阴影高低不一；竖屏全部可见不用横向滑动。
            // TV 焦点：播放按钮为默认落点，方向键在各区按钮间移动。
            Box(Modifier.fillMaxSize()) {
                // 顶部
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .glassBar(tint = Color.Black,
                        alpha = GlassLogic.PLAYER_BAR_ALPHA,
                        forceDark = true, originalSolid = false)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    PlayerIconButton(Icons.AutoMirrored.Filled.ArrowBack,
                        "返回") { onBack() }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(currentItem.displayTitle, color = Color.White,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (engineKind == EngineKind.DV) "DV 内核"
                            else "mpv 内核", color = Accent, fontSize = 11.sp)
                    }
                    if (currentItem.localPath == null) {
                        // 播放中投屏：带当前进度去投屏页选设备
                        // （此前只有详情页有投屏，播放时找不到）
                        PlayerIconButton(Icons.Filled.Cast, "投屏") {
                            onCast(
                                currentItem.copy(
                                    playbackPositionTicks =
                                        positionMs * 10_000),
                                currentSource)
                            controlsInteraction++
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    PlayerIconButton(Icons.Filled.PhotoCamera, "截图") {
                        controlsInteraction++
                        val title = currentItem.displayTitle
                        val file = File(File(context.cacheDir, "exports")
                            .apply { mkdirs() },
                            ImageExportLogic.fileName(title,
                                System.currentTimeMillis()))
                        engine.captureScreenshot(file) { ok ->
                            if (!ok) {
                                gestureHint = "截图失败（画面未就绪或受保护）"
                            } else {
                                scope.launch {
                                    val uri = saveImageToAlbum(
                                        context, file, file.name)
                                    gestureHint = if (uri != null)
                                        "截图已保存到相册 Pictures/LumePlayer"
                                    else "截图保存失败"
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    if (!isTv) {
                        PlayerIconButton(Icons.Filled.ScreenRotation,
                            "方向·${orientationMode.label}") {
                            orientationMode = orientationMode.next()
                            playerSettings.orientationMode =
                                orientationMode.name
                            gestureHint = when (orientationMode) {
                                OrientationMode.Auto ->
                                    "方向：自动（按视频比例）"
                                OrientationMode.Landscape ->
                                    "方向：锁定横屏"
                                OrientationMode.Portrait ->
                                    "方向：锁定竖屏"
                            }
                            controlsInteraction++
                        }
                        Spacer(Modifier.width(8.dp))
                        PlayerIconButton(
                            Icons.Filled.PictureInPictureAlt, "画中画") {
                            enterPip()
                            controlsInteraction++
                        }
                        Spacer(Modifier.width(8.dp))
                        PlayerIconButton(Icons.Filled.Lock, "锁定") {
                            locked = true
                            unlockVisible = false
                            controlsVisible = false
                        }
                    }
                }
                // 中央：快退 / 播放暂停 / 快进（统一大圆按钮）
                Row(Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    PlayerIconButton(Icons.Filled.Replay10, "后退10秒",
                        size = 64) {
                        val target = (positionMs - 10_000).coerceAtLeast(0)
                        engine.seekTo(target)
                        showSeekPreview(target, -10_000)
                        controlsInteraction++
                    }
                    PlayerIconButton(
                        if (playing) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        if (playing) "暂停" else "播放",
                        size = 76, primary = true,
                        requester = playButtonFocus) {
                        togglePlayPause()
                        controlsInteraction++
                    }
                    PlayerIconButton(Icons.Filled.Forward10, "快进10秒",
                        size = 64) {
                        val target = positionMs + 10_000
                        engine.seekTo(target)
                        showSeekPreview(target, 10_000)
                        controlsInteraction++
                    }
                }
                // 右侧竖排倍速：- / 当前倍速 / +（点倍速循环档位）
                Column(Modifier.align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayerIconButton(Icons.Filled.Remove, "倍速降低") {
                        speed = PlayerGestureLogic.prevSpeed(speed)
                        playerSettings.playbackSpeed = speed
                        playerSettings.setSeriesPlaybackSpeed(
                            currentItem.seriesId, speed)
                        engine.setSpeed(speed)
                        controlsInteraction++
                    }
                    Box(Modifier.size(48.dp)
                        .glassSurface(
                            androidx.compose.foundation.shape.CircleShape,
                            tint = Color.Black,
                            alpha = GlassLogic.PLAYER_BUTTON_ALPHA,
                            shadowDp = 6.dp, forceDark = true,
                            originalSolid = false)
                        .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape) {
                            speed = PlayerGestureLogic.nextSpeed(speed)
                            playerSettings.playbackSpeed = speed
                            playerSettings.setSeriesPlaybackSpeed(
                                currentItem.seriesId, speed)
                            engine.setSpeed(speed)
                            controlsInteraction++
                        },
                        contentAlignment = Alignment.Center) {
                        Text(PlayerGestureLogic.formatSpeed(speed),
                            color = Color.White, fontSize = 13.sp,
                            fontWeight = FontWeight.Bold)
                    }
                    PlayerIconButton(Icons.Filled.Add, "倍速提高") {
                        speed = PlayerGestureLogic.speedUp(speed)
                        playerSettings.playbackSpeed = speed
                        playerSettings.setSeriesPlaybackSpeed(
                            currentItem.seriesId, speed)
                        engine.setSpeed(speed)
                        controlsInteraction++
                    }
                }
                // 左侧竖排：剧集记片头/片尾（电影不显示）
                if (currentItem.type == "Episode") {
                    Column(Modifier.align(Alignment.CenterStart)
                        .padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerIconButton(Icons.Filled.SkipNext, "记片头") {
                            val sec = (positionMs / 1000).toInt()
                            playerSettings.setSeasonIntroSec(
                                currentItem.seriesId,
                                currentItem.parentIndexNumber, sec)
                            seasonIntroSec = sec
                            justMarked = justMarked + "intro"
                            gestureHint = "已记住本季片头 ${sec} 秒，下一集自动跳过"
                            controlsInteraction++
                        }
                        PlayerIconButton(Icons.Filled.SkipPrevious,
                            "记片尾") {
                            val sec = ((durationMs - positionMs) / 1000)
                                .toInt().coerceAtLeast(0)
                            playerSettings.setSeasonOutroSec(
                                currentItem.seriesId,
                                currentItem.parentIndexNumber, sec)
                            seasonOutroSec = sec
                            justMarked = justMarked + "outro"
                            gestureHint = "已记住本季片尾 ${sec} 秒，下一集自动跳过"
                            controlsInteraction++
                        }
                    }
                }
                // 底部：进度条 + 时间 + 音轨/字幕/选集（图标一排）
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .glassBar(tint = Color.Black,
                        alpha = GlassLogic.PLAYER_BAR_ALPHA,
                        forceDark = true, originalSolid = false)
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Ticks.formatMs(positionMs),
                            color = Color.White, fontSize = 13.sp)
                        Slider(
                            value = if (durationMs > 0)
                                positionMs.toFloat() / durationMs else 0f,
                            onValueChange = { fraction ->
                                if (durationMs > 0) {
                                    val target =
                                        (fraction * durationMs).toLong()
                                    engine.seekTo(target)
                                    showSeekPreview(target)
                                }
                            },
                            modifier = Modifier.tvFocusHighlight().weight(1f)
                                .padding(horizontal = 12.dp),
                        )
                        Text(Ticks.formatMs(durationMs),
                            color = Color.White, fontSize = 13.sp)
                    }
                    // 预计结束时间：按当前倍速折算（位置轮询驱动刷新）
                    EndsAtLogic.label(System.currentTimeMillis(),
                        positionMs, durationMs, speed)?.let { endsLabel ->
                        val remaining = EndsAtLogic.remainingLabel(
                            positionMs, durationMs, speed)
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End) {
                            Text(if (remaining != null)
                                "$endsLabel · $remaining" else endsLabel,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (currentItem.type == "Episode") {
                            PlayerIconButton(Icons.AutoMirrored.Filled.List, "选集",
                                requester = episodeButtonFocus) {
                                episodeDialogOpened = true
                                episodeDialog = true
                                controlsInteraction++
                                if (episodes.isEmpty()) scope.launch {
                                    ensureEpisodes(currentItem.seriesId)
                                }
                            }
                        }
                        if (itemChapters.isNotEmpty()) {
                            PlayerIconButton(Icons.Filled.Bookmarks, "章节",
                                requester = chapterButtonFocus) {
                                chapterDialog = true
                                controlsInteraction++
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (currentItem.localPath == null) {
                            PlayerIconButton(Icons.Filled.HighQuality,
                                "画质·${QualityLogic.label(effectiveQualityMbps())}",
                                requester = qualityButtonFocus) {
                                qualityDialog = true
                                controlsInteraction++
                            }
                        }
                        PlayerIconButton(Icons.Filled.MusicNote, "音轨",
                            requester = audioButtonFocus) {
                            lastTrackDialogKind = "audio"
                            trackDialog = "audio"
                        }
                        PlayerIconButton(Icons.Filled.Subtitles, "字幕",
                            requester = subtitleButtonFocus) {
                            lastTrackDialogKind = "subtitle"
                            trackDialog = "subtitle"
                        }
                    }
                }
            }
        }
        activeSkip?.let { skip ->
            Box(Modifier.align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = if (controlsVisible) 170.dp else 40.dp)) {
                PlayerControlButton("⏭ ${skip.label}",
                    requester = skipButtonFocus, primary = true) {
                    val target = if (skip.kind == "outro" &&
                        durationMs > 0 && skip.endMs >= durationMs - 1_000)
                        (durationMs - 500).coerceAtLeast(skip.startMs)
                    else skip.endMs
                    engine.seekTo(target)
                    positionMs = target
                    controlsInteraction++
                    PlaybackLog.log("skip ${skip.kind} to $target")
                }
            }
        }
        seekPreviewMs?.let { targetMs ->
            // 拖动预览浮层：Jellyfin Trickplay 图集裁切一格；
            // Emby/未生成降级最近章节图，再降级剧照/背景图，
            // 都没有只显示时间，不崩不空白。双内核共用（纯界面层）。
            val info = TrickplayLogic.pick(trickplayInfos, currentSource?.id)
            val tile = info?.let { TrickplayLogic.locate(it, targetMs) }
            val tileUrl = if (info != null && tile != null)
                api.trickplayTileUrl(currentItem.id, info, tile.tileIndex)
            else null
            val chapterIndex = if (tileUrl == null)
                TrickplayLogic.fallbackChapterIndex(itemChapters, targetMs)
            else null
            val fallbackUrl = when {
                tileUrl != null -> null
                chapterIndex != null -> api.chapterImageUrl(
                    currentItem.id, chapterIndex,
                    itemChapters[chapterIndex].imageTag)
                else -> api.wideImageUrl(currentItem, 480)
            }
            val hasImage = tileUrl != null || fallbackUrl != null
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = if (controlsVisible) 150.dp else 44.dp)
                    .width(if (hasImage) (if (isTv) 300.dp else 240.dp)
                        else 220.dp)
                    .glassSurface(RoundedCornerShape(16.dp),
                        tint = Color.Black, alpha = 0.78f,
                        forceDark = true, originalSolid = false)
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (info != null && tile != null && tileUrl != null) {
                    BoxWithConstraints(
                        Modifier.fillMaxWidth()
                            .aspectRatio(info.width.toFloat() / info.height)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Surface2)) {
                        val request = remember(tileUrl) {
                            ImageRequest.Builder(context).data(tileUrl)
                                .allowHardware(false).crossfade(0).build()
                        }
                        AsyncImage(request, "拖动预览",
                            Modifier.width(maxWidth * info.tileWidth)
                                .height(maxHeight * info.tileHeight)
                                .offset(x = -maxWidth * tile.column,
                                    y = -maxHeight * tile.row),
                            contentScale = ContentScale.FillBounds)
                    }
                    Spacer(Modifier.height(6.dp))
                } else if (fallbackUrl != null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Surface2)) {
                        SafeAsyncImage(fallbackUrl, "拖动预览",
                            Modifier.matchParentSize(), crossfade = false)
                        Text(if (chapterIndex != null) "章节预览" else "剧照",
                            color = Color.White, fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.BottomStart)
                                .padding(6.dp)
                                .background(Color.Black.copy(alpha = 0.6f),
                                    RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                }
                val deltaSec = seekPreviewDeltaMs?.let { it / 1000 }
                Text(
                    "${Ticks.formatMs(targetMs)} / " +
                        Ticks.formatMs(durationMs) +
                        if (deltaSec != null && deltaSec != 0L)
                            "（${if (deltaSec > 0) "+" else ""}${deltaSec}s）"
                        else "",
                    color = Color.White, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
        gestureHint?.let { hint ->
            Box(
                Modifier.align(Alignment.Center)
                    .glassSurface(RoundedCornerShape(16.dp),
                        tint = Color.Black, alpha = 0.70f,
                        forceDark = true, originalSolid = false)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(hint, color = Color.White, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
        if (locked && unlockVisible) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)) {
                PlayerControlButton("🔓 解锁", primary = true) {
                    locked = false
                    unlockVisible = false
                    showControls(focusButtons = false)
                }
            }
        }
        nextPrompt?.let { next ->
            // 下一集卡片：片尾提前卡倒计时=剩余播放时间，播完自动
            // 切集；可立即播放、暂停/继续、取消（提前卡取消=留下来
            // 看片尾且本集不再连播；播完后兜底卡取消=返回）
            val countdownSec = if (nextPromptPreEnd)
                NextUpLogic.countdownSec(positionMs, durationMs, speed)
            else nextCountdown
            Column(
                Modifier.align(Alignment.BottomEnd).padding(20.dp)
                    .width(if (isTv) 380.dp else 320.dp)
                    .glassSurface(RoundedCornerShape(20.dp), tint = Surface1,
                        alpha = 0.88f)
                    .padding(16.dp)
            ) {
                Text(when {
                        nextPromptPreEnd && userPaused -> "下一集 · 已暂停"
                        else -> "下一集 · ${countdownSec} 秒后自动播放"
                    },
                    color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(128.dp).aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(8.dp)).background(Surface2)) {
                        api.wideImageUrl(next, 480)?.let {
                            SafeAsyncImage(it, next.name, Modifier.matchParentSize())
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(next.displayTitle, color = Color.White, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        next.overview?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = TextDim, fontSize = 12.sp, lineHeight = 16.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayerControlButton("▶ 立即播放",
                        requester = nextPlayButtonFocus, primary = true) {
                        switchToEpisode(next, markCurrentFinished = true)
                    }
                    if (nextPromptPreEnd) {
                        PlayerControlButton(
                            if (userPaused) "继续" else "暂停") {
                            togglePlayPause()
                        }
                    }
                    PlayerControlButton("取消") {
                        if (nextPromptPreEnd) {
                            nextDismissedItemId = currentItem.id
                            nextPrompt = null
                            nextPromptPreEnd = false
                            showControls(focusButtons = isTv)
                        } else {
                            nextPrompt = null
                            onBack()
                        }
                    }
                }
            }
        }
    }

    if (qualityDialog) {
        val currentMbps = effectiveQualityMbps()
        val networkKind = NetworkKindDetector.current(context)
        val defaultMbps = NetworkKindDetector
            .defaultQualityMbps(context, playerSettings)
        GlassAlertDialog(
            onDismissRequest = { qualityDialog = false },
            title = { Text("画质 / 码率") },
            text = {
                Column {
                    Text("当前网络：" + when (networkKind) {
                        QualityLogic.NetworkKind.Wifi -> "Wi-Fi / 有线"
                        QualityLogic.NetworkKind.Mobile -> "移动数据"
                        QualityLogic.NetworkKind.Unknown -> "未知"
                    } + "，默认 ${QualityLogic.label(defaultMbps)}" +
                        "（设置→播放可分别改 Wi-Fi 与移动数据默认）。" +
                        "源码率低于上限时仍直连原画，超过才让服务器转码。",
                        color = TextDim, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    QualityLogic.TIERS_MBPS.forEach { mbps ->
                        DialogChoiceRow(
                            TrackSelectionLogic.displayLabel(
                                QualityLogic.label(mbps) +
                                    if (mbps == defaultMbps &&
                                        qualityOverrideMbps == null)
                                        "（当前网络默认）" else "",
                                mbps == currentMbps),
                            selected = mbps == currentMbps,
                        ) {
                            qualityDialog = false
                            if (mbps != currentMbps ||
                                qualityOverrideMbps == null) {
                                qualityOverrideMbps = mbps
                                val pos = engine.positionMs()
                                    .takeIf { it > 0 } ?: positionMs
                                reporter?.stopForTranscodeFallback(pos)
                                reporter = null
                                endedItemId = null
                                error = null; buffering = true
                                gestureHint = "画质切换为 " +
                                    QualityLogic.label(mbps) + "…"
                                startPlayback(currentItem, currentSource,
                                    pos, isRetry = true, qualityMbps = mbps)
                            }
                            controlsInteraction++
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(),
                    onClick = { qualityDialog = false }) { Text("关闭") }
            },
        )
    }

    trackDialog?.let { kind ->
        val tracks = if (kind == "audio") engine.audioTracks() else engine.subtitleTracks()
        // 对话框打开时焦点先落到当前选中条目（遥控器上下移动、确认选择）；
        // requester 只挂一条，避免同一 requester 挂多个焦点节点
        val selectedRowFocus = remember(kind) { FocusRequester() }
        val offSelected = kind == "subtitle" && externalLabel == null &&
            TrackSelectionLogic.subtitleOffSelected(tracks)
        val firstSelectedIndex = tracks.indexOfFirst { it.selected }
        val serverExternals = if (kind == "subtitle") {
            (currentSource?.subtitleStreams ?: emptyList()).filter {
                it.isExternal && ExternalSubtitleLogic.isTextSubtitle(it.codec)
            }
        } else emptyList()
        GlassAlertDialog(
            onDismissRequest = { trackDialog = null },
            title = { Text(if (kind == "audio") "选择音轨" else "选择字幕") },
            text = {
                LaunchedEffect(kind) {
                    runCatching { selectedRowFocus.requestFocus() }
                }
                LazyColumn(Modifier.heightIn(max = 540.dp)) {
                    if (kind == "subtitle") {
                        item {
                            DialogChoiceRow(
                                TrackSelectionLogic.displayLabel("关闭字幕", offSelected),
                                selected = offSelected,
                                requester = if (offSelected) selectedRowFocus else null,
                            ) {
                                engine.selectSubtitleTrack(null)
                                saveSubtitleChoice(SubtitleChoice.Off)
                                trackDialog = null
                            }
                        }
                    }
                    if (tracks.isEmpty() && serverExternals.isEmpty()) {
                        item { Text("暂无可选轨道（播放开始后重试）", color = TextDim) }
                    }
                    itemsIndexed(tracks) { index, track ->
                        val selected = track.selected && externalLabel == null
                        DialogChoiceRow(
                            TrackSelectionLogic.displayLabel(track.label, selected),
                            selected = selected,
                            requester = if (!offSelected && externalLabel == null &&
                                index == firstSelectedIndex)
                                selectedRowFocus else null,
                        ) {
                            if (kind == "audio") {
                                engine.selectAudioTrack(track.id)
                                manualAudioItemId = currentItem.id
                                playerSettings.setSeriesAudioChoice(
                                    currentItem.seriesId,
                                    PlaybackPreferenceLogic.preferenceOf(
                                        AudioTrackCandidate(track.language,
                                            track.codec, track.channels),
                                        index))
                            } else {
                                engine.selectSubtitleTrack(track.id)
                                saveSubtitleChoice(
                                    SubtitleChoice.Internal(track.language))
                            }
                            trackDialog = null
                        }
                    }
                    if (kind == "subtitle") {
                        items(serverExternals) { stream ->
                            val label = ExternalSubtitleLogic.label(stream)
                            val selected = externalLabel == label
                            DialogChoiceRow(
                                TrackSelectionLogic.displayLabel(label, selected),
                                selected = selected,
                            ) {
                                val url = api.externalSubtitleUrl(
                                    currentItem.id, currentSource?.id, stream)
                                if (url == null) {
                                    gestureHint = "外挂字幕地址不可用"
                                } else {
                                    applyExternalSubtitle(
                                        ExternalSubtitle(url, label,
                                            stream.language,
                                            ExternalSubtitleLogic
                                                .streamFormat(stream.codec)),
                                        SubtitleChoice.ServerExternal(
                                            stream.language))
                                }
                                trackDialog = null
                            }
                        }
                        item {
                            DialogChoiceRow("🌐 在线搜索字幕（迅雷字幕）",
                                selected = externalLabel?.startsWith("在线") == true,
                            ) {
                                onlineSubtitleDialog = true
                            }
                        }
                        item {
                            DialogChoiceRow("📁 加载本地字幕文件（srt/ass/vtt）",
                                selected = externalLabel?.startsWith("本地") == true,
                            ) {
                                runCatching {
                                    localSubtitlePicker.launch(arrayOf("*/*"))
                                }.onFailure {
                                    gestureHint = "此设备没有文件选择器"
                                }
                            }
                        }
                        item {
                            DialogChoiceRow(
                                "🎯 自动对齐当前字幕（用另一轨校正偏移/漂移）",
                                selected = false,
                            ) {
                                val target = currentExternalSubtitle
                                if (target == null) {
                                    gestureHint =
                                        "先加载一条外挂/在线/本地字幕再自动对齐"
                                } else {
                                    alignExternalSubtitle(target,
                                        manual = true)
                                    trackDialog = null
                                }
                            }
                        }
                        item {
                            DialogChoiceRow(
                                "下载字幕后自动对齐：" +
                                    if (playerSettings.subtitleAutoAlign)
                                        "开（匹配度≥" +
                                            "${playerSettings.subtitleAlignThreshold}% 才套用）"
                                    else "关",
                                selected = subtitleAutoAlign,
                            ) {
                                subtitleAutoAlign = !subtitleAutoAlign
                                playerSettings.subtitleAutoAlign =
                                    subtitleAutoAlign
                                controlsInteraction++
                            }
                        }
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text("字幕样式与延迟（双内核生效，自动记住；" +
                                "手动延迟按季保存）",
                                color = TextDim, fontSize = 13.sp)
                        }
                        item {
                            DialogChoiceRow(
                                "字号：${SubtitleStyleLogic.sizeLabels[subtitleStyle.sizeIndex]}（点按切换）",
                                selected = false,
                            ) {
                                applySubtitleStyle(subtitleStyle.copy(sizeIndex =
                                    SubtitleStyleLogic.nextIndex(
                                        subtitleStyle.sizeIndex,
                                        SubtitleStyleLogic.sizeLabels.size)))
                                controlsInteraction++
                            }
                        }
                        item {
                            DialogChoiceRow(
                                "颜色：${SubtitleStyleLogic.colorLabels[subtitleStyle.colorIndex]}（点按切换）",
                                selected = false,
                            ) {
                                applySubtitleStyle(subtitleStyle.copy(colorIndex =
                                    SubtitleStyleLogic.nextIndex(
                                        subtitleStyle.colorIndex,
                                        SubtitleStyleLogic.colorLabels.size)))
                                controlsInteraction++
                            }
                        }
                        item {
                            DialogChoiceRow(
                                "背景：${SubtitleStyleLogic.backgroundLabels[subtitleStyle.backgroundIndex]}（点按切换）",
                                selected = false,
                            ) {
                                applySubtitleStyle(subtitleStyle.copy(
                                    backgroundIndex = SubtitleStyleLogic.nextIndex(
                                        subtitleStyle.backgroundIndex,
                                        SubtitleStyleLogic.backgroundLabels.size)))
                                controlsInteraction++
                            }
                        }
                        item {
                            DialogChoiceRow(
                                "位置：${SubtitleStyleLogic.positionLabels[subtitleStyle.positionIndex]}（点按切换）",
                                selected = false,
                            ) {
                                applySubtitleStyle(subtitleStyle.copy(
                                    positionIndex = SubtitleStyleLogic.nextIndex(
                                        subtitleStyle.positionIndex,
                                        SubtitleStyleLogic.positionLabels.size)))
                                controlsInteraction++
                            }
                        }
                        item {
                            DialogChoiceRow(
                                "延迟：${SubtitleStyleLogic.formatDelay(subtitleDelayMs)}（点按 +0.5 秒）",
                                selected = false,
                            ) {
                                applySubtitleDelay(subtitleDelayMs +
                                    SubtitleStyleLogic.DELAY_STEP_MS)
                                controlsInteraction++
                            }
                        }
                        item {
                            DialogChoiceRow("延迟 -0.5 秒（字幕提前）",
                                selected = false,
                            ) {
                                applySubtitleDelay(subtitleDelayMs -
                                    SubtitleStyleLogic.DELAY_STEP_MS)
                                controlsInteraction++
                            }
                        }
                        item {
                            DialogChoiceRow("延迟归零", selected = false) {
                                applySubtitleDelay(0)
                                controlsInteraction++
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { trackDialog = null }) { Text("关闭") }
            },
        )
    }

    if (onlineSubtitleDialog) {
        OnlineSubtitleDialog(currentItem,
            onDismiss = { onlineSubtitleDialog = false }) { file, result ->
            onlineSubtitleDialog = false
            trackDialog = null
            applyExternalSubtitle(
                ExternalSubtitle(file.absolutePath,
                    "在线 · ${result.simpleName}",
                    result.languages.firstOrNull(), result.ext),
                SubtitleChoice.Online(result.languages.firstOrNull()))
        }
    }

    if (episodeDialog) {
        // 选集面板：季切换（跨季可选）+ 集列表，当前集标 ▶ 并初始聚焦，
        // 点选直接换集（不退出播放页）；遥控器上下移动、确认选择
        val seasonNumbers = episodes.map { it.parentIndexNumber }
            .distinct().sortedWith(compareBy { it ?: Int.MAX_VALUE })
        var selectedSeason by remember(currentItem.id) {
            mutableStateOf(currentItem.parentIndexNumber)
        }
        val seasonEpisodes = episodes.filter { it.parentIndexNumber == selectedSeason }
        val listState = rememberLazyListState()
        val currentRowFocus = remember { FocusRequester() }
        LaunchedEffect(episodeDialog, selectedSeason, episodes) {
            if (selectedSeason == currentItem.parentIndexNumber) {
                val index = seasonEpisodes.indexOfFirst { it.id == currentItem.id }
                if (index >= 0) {
                    listState.scrollToItem(index)
                    delay(50)
                    runCatching { currentRowFocus.requestFocus() }
                }
            }
        }
        GlassAlertDialog(
            onDismissRequest = { episodeDialog = false },
            title = { Text("选集") },
            text = {
                Column {
                    if (seasonNumbers.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(seasonNumbers) { season ->
                                val label = episodes.firstOrNull {
                                    it.parentIndexNumber == season
                                }?.seasonName ?: when (season) {
                                    null -> "其他"
                                    0 -> "特别篇"
                                    else -> "第 $season 季"
                                }
                                Chip(label, season == selectedSeason) {
                                    selectedSeason = season
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (episodes.isEmpty()) {
                        Text("正在加载选集…", color = TextDim)
                    } else if (seasonEpisodes.isEmpty()) {
                        Text("这一季还没有集", color = TextDim)
                    } else {
                        LazyColumn(state = listState,
                            modifier = Modifier.heightIn(max = 420.dp)) {
                            items(seasonEpisodes) { ep ->
                                val isCurrent = ep.id == currentItem.id
                                val label = listOfNotNull(
                                    if (isCurrent) "▶ 正在播放" else null,
                                    ep.indexNumber?.let { "第 $it 集" },
                                    ep.name.ifBlank { null },
                                    if (ep.played) "✓ 已看" else null,
                                    if (!ep.played && ep.progressFraction > 0f)
                                        "看到 ${(ep.progressFraction * 100).toInt()}%"
                                    else null,
                                ).joinToString(" · ")
                                DialogChoiceRow(label, selected = isCurrent,
                                    requester = if (isCurrent) currentRowFocus else null,
                                ) {
                                    if (isCurrent) episodeDialog = false
                                    else switchToEpisode(ep)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { episodeDialog = false }) { Text("关闭") }
            },
        )
    }
    if (chapterDialog) {
        // 章节缩略图条（参照 Infuse 章节浏览思路）：横滑缩略图 +
        // 章节名/起始时间，当前章节高亮并初始聚焦，点选跳转播放；
        // 服务器没生成章节图时显示占位块，跳转不受影响。
        val chapters = ChapterLogic.displayChapters(itemChapters)
        val currentChapter = ChapterLogic.currentIndex(chapters, positionMs)
        val chapterListState = rememberLazyListState()
        val currentChapterFocus = remember { FocusRequester() }
        LaunchedEffect(chapterDialog, currentChapter) {
            if (currentChapter >= 0) {
                chapterListState.scrollToItem(currentChapter)
                delay(50)
                runCatching { currentChapterFocus.requestFocus() }
            }
        }
        GlassAlertDialog(
            onDismissRequest = { chapterDialog = false },
            title = { Text("章节") },
            text = {
                if (chapters.isEmpty()) {
                    Text("这部片没有章节信息", color = TextDim)
                } else {
                    LazyRow(state = chapterListState,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(chapters) { index, chapter ->
                            val isCurrent = index == currentChapter
                            Column(Modifier.width(if (isTv) 200.dp else 150.dp)) {
                                Box(Modifier.fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Surface2)
                                    .then(if (isCurrent)
                                        Modifier.focusRequester(
                                            currentChapterFocus)
                                        else Modifier)
                                    .focusableClickable {
                                        val target = ChapterLogic
                                            .chapterStartMs(chapter)
                                        engine.seekTo(target)
                                        positionMs = target
                                        chapterDialog = false
                                        controlsInteraction++
                                        gestureHint = ChapterLogic
                                            .chapterLabel(chapter, index)
                                    }) {
                                    val originalIndex =
                                        itemChapters.indexOf(chapter)
                                    api.chapterImageUrl(currentItem.id,
                                        originalIndex.coerceAtLeast(0),
                                        chapter.imageTag)?.let { url ->
                                        SafeAsyncImage(url,
                                            ChapterLogic.chapterLabel(
                                                chapter, index),
                                            Modifier.matchParentSize())
                                    }
                                    if (isCurrent) {
                                        PosterBadge("▶ 当前",
                                            Modifier.align(Alignment.TopStart)
                                                .padding(6.dp))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(ChapterLogic.chapterLabel(chapter, index),
                                    color = if (isCurrent) Accent else TextMain,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent)
                                        FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                Text(Ticks.formatMs(
                                    ChapterLogic.chapterStartMs(chapter)),
                                    color = TextDim, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { chapterDialog = false }) {
                    Text("关闭")
                }
            },
        )
    }
}

/**
 * 播放控制层统一圆形图标按钮：固定尺寸 + 同一半透明底，
 * 播放/暂停切换不改变尺寸与阴影；TV 焦点描边由 focusableClickable
 * 提供，确认键触发。
 */
@Composable
private fun PlayerIconButton(icon: ImageVector, label: String,
                             size: Int = 48, primary: Boolean = false,
                             requester: FocusRequester? = null,
                             onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp)
            .then(if (requester != null) Modifier.focusRequester(requester)
                  else Modifier)
            // 玻璃圆按钮：半透明透画面+高光描边，焦点强样式叠在其上
            .glassSurface(androidx.compose.foundation.shape.CircleShape,
                tint = if (primary) Accent else Color.Black,
                alpha = if (primary) 0.85f
                    else GlassLogic.PLAYER_BUTTON_ALPHA,
                shadowDp = 6.dp, forceDark = true,
                originalSolid = false)
            .focusableClickable(shape = androidx.compose.foundation.shape.CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White,
            modifier = Modifier.size((size * 52 / 100).dp))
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
            .glassSurface(RoundedCornerShape(14.dp),
                tint = if (primary) Accent else Surface2,
                alpha = if (primary) 0.92f else 0.78f,
                shadowDp = 6.dp, forceDark = true,
                originalSolid = false)
            .focusableClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(text, color = Color.White, fontSize = 14.sp,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal)
    }
}

/** 投屏界面：发现 DLNA 设备 → 从续播位置推送 → 播放/暂停/停止/拖动/音量，
 *  投屏进度每 10 秒上报回服务器，停止/退出时上报最终位置。
 *  Apple TV 只认 AirPlay、无 DLNA 接收，不在此列（见 README 说明）。 */
@Composable
fun CastScreen(api: EmbyApi, item: MediaItem, source: MediaSource?, isTv: Boolean,
               onBack: () -> Unit) {
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var devices by remember { mutableStateOf<List<DlnaDevice>?>(null) }
    var selected by remember { mutableStateOf<DlnaDevice?>(null) }
    var status by remember { mutableStateOf("") }
    var castPosition by remember { mutableLongStateOf(0) }
    var castDuration by remember { mutableLongStateOf(0) }
    var transportState by remember { mutableStateOf("") }
    var volume by remember { mutableStateOf<Int?>(null) }
    var muted by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val playSessionId = remember { java.util.UUID.randomUUID().toString() }
    var lastReportMs by remember { mutableLongStateOf(0) }
    var casting by remember { mutableStateOf(false) }
    val resumeMs = remember(item.id) {
        CastLogic.resumePositionMs(item.playbackPositionTicks, item.runTimeTicks)
    }

    fun reportStopped() {
        if (!casting) return
        casting = false
        val pos = castPosition
        scope.launch {
            runCatching {
                api.reportStopped(item.id, source?.id, Ticks.msToTicks(pos),
                    playSessionId)
            }
        }
    }

    LaunchedEffect(Unit) {
        status = "正在搜索局域网投屏设备…"
        devices = runCatching { DlnaCast.discover() }.getOrElse { emptyList() }
        status = if (devices.isNullOrEmpty()) "没找到投屏设备，确认电视/盒子已开机且在同一局域网"
                 else "选择要投屏的设备" +
                     if (resumeMs > 0) "（将从 ${Ticks.formatMs(resumeMs)} 续播）" else ""
    }
    LaunchedEffect(selected) {
        val device = selected ?: return@LaunchedEffect
        volume = runCatching { DlnaCast.volume(device) }.getOrNull()
        while (true) {
            runCatching { DlnaCast.state(device) }.onSuccess { state ->
                transportState = state.transportState
                if (scrubbing == null) castPosition = state.positionMs
                castDuration = state.durationMs
                val now = System.currentTimeMillis()
                if (casting && CastLogic.shouldReport(now, lastReportMs, state.positionMs)) {
                    lastReportMs = now
                    runCatching {
                        api.reportProgress(item.id, source?.id,
                            Ticks.msToTicks(state.positionMs), playSessionId,
                            isPaused = state.transportState == "PAUSED_PLAYBACK")
                    }
                }
            }
            delay(2000)
        }
    }
    DisposableEffect(Unit) { onDispose { reportStopped() } }

    Column(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { reportStopped(); onBack() }) {
                Text("‹ 返回", color = Accent, fontSize = 16.sp)
            }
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
                                    item.displayTitle, startPositionMs = resumeMs)
                                casting = true
                                lastReportMs = System.currentTimeMillis()
                                runCatching {
                                    api.reportPlaying(item.id, source?.id,
                                        Ticks.msToTicks(resumeMs), playSessionId)
                                }
                            }.onSuccess {
                                status = "已投屏到 ${device.name}" +
                                    if (resumeMs > 0) "，从 ${Ticks.formatMs(resumeMs)} 续播" else ""
                            }.onFailure { status = "投屏失败，请确认电视与手机在同一局域网后重试" }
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
            Text("状态：" + when (transportState) {
                "PLAYING" -> "播放中"; "PAUSED_PLAYBACK" -> "已暂停"
                "STOPPED" -> "已停止"; "TRANSITIONING" -> "加载中"
                else -> transportState.ifBlank { "…" }
            }, color = TextMain, fontSize = 15.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Ticks.formatMs(
                    scrubbing?.let { (it * castDuration).toLong() } ?: castPosition),
                    color = TextDim, fontSize = 13.sp)
                Slider(
                    value = scrubbing
                        ?: if (castDuration > 0) castPosition.toFloat() / castDuration else 0f,
                    onValueChange = { scrubbing = it },
                    onValueChangeFinished = {
                        val fraction = scrubbing; scrubbing = null
                        if (fraction != null && castDuration > 0) scope.launch {
                            runCatching {
                                DlnaCast.seek(device, (fraction * castDuration).toLong())
                            }
                        }
                    },
                    modifier = Modifier.tvFocusHighlight().weight(1f).padding(horizontal = 12.dp),
                )
                Text(Ticks.formatMs(castDuration), color = TextDim, fontSize = 13.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (transportState == "PAUSED_PLAYBACK") {
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = { scope.launch { runCatching { DlnaCast.play(device) } } }) {
                        Text("▶ 播放", maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = { scope.launch { runCatching { DlnaCast.pause(device) } } }) {
                        Text("⏸ 暂停", maxLines = 1, softWrap = false)
                    }
                }
                Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                    reportStopped()
                    scope.launch { runCatching { DlnaCast.stop(device) } }
                    selected = null; status = "已停止投屏，进度已上报"
                }) { Text("停止", maxLines = 1, softWrap = false) }
            }
            volume?.let { vol ->
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (muted) "🔇" else "🔊", fontSize = 15.sp)
                    Slider(
                        value = vol.toFloat(),
                        valueRange = 0f..100f,
                        onValueChange = { volume = it.toInt() },
                        onValueChangeFinished = {
                            val v = volume ?: return@Slider
                            scope.launch { runCatching { DlnaCast.setVolume(device, v) } }
                        },
                        modifier = Modifier.tvFocusHighlight().weight(1f).padding(horizontal = 12.dp),
                    )
                    Text("$vol", color = TextDim, fontSize = 13.sp)
                    TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                        muted = !muted
                        scope.launch { runCatching { DlnaCast.setMute(device, muted) } }
                    }) { Text(if (muted) "取消静音" else "静音", color = Accent, maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}
