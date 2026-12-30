package app.lumeplayer.player

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.jdtech.mpv.MPVLib
import org.json.JSONArray

/**
 * mpv 内核：libmpv（io.github.midasvo:libmpv，GPL-3.0-or-later）。
 * 普通片子走这里，保留内嵌/外挂字幕、音轨切换、倍速。
 * 注意 mpv 0.42 的 http(s) 默认走 libcurl 且校验 TLS：Emby 多为局域网 http，
 * https 自签场景后续需补 CA 处理（见 README 已知限制）。
 */
class MpvEngine(private val context: Context) : PlayerEngine {
    override val kind = EngineKind.MPV
    override var onStateChanged: ((Boolean, Boolean) -> Unit)? = null
    override var onEnded: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null

    private var mpv: MPVLib? = null
    private var surfaceView: SurfaceView? = null
    private var pendingRequest: PlayRequest? = null

    private val observer = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            // MPV_EVENT_END_FILE = 7, MPV_EVENT_PLAYBACK_RESTART = 21
            if (eventId == 7) onEnded?.invoke()
        }
        override fun eventEndFile(reason: Int, error: Int) {
            if (error != 0) onError?.invoke("mpv 播放错误 ($error)")
        }
        override fun eventProperty(property: String) { notifyState() }
        override fun eventProperty(property: String, value: Long) { notifyState() }
        override fun eventProperty(property: String, value: Double) { notifyState() }
        override fun eventProperty(property: String, value: Boolean) { notifyState() }
        override fun eventProperty(property: String, value: String) { notifyState() }
    }

    private fun notifyState() {
        val m = mpv ?: return
        val paused = m.getPropertyBoolean("pause") ?: true
        val buffering = m.getPropertyBoolean("paused-for-cache") ?: false
        onStateChanged?.invoke(!paused, buffering)
    }

    override fun attach(surfaceView: SurfaceView) {
        this.surfaceView = surfaceView
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                ensureMpv()
                mpv?.attachSurface(holder.surface)
                pendingRequest?.let { startLoad(it); pendingRequest = null }
            }
            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) {
                mpv?.setPropertyString("android-surface-size", "${w}x$ht")
            }
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                mpv?.detachSurface()
            }
        })
        if (surfaceView.holder.surface?.isValid == true) {
            ensureMpv(); mpv?.attachSurface(surfaceView.holder.surface)
        }
    }

    private fun ensureMpv() {
        if (mpv != null) return
        val m = MPVLib.create(context)
        m.setOptionString("vo", "gpu")
        m.setOptionString("gpu-context", "android")
        m.setOptionString("hwdec", "mediacodec")
        m.setOptionString("ao", "audiotrack")
        m.setOptionString("keep-open", "yes")
        m.init()
        m.addObserver(observer)
        m.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG.ordinal)
        m.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG.ordinal)
        mpv = m
    }

    override fun load(request: PlayRequest) {
        ensureMpv()
        if (surfaceView?.holder?.surface?.isValid != true) {
            pendingRequest = request; return
        }
        startLoad(request)
    }

    private fun startLoad(request: PlayRequest) {
        val m = mpv ?: return
        val headerFields = request.headers.entries
            .joinToString(",") { "${it.key}: ${it.value}" }
        if (headerFields.isNotBlank()) m.setPropertyString("http-header-fields", headerFields)
        m.setPropertyString("force-media-title", request.title)
        if (request.startPositionMs > 0) {
            m.setPropertyString("start", "+${request.startPositionMs / 1000.0}")
        } else {
            m.setPropertyString("start", "none")
        }
        m.command(arrayOf("loadfile", request.url, "replace"))
        m.setPropertyBoolean("pause", false)
    }

    override fun play() { mpv?.setPropertyBoolean("pause", false) }
    override fun pause() { mpv?.setPropertyBoolean("pause", true) }
    override fun seekTo(positionMs: Long) {
        mpv?.command(arrayOf("seek", (positionMs / 1000.0).toString(), "absolute"))
    }
    override fun setSpeed(speed: Float) { mpv?.setPropertyDouble("speed", speed.toDouble()) }
    override fun positionMs(): Long =
        ((mpv?.getPropertyDouble("time-pos") ?: 0.0) * 1000).toLong().coerceAtLeast(0)
    override fun durationMs(): Long =
        ((mpv?.getPropertyDouble("duration") ?: 0.0) * 1000).toLong().coerceAtLeast(0)
    override fun isPlaying(): Boolean = !(mpv?.getPropertyBoolean("pause") ?: true)

    override fun audioTracks(): List<TrackOption> = tracksOfType("audio")
    override fun subtitleTracks(): List<TrackOption> = tracksOfType("sub")

    private fun tracksOfType(type: String): List<TrackOption> {
        val json = mpv?.getPropertyString("track-list") ?: return emptyList()
        val out = mutableListOf<TrackOption>()
        runCatching {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                if (t.optString("type") != type) continue
                val id = t.optInt("id")
                val label = t.optString("title").ifBlank {
                    listOf(t.optString("lang"), t.optString("codec"))
                        .filter { it.isNotBlank() }.joinToString(" ")
                        .ifBlank { "轨道 $id" }
                }
                out += TrackOption(id.toString(), label, t.optString("lang").ifBlank { null })
            }
        }
        return out
    }

    override fun selectAudioTrack(id: String) { mpv?.setPropertyString("aid", id) }
    override fun selectSubtitleTrack(id: String?) {
        mpv?.setPropertyString("sid", id ?: "no")
    }

    override fun release() {
        mpv?.removeObserver(observer)
        mpv?.command(arrayOf("stop"))
        mpv?.detachSurface()
        mpv?.destroy()
        mpv = null
        surfaceView = null
    }
}
