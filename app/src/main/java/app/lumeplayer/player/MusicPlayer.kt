package app.lumeplayer.player

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionResult
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.MusicLogic
import app.lumeplayer.data.RepeatMode
import app.lumeplayer.data.SharedHttp
import com.brouken.player.dovi.DoviRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

/**
 * 音乐播放控制器（单例）：Media3 ExoPlayer 音频播放，渲染器工厂与
 * DV 内核共用 DoviRenderersFactory（内含 NextLib FFmpeg 音频解码
 * 兜底，硬件不支持的格式如 APE/部分无损也能软解），直连原文件
 * 不转码。独立于 mpv/DV 视频内核：进视频播放页前界面会先停音乐，
 * 避免两路声音叠加；视频内核释放不影响本控制器。
 * 队列可跨服务器（聚合）：每首按其 serverKey 找对应 EmbyApi 拼
 * 直连地址并上报进度。后台播放走 MusicPlaybackService +
 * MediaSession：通知栏/锁屏控制、耳机线控与蓝牙媒体键、切后台
 * 不中断；队列由本控制器手动推进（单曲 MediaItem），会话的
 * 上一首/下一首命令回调到 next()/previous()。
 */
object MusicPlayer {
    var queue by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var currentIndex by mutableStateOf(-1)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableStateOf(RepeatMode.All)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val current: MediaItem? get() = queue.getOrNull(currentIndex)
    val hasQueue: Boolean get() = queue.isNotEmpty() && current != null

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var appContext: Context? = null
    private val reportHandler = Handler(Looper.getMainLooper())
    private val reportRunnable = object : Runnable {
        override fun run() {
            // 后台/锁屏时界面 tick 不跑，这里自带周期上报（内部节流）
            if (hasQueue) {
                tickReport()
                reportHandler.postDelayed(this, 10_000)
            }
        }
    }
    private var apis: Map<String, EmbyApi> = emptyMap()
    private var playSessionId: String = ""
    private var lastReportAtMs: Long = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        val dataSourceFactory = OkHttpDataSource.Factory(SharedHttp.serverClient)
            .setUserAgent("LumePlayer")
        val exo = ExoPlayer.Builder(
            context.applicationContext,
            DoviRenderersFactory(context.applicationContext, false),
        ).setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
        exo.setWakeMode(C.WAKE_MODE_NETWORK)
        // 音频焦点：来电/其他 App 播放时自动暂停或压低，拔耳机自动暂停
        exo.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), true)
        exo.setHandleAudioBecomingNoisy(true)
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                report(progress = true)
            }
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) onTrackEnded()
            }
            override fun onPlayerError(e: PlaybackException) {
                error = "这首播放失败（${e.errorCodeName}），已自动跳下一首"
                // 坏文件/不支持格式不卡死队列：自动下一首（关循环且队尾则停）
                val next = MusicLogic.nextIndex(queue.size, currentIndex,
                    shuffle, if (repeat == RepeatMode.One) RepeatMode.All else repeat,
                ) { Random.nextInt(it) }
                if (next != null && next != currentIndex) playIndex(next)
                else isPlaying = false
            }
        })
        player = exo
        return exo
    }

    /** MediaSession（服务与通知栏/媒体键共用），不存在则连同播放器一起建。 */
    fun sessionOrCreate(context: Context): MediaSession {
        session?.let { return it }
        appContext = context.applicationContext
        val exo = ensurePlayer(context)
        val created = MediaSession.Builder(context.applicationContext, exo)
            .setId("lume_music")
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    // 队列手动推进：向控制器宣告上一首/下一首可用，
                    // 通知栏与媒体键才会出现切歌按钮
                    val playerCommands =
                        MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                            .add(Player.COMMAND_SEEK_TO_NEXT)
                            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                            .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailablePlayerCommands(playerCommands)
                        .build()
                }

                override fun onPlayerCommandRequest(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    playerCommand: Int,
                ): Int = when (playerCommand) {
                    Player.COMMAND_SEEK_TO_NEXT -> { next(); SessionResult.RESULT_SUCCESS }
                    Player.COMMAND_SEEK_TO_PREVIOUS -> { previous(); SessionResult.RESULT_SUCCESS }
                    else -> SessionResult.RESULT_SUCCESS
                }
            })
            .build()
        session = created
        return created
    }

    /**
     * 播放一列曲目：tracks 为队列，startIndex 为起始曲；
     * apis 按 serverKey 提供各服务器连接（聚合跨服队列用）。
     */
    fun play(context: Context, tracks: List<MediaItem>, startIndex: Int,
             apis: Map<String, EmbyApi>, shuffleFirst: Boolean = false) {
        if (tracks.isEmpty()) return
        // 点歌入口全程兜底：内核/会话创建失败（原生库、设备差异）
        // 只提示错误不闪退；此前异常直达点击处理，点歌曲/艺术家
        // 播放全部会直接退出 App。
        runCatching {
            this.apis = apis
            queue = tracks
            if (shuffleFirst) shuffle = true
            appContext = context.applicationContext
            sessionOrCreate(context)
            requestNotificationPermission(context)
            // 拉起前台服务保后台播放与通知栏控制（播放由前台界面触发，合规）
            runCatching {
                ContextCompat.startForegroundService(
                    context, Intent(context, MusicPlaybackService::class.java))
            }
            reportHandler.removeCallbacks(reportRunnable)
            reportHandler.postDelayed(reportRunnable, 10_000)
            playIndex(startIndex.coerceIn(0, tracks.lastIndex))
        }.onFailure {
            error = "音乐播放启动失败（${it.javaClass.simpleName}），请重试"
            isPlaying = false
        }
    }

    fun playIndex(index: Int) {
        val exo = player ?: return
        val track = queue.getOrNull(index) ?: return
        if (track.id.isBlank()) {
            error = "这首歌缺少条目信息，无法播放"
            return
        }
        val api = apis[track.serverKey] ?: apis.values.firstOrNull() ?: return
        // audioStreamUrl 无登录态会抛异常：兜住只提示不闪退
        val streamUrl = runCatching { api.audioStreamUrl(track.id) }
            .getOrNull() ?: run {
                error = "这首歌所属服务器未登录，无法播放"
                return
            }
        reportStopped()
        currentIndex = index
        error = null
        playSessionId = UUID.randomUUID().toString()
        lastReportAtMs = 0
        // 带元数据（歌名/艺术家/专辑/封面）：通知栏与锁屏据此展示
        exo.setMediaItem(
            ExoMediaItem.Builder()
                .setUri(streamUrl)
                .setMediaId(track.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.name)
                        .setArtist(track.artistLabel)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(api.imageUrl(track)?.let { Uri.parse(it) })
                        .build())
                .build())
        exo.prepare()
        exo.play()
        report(progress = false)
    }

    private fun onTrackEnded() {
        val next = MusicLogic.nextIndex(queue.size, currentIndex,
            shuffle, repeat) { Random.nextInt(it) }
        if (next != null) playIndex(next) else {
            reportStopped()
            isPlaying = false
        }
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun next() {
        val next = MusicLogic.nextIndex(queue.size, currentIndex,
            shuffle, if (repeat == RepeatMode.One) RepeatMode.All else repeat,
        ) { Random.nextInt(it) } ?: return
        playIndex(next)
    }

    fun previous() {
        // 播了超过 3 秒先回本曲开头（主流音乐 App 习惯），否则上一首
        val exo = player ?: return
        if (exo.currentPosition > 3000) {
            exo.seekTo(0)
            return
        }
        MusicLogic.prevIndex(queue.size, currentIndex, repeat)
            ?.let { playIndex(it) }
    }

    fun seekTo(ms: Long) {
        player?.seekTo(ms.coerceAtLeast(0))
    }

    fun toggleShuffle() { shuffle = !shuffle }
    fun cycleRepeat() { repeat = repeat.next() }

    val positionMs: Long get() = player?.currentPosition ?: 0
    val durationMs: Long
        get() = player?.duration?.takeIf { it > 0 }
            ?: ((current?.runTimeTicks ?: 0) / 10_000)

    /** 停止并清空队列（进视频播放/退出登录时调用，避免声音叠加）。 */
    fun stopAndClear() {
        reportStopped()
        reportHandler.removeCallbacks(reportRunnable)
        // 停前台服务撤通知栏，与视频播放互斥不叠声
        appContext?.let {
            runCatching { it.stopService(Intent(it, MusicPlaybackService::class.java)) }
        }
        player?.stop()
        player?.clearMediaItems()
        queue = emptyList()
        currentIndex = -1
        isPlaying = false
        isBuffering = false
        error = null
    }

    /** 周期上报（界面每秒 tick 调用，内部节流 10 秒一次）。 */
    fun tickReport() {
        val now = System.currentTimeMillis()
        if (now - lastReportAtMs < 10_000) return
        lastReportAtMs = now
        report(progress = true)
    }

    /** Android 13+ 通知权限：首次播音乐时申请，拒绝则无通知栏但后台照常播。 */
    private fun requestNotificationPermission(context: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        val activity = context as? Activity ?: return
        if (ContextCompat.checkSelfPermission(
                activity, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            runCatching {
                ActivityCompat.requestPermissions(
                    activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4102)
            }
        }
    }

    private fun report(progress: Boolean) {
        val track = current ?: return
        val api = apis[track.serverKey] ?: return
        val positionTicks = positionMs * 10_000
        val sessionId = playSessionId
        scope.launch {
            runCatching {
                if (progress) api.reportProgress(track.id, null,
                    positionTicks, sessionId, !isPlaying)
                else api.reportPlaying(track.id, null,
                    positionTicks, sessionId)
            }
        }
    }

    private fun reportStopped() {
        val track = current ?: return
        if (playSessionId.isBlank()) return
        val api = apis[track.serverKey] ?: return
        val positionTicks = positionMs * 10_000
        val sessionId = playSessionId
        scope.launch {
            runCatching {
                api.reportStopped(track.id, null, positionTicks, sessionId)
            }
        }
    }
}
