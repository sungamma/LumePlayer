package app.lumeplayer.player

import android.content.Context
import android.view.SurfaceView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.brouken.player.dovi.DoviConvertingExtractorsFactory
import com.brouken.player.dovi.DoviDeviceSupport
import com.brouken.player.dovi.DoviRenderersFactory
import com.brouken.player.dovi.DoviSampleConverter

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

    private var player: ExoPlayer? = null
    private var surfaceView: SurfaceView? = null

    override fun attach(surfaceView: SurfaceView) {
        this.surfaceView = surfaceView
        player?.setVideoSurfaceView(surfaceView)
    }

    override fun load(request: PlayRequest) {
        releasePlayer()
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(request.headers["User-Agent"] ?: "LumePlayer")
            .setDefaultRequestProperties(request.headers)
            .setAllowCrossProtocolRedirects(true)
        val extractorsFactory = if (DoviDeviceSupport.get().isConversionUseful()) {
            DoviConvertingExtractorsFactory(
                DefaultExtractorsFactory(),
                DoviSampleConverter.Mode.PROFILE_8_1,
            )
        } else {
            DefaultExtractorsFactory()
        }
        val exo = ExoPlayer.Builder(context, DoviRenderersFactory(context, false))
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
            .build()
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                onStateChanged?.invoke(isPlaying, exo.playbackState == Player.STATE_BUFFERING)
            }
            override fun onPlaybackStateChanged(state: Int) {
                onStateChanged?.invoke(exo.isPlaying, state == Player.STATE_BUFFERING)
                if (state == Player.STATE_ENDED) onEnded?.invoke()
            }
            override fun onPlayerError(error: PlaybackException) {
                onError?.invoke(error.message ?: "播放失败")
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
                out += TrackOption("$gi:$ti", label, format.language)
            }
        }
        return out
    }

    override fun selectAudioTrack(id: String) = selectTrack(id, C.TRACK_TYPE_AUDIO)
    override fun selectSubtitleTrack(id: String?) {
        val exo = player ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, id == null).build()
        if (id != null) selectTrack(id, C.TRACK_TYPE_TEXT)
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
    override fun release() { releasePlayer(); surfaceView = null }
}
