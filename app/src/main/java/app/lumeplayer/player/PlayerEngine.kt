package app.lumeplayer.player

import android.content.Context
import android.view.SurfaceView
import androidx.media3.common.text.Cue
import app.lumeplayer.data.DolbyVision
import app.lumeplayer.data.MediaSource
import app.lumeplayer.data.SubtitleStyle

enum class EngineKind { MPV, DV }

data class TrackOption(
    val id: String,
    val label: String,
    val language: String? = null,
    /** 是否为当前正在用的轨道（对话框标 ✓ 用），两引擎都如实填充。 */
    val selected: Boolean = false,
    /** 音轨编码/声道（整剧音轨记忆跨集匹配用；字幕轨可为空）。 */
    val codec: String? = null,
    val channels: Int? = null,
)

/** 外挂字幕来源：服务器下载地址或本地文件路径，format 如 srt/ass/vtt。 */
data class ExternalSubtitle(
    val location: String,
    val label: String,
    val language: String? = null,
    val format: String? = null,
)

data class PlayRequest(
    val url: String,
    val headers: Map<String, String>,
    val title: String,
    val startPositionMs: Long = 0,
    /** 整季记忆命中的服务器外挂字幕，加载时自动挂上（mpv 原生加载）。 */
    val externalSubtitle: ExternalSubtitle? = null,
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val subtitleDelayMs: Long = 0,
    /** 整季记忆为关闭字幕时，加载后不自动选字幕轨。 */
    val subtitleOff: Boolean = false,
    /** A9 音频直通开关（默认关）：开才允许原码流交功放/电视解码。 */
    val audioPassthrough: Boolean = false,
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
    /**
     * 当前字幕 cue（文本字幕与 PGS 位图字幕都在内），界面用 SubtitleView 叠加渲染。
     * 只有 DV 内核回调（Media3 不自渲染字幕，必须由界面画）；mpv 自渲染，永不回调。
     * 空列表表示当前无字幕显示（关字幕/换片/释放时也会回调空列表清屏）。
     */
    var onSubtitleCues: ((List<Cue>) -> Unit)?
    /** 片源帧率（A9 帧率匹配）：引擎探到后回调，服务器元数据缺失时兜底。 */
    var onVideoFrameRate: ((Float) -> Unit)?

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
    /** 加载外挂字幕并选中（mpv sub-add；DV 由界面下载解析叠加，此处关内嵌轨）。 */
    fun loadExternalSubtitle(subtitle: ExternalSubtitle)
    /** 字幕样式即时生效（mpv 属性；DV 由界面 SubtitleView 应用）。 */
    fun setSubtitleStyle(style: SubtitleStyle)
    /** 字幕延迟（毫秒，正=晚出；mpv sub-delay，DV 界面叠加层偏移）。 */
    fun setSubtitleDelayMs(delayMs: Long)
    /** 当前下载速度（字节/秒），未知返回 0；缓冲提示显示用。 */
    fun downloadSpeedBps(): Long = 0
    /**
     * 播放截图：把当前画面写到 file（PNG），结果回调。
     * mpv 走 screenshot-to-file，DV 走 PixelCopy；
     * 受保护内容/画面未就绪时回调 false，不崩。
     */
    fun captureScreenshot(file: java.io.File,
                          callback: (Boolean) -> Unit) = callback(false)
    fun release()
}

/**
 * 默认字幕选择（纯逻辑，可单测）：与 mpv 的 sid=auto 思路一致，
 * 优先中文轨道，其次容器标记为默认（default flag）的轨道，
 * 都没有就不强选（避免默认蹦出英文等非预期字幕），用户可在字幕菜单手动选。
 */
object SubtitleLogic {
    data class Candidate(val language: String?, val isDefault: Boolean)

    private val chineseLanguages = setOf(
        "zh", "chi", "zho", "cmn", "yue", "chs", "cht",
    )

    fun isChinese(language: String?): Boolean {
        val lang = language?.trim()?.lowercase() ?: return false
        return lang in chineseLanguages || lang.startsWith("zh-") || lang.startsWith("zh_")
    }

    /** 返回应默认选中的下标；无合适轨道返回 -1。 */
    fun pickDefaultIndex(candidates: List<Candidate>): Int {
        val chinese = candidates.indexOfFirst { isChinese(it.language) }
        if (chinese >= 0) return chinese
        return candidates.indexOfFirst { it.isDefault }
    }
}

/** 轨道对话框选中态（纯逻辑，可单测）。 */
object TrackSelectionLogic {
    fun displayLabel(label: String, selected: Boolean): String =
        if (selected) "✓ $label" else label

    /** 字幕轨道一条都没选中 = 当前是「关闭字幕」状态。 */
    fun subtitleOffSelected(subtitleTracks: List<TrackOption>): Boolean =
        subtitleTracks.none { it.selected }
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
