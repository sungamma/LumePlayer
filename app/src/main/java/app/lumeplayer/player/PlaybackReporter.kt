package app.lumeplayer.player

import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.Ticks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * 进度上报：开始/周期（10 秒）/停止时上报 Emby；
 * 接近片尾（≥90% 或剩余 <30 秒）标记已看；无有效位置不清零进度。
 */
class PlaybackReporter(
    private val api: EmbyApi,
    private val itemId: String,
    private val mediaSourceId: String?,
    private val scope: CoroutineScope,
    serverPlaySessionId: String? = null,
) {
    // 优先用 PlaybackInfo 协商到的服务器会话 ID（与原版一致），没有才自生成
    val playSessionId: String = serverPlaySessionId?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString().replace("-", "")
    private var job: Job? = null
    @Volatile private var lastPositionMs: Long = 0

    fun start(engine: PlayerEngine) {
        scope.launch(Dispatchers.IO) {
            runCatching { api.reportPlaying(itemId, mediaSourceId, 0, playSessionId) }
        }
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(10_000)
                // ExoPlayer 只能在主线程访问：在 IO 线程读 positionMs 会抛
                // IllegalStateException 且未被捕获，约 10~20 秒后直接崩掉播放。
                val state = runCatching {
                    withContext(Dispatchers.Main) {
                        engine.positionMs() to engine.isPlaying()
                    }
                }.getOrNull() ?: continue
                if (state.first > 0) lastPositionMs = state.first
                // 上报失败静默退避重试一次（远程服务器偶发连接重置），
                // 不抛异常、不影响播放；连续失败也只记日志等下个周期。
                val ok = runCatching {
                    api.reportProgress(itemId, mediaSourceId,
                        Ticks.msToTicks(lastPositionMs), playSessionId, !state.second)
                }.isSuccess
                if (!ok) {
                    delay(2_000)
                    runCatching {
                        api.reportProgress(itemId, mediaSourceId,
                            Ticks.msToTicks(lastPositionMs), playSessionId, !state.second)
                    }.onFailure {
                        PlaybackLog.log("reportProgress failed after retry: ${it.javaClass.simpleName}")
                    }
                }
            }
        }
    }

    fun stop(engine: PlayerEngine) {
        job?.cancel(); job = null
        val pos = engine.positionMs().takeIf { it > 0 } ?: lastPositionMs
        val duration = engine.durationMs()
        scope.launch(Dispatchers.IO) {
            runCatching {
                api.reportStopped(itemId, mediaSourceId, Ticks.msToTicks(pos), playSessionId)
            }
            if (duration > 0 && (pos >= duration * 0.9 || duration - pos < 30_000)) {
                runCatching { api.markPlayed(itemId) }
            }
        }
    }
}
