package app.lumeplayer.data

/**
 * TV 显示适配纯逻辑（参照 Google TV 官方 overscan 安全边距思路）：
 * 画面边距按屏幕宽高百分比内缩，老电视裁边时调大；默认 2%
 * （与此前固定边距接近）。TV 字号三档只放大文字不改布局尺寸。
 */
object DisplayLogic {
    const val DEFAULT_OVERSCAN_PERCENT = 2
    const val MAX_OVERSCAN_PERCENT = 5
    val OVERSCAN_OPTIONS = listOf(0, 1, 2, 3, 4, 5)

    fun clampOverscan(percent: Int): Int =
        percent.coerceIn(0, MAX_OVERSCAN_PERCENT)

    /** 边距 dp = 屏幕对应边长 dp × 百分比。 */
    fun paddingDp(screenDp: Float, percent: Int): Float =
        screenDp * clampOverscan(percent) / 100f

    val FONT_TIER_LABELS = listOf("标准", "大", "特大")
    private val FONT_SCALES = listOf(1f, 1.15f, 1.3f)

    fun clampFontTier(index: Int): Int =
        index.coerceIn(0, FONT_SCALES.lastIndex)

    fun fontScale(index: Int): Float = FONT_SCALES[clampFontTier(index)]
}
