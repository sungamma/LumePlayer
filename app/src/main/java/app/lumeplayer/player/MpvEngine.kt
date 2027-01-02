package app.lumeplayer.player

import android.app.ActivityManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.media3.common.text.Cue
import dev.jdtech.mpv.MPVLib
import org.json.JSONArray
import app.lumeplayer.data.SubtitleStyle
import app.lumeplayer.data.SubtitleStyleLogic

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
    // 显示尺寸（dwidth/dheight，已含旋转与像素比）变化时回调，
    // 界面据此判竖屏/横屏方向并适配画面容器
    override var onVideoSize: ((Int, Int, Float, Int) -> Unit)? = null
    override var onSubtitleCues: ((List<Cue>) -> Unit)? = null // mpv 自渲染字幕，永不回调
    override var onVideoFrameRate: ((Float) -> Unit)? = null

    private var mpv: MPVLib? = null
    private var surfaceView: SurfaceView? = null
    private var pendingRequest: PlayRequest? = null
    private var lastRequest: PlayRequest? = null
    private var autoRetried = false
    private var displayWidth = 0
    private var displayHeight = 0

    private val observer = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            // 不在这里处理 END_FILE(7)：加载失败也会发该事件，
            // 旧逻辑会把失败误判为播完直接退出（表现为「点不开」）。
        }
        override fun eventEndFile(reason: Int, error: Int) {
            // reason: 0=EOF 正常播完, 2=STOP, 3=QUIT, 4=ERROR, 5=REDIRECT
            PlaybackLog.log("mpv endFile reason=$reason error=$error")
            when {
                reason == 0 -> onEnded?.invoke()
                error != 0 || reason == 4 -> {
                    val req = lastRequest
                    // -13 加载失败且几乎瞬间发生：远程 https 反代下多为 libcurl
                    // 证书链校验失败（DV/ExoPlayer 走系统 TLS 正常）。自动重试
                    // 一次并放宽 TLS 校验兜底，避免用户手动重试。
                    if (!autoRetried && req != null && req.url.startsWith("https://")) {
                        autoRetried = true
                        PlaybackLog.log("mpv auto-retry with tls-verify=no")
                        mpv?.setPropertyString("tls-verify", "no")
                        startLoad(req)
                    } else {
                        onError?.invoke("mpv 内核播放出错（错误码 $error），可重试或换一部片子确认")
                    }
                }
            }
        }
        override fun eventProperty(property: String) { notifyState() }
        override fun eventProperty(property: String, value: Long) {
            when (property) {
                "dwidth" -> { displayWidth = value.toInt(); notifyVideoSize() }
                "dheight" -> { displayHeight = value.toInt(); notifyVideoSize() }
                else -> notifyState()
            }
        }
        override fun eventProperty(property: String, value: Double) {
            // A9：容器帧率报给界面做帧率匹配
            if (property == "container-fps" && value > 0) {
                onVideoFrameRate?.invoke(value.toFloat())
            } else notifyState()
        }
        override fun eventProperty(property: String, value: Boolean) {
            // keep-open=yes 时播到片尾只是暂停在最后一帧、文件保持
            // 打开，END_FILE(EOF) 不保证触发，自动连播就等不到结束
            // 回调（真机反馈播完不连播）。eof-reached 是 mpv 官方
            // 的片尾信号：变 true 即播完，与 END_FILE 双路兜底，
            // 界面层有 endedItemId 防重入。
            if (property == "eof-reached") {
                PlaybackLog.log("mpv eof-reached=$value")
                if (value) onEnded?.invoke()
            } else notifyState()
        }
        override fun eventProperty(property: String, value: String) { notifyState() }
    }

    private fun notifyVideoSize() {
        if (displayWidth > 0 && displayHeight > 0) {
            PlaybackLog.log("mpv videoSize=${displayWidth}x$displayHeight")
            // dwidth/dheight 已是旋转后的显示尺寸，par=1、rot=0
            onVideoSize?.invoke(displayWidth, displayHeight, 1f, 0)
        }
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
        runCatching {
            val m = MPVLib.create(context)
                ?: throw IllegalStateException("MPVLib.create 返回空")
            m.setOptionString("vo", "gpu")
            m.setOptionString("gpu-context", "android")
            // 优先硬解（设置→播放→视频）：开=mediacodec-copy
            // （与 vo=gpu 兼容性更好；直通 mediacodec 部分机型黑屏），
            // 关=软件解码（个别片子硬解花屏/卡顿时用，CPU 占用高）
            val playerSettings = app.lumeplayer.data.PlayerSettings(context)
            m.setOptionString("hwdec",
                if (playerSettings.preferHardwareDecode)
                    "mediacodec-copy" else "no")
            m.setOptionString("ao", "audiotrack")
            m.setOptionString("keep-open", "yes")
            m.setOptionString("network-timeout", "30")
            m.setOptionString("cache", "yes")
            // 起播提速：预读按设备内存分档；cache-pause-initial=no
            // 不等缓存攒满就起播，边下边播
            val memInfo = ActivityManager.MemoryInfo()
            (context.getSystemService(Context.ACTIVITY_SERVICE)
                as? ActivityManager)?.getMemoryInfo(memInfo)
            val cache = PlaybackTuningLogic.scaleMpvCache(
                PlaybackTuningLogic.mpvCache(memInfo.totalMem),
                playerSettings.bufferTier)
            m.setOptionString("demuxer-max-bytes",
                cache.demuxerMaxBytes.toString())
            m.setOptionString("demuxer-max-back-bytes",
                cache.demuxerMaxBackBytes.toString())
            m.setOptionString("demuxer-readahead-secs",
                cache.readaheadSecs.toString())
            m.setOptionString("stream-buffer-size",
                cache.streamBufferSize.toString())
            m.setOptionString("cache-pause-initial", "no")
            PlaybackLog.log("mpv cache tier mem=${memInfo.totalMem} " +
                "max=${cache.demuxerMaxBytes}")
            m.init()
            m.addObserver(observer)
            m.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            m.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            m.observeProperty("eof-reached", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            m.observeProperty("dwidth", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            m.observeProperty("dheight", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            m.observeProperty("container-fps", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            mpv = m
            PlaybackLog.log("mpv init ok")
        }.onFailure {
            PlaybackLog.log("mpv init failed: ${it.javaClass.simpleName}: ${it.message}")
            onError?.invoke("mpv 内核初始化失败（${it.javaClass.simpleName}），请把播放日志发回排查")
        }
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
        lastRequest = request
        // mpv 的 http-header-fields 以逗号分隔且无法转义：X-Emby-Authorization
        // 的值本身含逗号，拼进去会把请求头打碎导致服务器 401「点不开」。
        // 直连地址已带 api_key，只传不含逗号的头，UA 走专用选项。
        request.headers["User-Agent"]?.let { m.setPropertyString("user-agent", it) }
        val headerFields = request.headers.entries
            .filter { it.key != "User-Agent" && !it.value.contains(',') &&
                !it.value.contains('\n') }
            .joinToString(",") { "${it.key}: ${it.value}" }
        if (headerFields.isNotBlank()) m.setPropertyString("http-header-fields", headerFields)
        PlaybackLog.log("mpv loadfile headers=${headerFields.substringBefore(':')}...")
        // A9 音频直通：只把设备（HDMI/功放等输出）明确报告支持的
        // 编码写进 audio-spdif；开关关/设备不支持时空串=本机解码，
        // 不无声。每次 loadfile 前设置，切集/改设置下次起播生效。
        val spdif = AudioPassthroughLogic.mpvSpdif(
            request.audioPassthrough, deviceAudioCodecs())
        runCatching { m.setPropertyString("audio-spdif", spdif) }
            .onFailure { PlaybackLog.log("mpv audio-spdif set failed: ${it.message}") }
        PlaybackLog.log("mpv audio passthrough=${request.audioPassthrough} " +
            "spdif=${spdif.ifBlank { "(decode)" }}")
        // 服务器线路代理：mpv http-proxy 只支持 HTTP 代理，
        // SOCKS 时置空直连（DV/音乐/API 仍走 SOCKS）；每次
        // 起播前设置，改代理下次起播生效
        runCatching {
            m.setPropertyString("http-proxy",
                app.lumeplayer.data.ProxyLogic
                    .mpvProxyUrl(app.lumeplayer.data.SharedHttp
                        .serverProxy) ?: "")
        }.onFailure {
            PlaybackLog.log("mpv http-proxy set failed: ${it.message}")
        }
        m.setPropertyString("force-media-title", request.title)
        if (request.startPositionMs > 0) {
            m.setPropertyString("start", "+${request.startPositionMs / 1000.0}")
        } else {
            m.setPropertyString("start", "none")
        }
        m.command(arrayOf("loadfile", request.url, "replace"))
        applySubtitleStyle(request.subtitleStyle)
        m.setPropertyDouble("sub-delay", request.subtitleDelayMs / 1000.0)
        if (request.subtitleOff) m.setPropertyString("sid", "no")
        request.externalSubtitle?.let { sub ->
            // sub-add select：挂上并立即选中；URL 带 api_key，本地文件传路径
            m.command(arrayOf("sub-add", sub.location, "select",
                sub.label, sub.language ?: ""))
            PlaybackLog.log("mpv sub-add ${sub.label}")
        }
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
    override fun downloadSpeedBps(): Long =
        mpv?.getPropertyDouble("cache-speed")?.toLong()
            ?.coerceAtLeast(0) ?: 0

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
                out += TrackOption(id.toString(), label,
                    t.optString("lang").ifBlank { null },
                    selected = t.optBoolean("selected", false),
                    codec = t.optString("codec").ifBlank { null },
                    channels = t.optInt("demux-channel-count")
                        .takeIf { it > 0 }
                        ?: t.optInt("audio-channels").takeIf { it > 0 })
            }
        }
        return out
    }

    override fun selectAudioTrack(id: String) { mpv?.setPropertyString("aid", id) }
    override fun selectSubtitleTrack(id: String?) {
        mpv?.setPropertyString("sid", id ?: "no")
    }

    override fun loadExternalSubtitle(subtitle: ExternalSubtitle) {
        mpv?.command(arrayOf("sub-add", subtitle.location, "select",
            subtitle.label, subtitle.language ?: ""))
        PlaybackLog.log("mpv sub-add ${subtitle.label}")
    }

    override fun setSubtitleStyle(style: SubtitleStyle) =
        applySubtitleStyle(style)

    private fun applySubtitleStyle(style: SubtitleStyle) {
        val m = mpv ?: return
        val s = SubtitleStyleLogic.normalize(style)
        m.setPropertyString("sub-font-size",
            SubtitleStyleLogic.mpvFontSize(s.sizeIndex).toString())
        m.setPropertyString("sub-color", SubtitleStyleLogic.mpvColor(
            SubtitleStyleLogic.colorValues[s.colorIndex]))
        m.setPropertyString("sub-back-color",
            SubtitleStyleLogic.mpvBackgroundColor(s.backgroundIndex))
        m.setPropertyString("sub-border-color", "#FF000000")
        m.setPropertyString("sub-pos",
            SubtitleStyleLogic.mpvSubPositions[s.positionIndex].toString())
    }

    override fun setSubtitleDelayMs(delayMs: Long) {
        mpv?.setPropertyDouble("sub-delay",
            SubtitleStyleLogic.clampDelayMs(delayMs) / 1000.0)
    }

    /** 设备输出报告支持的直通编码名（HDMI 功放/电视/回音壁）。 */
    private fun deviceAudioCodecs(): List<String> = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE)
            as? AudioManager ?: return emptyList()
        val names = mapOf(
            AudioFormat.ENCODING_AC3 to "ac3",
            AudioFormat.ENCODING_E_AC3 to "eac3",
            AudioFormat.ENCODING_E_AC3_JOC to "eac3",
            AudioFormat.ENCODING_DTS to "dts",
            AudioFormat.ENCODING_DTS_HD to "dts-hd",
            AudioFormat.ENCODING_DOLBY_TRUEHD to "truehd",
        )
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .flatMap { it.encodings.toList() }
            .mapNotNull { names[it] }.distinct()
    }.getOrDefault(emptyList())

    override fun captureScreenshot(file: java.io.File,
                                   callback: (Boolean) -> Unit) {
        val m = mpv
        if (m == null) { callback(false); return }
        runCatching {
            file.parentFile?.mkdirs()
            if (file.exists()) file.delete()
            // video=只截画面不带字幕/界面；截图文件异步落盘，轮询等它
            m.command(arrayOf("screenshot-to-file",
                file.absolutePath, "video"))
        }.onFailure { callback(false); return }
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var waitedMs = 0
        fun check() {
            if (file.exists() && file.length() > 0) {
                callback(true)
            } else if (waitedMs >= 3000) {
                callback(false)
            } else {
                waitedMs += 150
                handler.postDelayed({ check() }, 150)
            }
        }
        handler.postDelayed({ check() }, 150)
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
