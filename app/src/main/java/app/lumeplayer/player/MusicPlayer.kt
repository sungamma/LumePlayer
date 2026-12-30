package app.lumeplayer.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
 * 直连地址并上报进度。后台播放与通知栏控制在下一版接入
 * MediaSessionService，本版切出播放页音乐继续播（迷你播放条控制）。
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
    private var apis: Map<String, EmbyApi> = emptyMap()
    private var playSessionId: String = ""
    private var lastReportAtMs: Long = 0
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun ensurePlayer(context: Context): ExoPlayer {
        player?.let { return it }
        val dataSourceFactory = OkHttpDataSource.Factory(SharedHttp.client)
            .setUserAgent("LumePlayer")
        val exo = ExoPlayer.Builder(
            context.applicationContext,
            DoviRenderersFactory(context.applicationContext, false),
        ).setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
        exo.setWakeMode(C.WAKE_MODE_NETWORK)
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

    /**
     * 播放一列曲目：tracks 为队列，startIndex 为起始曲；
     * apis 按 serverKey 提供各服务器连接（聚合跨服队列用）。
     */
    fun play(context: Context, tracks: List<MediaItem>, startIndex: Int,
             apis: Map<String, EmbyApi>, shuffleFirst: Boolean = false) {
        if (tracks.isEmpty()) return
        this.apis = apis
        queue = tracks
        if (shuffleFirst) shuffle = true
        ensurePlayer(context)
        playIndex(startIndex.coerceIn(0, tracks.lastIndex))
    }

    fun playIndex(index: Int) {
        val exo = player ?: return
        val track = queue.getOrNull(index) ?: return
        val api = apis[track.serverKey] ?: apis.values.firstOrNull() ?: return
        reportStopped()
        currentIndex = index
        error = null
        playSessionId = UUID.randomUUID().toString()
        lastReportAtMs = 0
        exo.setMediaItem(ExoMediaItem.fromUri(api.audioStreamUrl(track.id)))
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
