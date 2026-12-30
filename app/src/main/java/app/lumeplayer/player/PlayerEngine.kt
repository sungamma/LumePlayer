package app.lumeplayer.player

import android.content.Context
import android.view.SurfaceView
import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.MediaSource

enum class EngineKind { MPV, DV }

data class TrackOption(val id: String, val label: String, val language: String? = null)

data class PlayRequest(
    val url: String,
    val headers: Map<String, String>,
    val title: String,
    val startPositionMs: Long = 0,
)

/**
 * 统一播放引擎抽象：上层界面只面对此接口。
 * - MPV：普通片子（字幕/音轨/倍速齐全）
 * - DV：Media3 + DV Player 的 P7→8.1 转换，杜比视界片子
 * 弹幕接口预留（Phase 2 接入 mpv 引擎上方叠加层）。
 */
interface PlayerEngine {
    val kind: EngineKind
    var onStateChanged: ((playing: Boolean, buffering: Boolean) -> Unit)?
    var onEnded: (() -> Unit)?
    var onError: ((String) -> Unit)?
    /** 视频尺寸变化（宽, 高, 像素宽高比, 旋转角度），界面据此保持比例。 */
    var onVideoSize: ((Int, Int, Float, Int) -> Unit)?

    fun attach(surfaceView: SurfaceView)
    fun load(request: PlayRequest)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun positionMs(): Long
    fun durationMs(): Long
    fun isPlaying(): Boolean
    fun audioTracks(): List<TrackOption>
    fun subtitleTracks(): List<TrackOption>
    fun selectAudioTrack(id: String)
    fun selectSubtitleTrack(id: String?) // null = 关闭字幕
    fun release()
}

object EngineSelector {
    /** 杜比视界走 DV 引擎，其余（含判定不到）走 mpv。 */
    fun select(source: MediaSource?): EngineKind =
        if (DolbyVision.isDolbyVision(source)) EngineKind.DV else EngineKind.MPV

    fun create(context: Context, kind: EngineKind): PlayerEngine = when (kind) {
        EngineKind.DV -> DvEngine(context)
        EngineKind.MPV -> MpvEngine(context)
    }
}
