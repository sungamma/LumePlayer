package app.lumeplayer.player

import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.Ticks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
) {
    val playSessionId: String = UUID.randomUUID().toString().replace("-", "")
    private var job: Job? = null
    @Volatile private var lastPositionMs: Long = 0

    fun start(engine: PlayerEngine) {
        scope.launch(Dispatchers.IO) {
            runCatching { api.reportPlaying(itemId, mediaSourceId, 0, playSessionId) }
        }
        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(10_000)
                val pos = engine.positionMs()
                if (pos > 0) lastPositionMs = pos
                runCatching {
                    api.reportProgress(itemId, mediaSourceId,
                        Ticks.msToTicks(lastPositionMs), playSessionId, !engine.isPlaying())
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
