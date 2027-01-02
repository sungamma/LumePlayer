package app.lumeplayer.player

import android.content.Context
import android.view.SurfaceView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.VideoSize
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.brouken.player.dovi.DoviConvertingExtractorsFactory
import com.brouken.player.dovi.DoviDeviceSupport
import com.brouken.player.dovi.DoviRenderersFactory
import com.brouken.player.dovi.DoviSampleConverter
import app.lumeplayer.data.SharedHttp
import app.lumeplayer.data.SubtitleStyle

/**
 * DV 内核：Media3/ExoPlayer + DV Player 的杜比视界 P7→8.1 实时转换
 *（Extractor 层改写 RPU、丢增强层，见 com.brouken.player.dovi）。
 * 设备不支持 P8 时转换无意义，自动回退普通解码（HDR10 底图）。
 */
class DvEngine(private val context: Context) : PlayerEngine {
    override val kind = EngineKind.DV
    override var onStateChanged: ((Boolean, Boolean) -> Unit)? = null
    override var onEnded: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null
    override var onVideoSize: ((Int, Int, Float, Int) -> Unit)? = null
    override var onSubtitleCues: ((List<Cue>) -> Unit)? = null
    override var onVideoFrameRate: ((Float) -> Unit)? = null

    // 默认字幕只在每部片轨道就绪时自动选一次；用户手动选过（含关闭）后不再干预
    private var autoSubtitleTried = false
    private var userChoseSubtitle = false

    private var player: ExoPlayer? = null
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private var surfaceView: SurfaceView? = null

    override fun attach(surfaceView: SurfaceView) {
        this.surfaceView = surfaceView
        player?.setVideoSurfaceView(surfaceView)
    }

