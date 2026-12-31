package app.lumeplayer.player

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A9 帧率匹配 + 音频直通纯逻辑（可单测，不碰 Android API）：
 * - 帧率：按片源帧率从显示模式里挑整数倍刷新率（24p→24/48/120Hz），
 *   当前刷新率已是整数倍就不切换（免黑屏闪烁）；无合适模式不切换，
 *   绝不为了匹配改分辨率（改分辨率黑屏更久、风险更大）。
 * - 直通：只把设备明确报告支持的编码交给功放/电视解码，
 *   设备不支持的一律本机解码出声，不出现无声。
 */
object FrameRateLogic {

    /** 一个显示模式（Display.Mode 的纯数据镜像）。 */
    data class ModeOption(
        val modeId: Int,
        val physicalWidth: Int,
        val physicalHeight: Int,
        val refreshRate: Float,
    )

    /** 片源帧率是否可信（服务器元数据/引擎报告都可能缺失或离谱）。 */
    fun isUsableFps(fps: Float?): Boolean =
        fps != null && fps.isFinite() && fps in 10f..120f

    /**
     * 刷新率是否为帧率的整数倍（容差 1%：23.976→24Hz、29.97→30Hz、
     * 23.976→119.88Hz 都算；23.976→59.94Hz 是 2.5 倍不算，仍有抖动）。
     */
    fun isIntegerMultiple(refreshRate: Float, fps: Float): Boolean {
        if (!isUsableFps(fps) || refreshRate <= 0f) return false
        val ratio = refreshRate / fps
        val nearest = ratio.roundToInt()
        if (nearest < 1) return false
        return abs(ratio - nearest) / nearest <= 0.01f
    }

    /**
     * 挑要切换到的模式；返回 null 表示不用切（当前已匹配、无合适
     * 模式、帧率未知）。只在与当前模式同分辨率的模式里挑，
     * 优先最小的整数倍刷新率（24p 优先 24Hz 而非 120Hz，
     * 电视原生帧率最稳；25p 在 50Hz 下已匹配则不切）。
     */
    fun pickMode(fps: Float?, modes: List<ModeOption>,
                 current: ModeOption?): ModeOption? {
        if (!isUsableFps(fps) || current == null) return null
        val f = fps!!
        if (isIntegerMultiple(current.refreshRate, f)) return null
        val candidates = modes.filter {
            it.physicalWidth == current.physicalWidth &&
                it.physicalHeight == current.physicalHeight &&
                it.modeId != current.modeId &&
                isIntegerMultiple(it.refreshRate, f) }
        if (candidates.isEmpty()) return null
        // 先比与整数倍的偏差（24.000 优先真 24Hz 而非 23.976Hz），
        // 偏差接近时再选最小刷新率（23.976 优先 23.976 而非 47.952）
        fun deviation(m: ModeOption): Float {
            val ratio = m.refreshRate / f
            return abs(ratio - ratio.roundToInt()) / ratio.roundToInt()
        }
        val minDeviation = candidates.minOf(::deviation)
        return candidates.filter { deviation(it) <= minDeviation + 0.0005f }
            .minByOrNull { it.refreshRate }
    }

    /** 界面/日志文案：23.976 显示 23.976，24.0 显示 24。 */
    fun formatFps(fps: Float): String =
        if (abs(fps - fps.roundToInt()) < 0.01f) "${fps.roundToInt()}"
        else String.format(java.util.Locale.US, "%.3f", fps)
            .trimEnd('0').trimEnd('.')
}

object AudioPassthroughLogic {

    /** 可直通编码：服务器编码名 → mpv audio-spdif 名。 */
    private val spdifNames = linkedMapOf(
        "ac3" to "ac3",
        "eac3" to "eac3",
        "dts" to "dts",
        "dts-hd" to "dts-hd",
        "dtshd" to "dts-hd",
        "truehd" to "truehd",
        "mlp" to "truehd",
    )

    /** 归一编码名（大小写/别名），不可直通的编码返回 null。 */
    fun normalizeCodec(codec: String?): String? =
        spdifNames[codec?.trim()?.lowercase()]

    fun isPassthroughCodec(codec: String?): Boolean =
        normalizeCodec(codec) != null

    /**
     * mpv audio-spdif 参数：开关开且设备报告支持的编码才列入；
     * 开关关或设备一个都不支持时返回空串（mpv 本机解码出声）。
     * [deviceCodecs] 为设备报告的编码名（已归一或原始名均可）。
     */
    fun mpvSpdif(enabled: Boolean, deviceCodecs: Collection<String>): String {
        if (!enabled) return ""
        val supported = deviceCodecs.mapNotNull { normalizeCodec(it) }.toSet()
        // 固定顺序输出，日志/测试可预期
        return listOf("ac3", "eac3", "dts", "dts-hd", "truehd")
            .filter { it in supported }.joinToString(",")
    }

    /** 当前音轨在直通开关下实际走哪条路（界面说明/日志用）。 */
    fun describe(enabled: Boolean, codec: String?,
                 deviceCodecs: Collection<String>): String {
        val normalized = normalizeCodec(codec)
            ?: return "本机解码（该编码不直通）"
        if (!enabled) return "本机解码（直通未开启）"
        val supported = deviceCodecs.mapNotNull { normalizeCodec(it) }.toSet()
        return if (normalized in supported) "直通功放/电视解码"
        else "本机解码（设备未报告支持该编码直通）"
    }
}
