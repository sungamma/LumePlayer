package app.lumeplayer.ui

/**
 * 画中画（PiP）纯逻辑（无 Android 依赖，可单测）。
 *
 * 播放中切出小窗继续播：控制栏「画中画」按钮手动进入，
 * 播放中按 Home 也自动进入；TV 盒子不启用（遥控器场景不需要）。
 * 小窗宽高比跟随视频比例，但必须落在系统允许范围
 * （约 0.42 ~ 2.39）内，超宽/超高视频钳制到边界。
 */
object PipLogic {

    /** 系统 PiP 宽高比允许范围（Rational 近似边界）。 */
    const val MIN_ASPECT = 0.42f
    const val MAX_ASPECT = 2.39f

    /** 是否应自动进入 PiP：手机 + 正在播放 + 未锁屏。 */
    fun shouldAutoEnter(isTv: Boolean, playing: Boolean,
                        locked: Boolean): Boolean =
        !isTv && playing && !locked

    /**
     * PiP 窗口宽高比（宽/高）：视频比例未知时用 16:9；
     * 超出系统范围钳制，避免 enterPictureInPictureMode 抛异常。
     */
    fun pipAspect(videoAspect: Float?): Float {
        val aspect = videoAspect?.takeIf { it > 0f && !it.isNaN() }
            ?: (16f / 9f)
        return aspect.coerceIn(MIN_ASPECT, MAX_ASPECT)
    }

    /** 宽高比转 Rational 的分子/分母（分母固定 1000 精度足够）。 */
    fun aspectRational(videoAspect: Float?): Pair<Int, Int> {
        val aspect = pipAspect(videoAspect)
        return (aspect * 1000).toInt().coerceAtLeast(1) to 1000
    }
}