    override fun load(request: PlayRequest) {
        releasePlayer()
        autoSubtitleTried = false
        // 整季记忆关闭字幕 / 外挂字幕走界面叠加层：不自动选内嵌轨
        userChoseSubtitle = request.subtitleOff ||
            request.externalSubtitle != null
        onSubtitleCues?.invoke(emptyList())
        // 与 API 层共用 OkHttp 连接池：复用已与服务器建好的连接起播
        val dataSourceFactory = OkHttpDataSource.Factory(SharedHttp.serverClient)
            .setUserAgent(request.headers["User-Agent"] ?: "LumePlayer")
            .setDefaultRequestProperties(request.headers)
        val extractorsFactory = if (DoviDeviceSupport.get().isConversionUseful()) {
            DoviConvertingExtractorsFactory(
                DefaultExtractorsFactory(),
                DoviSampleConverter.Mode.PROFILE_8_1,
            )
        } else {
            DefaultExtractorsFactory()
        }
        // 4K 杜比码率极高：默认缓冲（50 秒）内存占用过大易被系统杀掉，
        // 收紧缓冲窗口并给目标缓冲字节数封顶。局域网起播更激进，
        // 远程保守（见 PlaybackTuningLogic）。
        val playerSettings = app.lumeplayer.data.PlayerSettings(context)
        val buffer = PlaybackTuningLogic.scaleDvBuffer(
            PlaybackTuningLogic.dvBuffer(
                PlaybackTuningLogic.isLanUrl(request.url)),
            playerSettings.bufferTier)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(buffer.minBufferMs, buffer.maxBufferMs,
                buffer.bufferForPlaybackMs,
                buffer.bufferForPlaybackAfterRebufferMs)
            .setTargetBufferBytes(64 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val meter = DefaultBandwidthMeter.Builder(context).build()
        bandwidthMeter = meter
        // A9 音频直通：开=按设备/HDMI 报告能力直通（不支持自动解码
        // 兜底，含 NextLib FFmpeg）；关=强制本机解码（见工厂）
        PlaybackLog.log("dv audio passthrough=${request.audioPassthrough} " +
            "capabilities=" + runCatching {
                androidx.media3.exoplayer.audio.AudioCapabilities
                    .getCapabilities(context).toString()
            }.getOrDefault("unknown"))
        val exo = ExoPlayer.Builder(context,
            DoviRenderersFactory(context, false, request.audioPassthrough,
                playerSettings.preferHardwareDecode))
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
            .setLoadControl(loadControl)
            .setBandwidthMeter(meter)
            .build()
        if (request.subtitleOff || request.externalSubtitle != null) {
            exo.trackSelectionParameters = exo.trackSelectionParameters
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        exo.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
        exo.setWakeMode(C.WAKE_MODE_NETWORK)
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                onStateChanged?.invoke(isPlaying, exo.playbackState == Player.STATE_BUFFERING)
            }
            override fun onPlaybackStateChanged(state: Int) {
                onStateChanged?.invoke(exo.isPlaying, state == Player.STATE_BUFFERING)
                if (state == Player.STATE_ENDED) onEnded?.invoke()
            }
            override fun onPlayerError(error: PlaybackException) {
                PlaybackLog.log("dv error code=${error.errorCode} " +
                    "name=${error.errorCodeName} pos=${exo.currentPosition}")
                onError?.invoke("杜比内核播放出错（${error.errorCodeName}），" +
                    "可重试或换一部片子确认")
            }
            override fun onCues(cueGroup: CueGroup) {
                // Media3 不自渲染字幕：把当前 cue（文本/PGS 位图）交给界面叠加层画
                onSubtitleCues?.invoke(cueGroup.cues)
            }
            override fun onTracksChanged(tracks: Tracks) {
                maybeAutoSelectSubtitle(tracks)
                // A9：视频轨帧率报给界面做帧率匹配（元数据缺失时兜底）
                tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
                    ?.let { group ->
                        for (ti in 0 until group.length) {
                            val fps = group.getTrackFormat(ti).frameRate
                            if (fps > 0f) {
                                onVideoFrameRate?.invoke(fps); break
                            }
                        }
                    }
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                PlaybackLog.log("dv videoSize=${videoSize.width}x${videoSize.height} " +
                    "par=${videoSize.pixelWidthHeightRatio} rot=${videoSize.unappliedRotationDegrees}")
                onVideoSize?.invoke(videoSize.width, videoSize.height,
                    videoSize.pixelWidthHeightRatio, videoSize.unappliedRotationDegrees)
            }
        })
        surfaceView?.let { exo.setVideoSurfaceView(it) }
        exo.setMediaItem(MediaItem.fromUri(request.url))
        exo.prepare()
        if (request.startPositionMs > 0) exo.seekTo(request.startPositionMs)
        exo.playWhenReady = true
        player = exo
    }

    override fun play() { player?.play() }
    override fun pause() { player?.pause() }
    override fun seekTo(positionMs: Long) { player?.seekTo(positionMs.coerceAtLeast(0)) }
    override fun setSpeed(speed: Float) { player?.setPlaybackSpeed(speed) }
    override fun positionMs(): Long = player?.currentPosition?.coerceAtLeast(0) ?: 0
    override fun durationMs(): Long = player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0
    override fun isPlaying(): Boolean = player?.isPlaying == true
    // 带宽估算 bit/s 换算字节/秒（缓冲提示显示下载速度）
    override fun downloadSpeedBps(): Long =
        (bandwidthMeter?.bitrateEstimate ?: 0L) / 8

    override fun audioTracks(): List<TrackOption> = tracksOfType(C.TRACK_TYPE_AUDIO)
    override fun subtitleTracks(): List<TrackOption> = tracksOfType(C.TRACK_TYPE_TEXT)

    private fun tracksOfType(type: Int): List<TrackOption> {
        val tracks = player?.currentTracks ?: return emptyList()
        val out = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { gi, group ->
            if (group.type != type) return@forEachIndexed
            for (ti in 0 until group.length) {
                val format = group.getTrackFormat(ti)
                val label = format.label ?: listOfNotNull(format.language, format.codecs)
                    .joinToString(" ").ifBlank { "轨道 ${out.size + 1}" }
                out += TrackOption("$gi:$ti", label, format.language,
                    selected = group.isTrackSelected(ti),
                    codec = format.codecs,
                    channels = format.channelCount.takeIf { it > 0 })
            }
        }
        return out
    }

    override fun selectAudioTrack(id: String) = selectTrack(id, C.TRACK_TYPE_AUDIO)
    override fun selectSubtitleTrack(id: String?) {
        userChoseSubtitle = true
        val exo = player ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, id == null).build()
        if (id != null) selectTrack(id, C.TRACK_TYPE_TEXT)
        else onSubtitleCues?.invoke(emptyList())
    }

    /**
     * Media3 默认不一定选中字幕轨道。轨道就绪后若还没有字幕被选中，
     * 按 SubtitleLogic 选中文/默认标记轨道（与 mpv 默认行为对齐）；
     * 已有选中或用户手动选过则不干预。
     */
    private fun maybeAutoSelectSubtitle(tracks: Tracks) {
        if (autoSubtitleTried || userChoseSubtitle) return
        val entries = mutableListOf<Triple<Int, Int, SubtitleLogic.Candidate>>()
        var anySelected = false
        tracks.groups.forEachIndexed { gi, group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (ti in 0 until group.length) {
                if (group.isTrackSelected(ti)) anySelected = true
                val format = group.getTrackFormat(ti)
                entries += Triple(gi, ti, SubtitleLogic.Candidate(
                    language = format.language,
                    isDefault = format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0,
                ))
            }
        }
        if (entries.isEmpty()) return // 轨道还没就绪，等下一次 onTracksChanged
        autoSubtitleTried = true
        if (anySelected) return
        val pick = SubtitleLogic.pickDefaultIndex(entries.map { it.third })
        if (pick < 0) return
        val (gi, ti, _) = entries[pick]
        PlaybackLog.log("dv auto subtitle track=$gi:$ti lang=${entries[pick].third.language}")
        player?.let { exo ->
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        }
        selectTrack("$gi:$ti", C.TRACK_TYPE_TEXT)
    }

    private fun selectTrack(id: String, type: Int) {
        val exo = player ?: return
        val (gi, ti) = id.split(":").mapNotNull { it.toIntOrNull() }
            .takeIf { it.size == 2 } ?: return
        val group = exo.currentTracks.groups.getOrNull(gi) ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, ti))
            .build()
    }

    private fun releasePlayer() { player?.release(); player = null }
    override fun loadExternalSubtitle(subtitle: ExternalSubtitle) {
        // DV 外挂字幕由界面下载解析后叠加渲染（样式/延迟双向可调），
        // 这里只关掉内嵌文本轨，避免两层字幕重叠
        userChoseSubtitle = true
        player?.let { exo ->
            exo.trackSelectionParameters = exo.trackSelectionParameters
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        onSubtitleCues?.invoke(emptyList())
        PlaybackLog.log("dv external subtitle overlay ${subtitle.label}")
    }

    // DV 样式/延迟由界面 SubtitleView 与外挂叠加层应用，引擎无需动作
    override fun setSubtitleStyle(style: SubtitleStyle) = Unit
    override fun setSubtitleDelayMs(delayMs: Long) = Unit

    override fun captureScreenshot(file: java.io.File,
                                   callback: (Boolean) -> Unit) {
        val view = surfaceView
        if (view == null || view.width <= 0 || view.height <= 0 ||
            android.os.Build.VERSION.SDK_INT < 26) {
            callback(false); return
        }
        runCatching {
            val bitmap = android.graphics.Bitmap.createBitmap(
                view.width, view.height,
                android.graphics.Bitmap.Config.ARGB_8888)
            val handler = android.os.Handler(
                android.os.Looper.getMainLooper())
            android.view.PixelCopy.request(view, bitmap, { result ->
                if (result != android.view.PixelCopy.SUCCESS) {
                    callback(false)
                } else {
                    Thread {
                        val ok = runCatching {
                            file.parentFile?.mkdirs()
                            file.outputStream().use { out ->
                                bitmap.compress(
                                    android.graphics.Bitmap.CompressFormat.PNG,
                                    100, out)
                            }
                            file.length() > 0
                        }.getOrDefault(false)
                        handler.post { callback(ok) }
                    }.start()
                }
            }, handler)
        }.onFailure { callback(false) }
    }

    override fun release() {
        releasePlayer(); surfaceView = null
        onSubtitleCues?.invoke(emptyList())
    }
}
