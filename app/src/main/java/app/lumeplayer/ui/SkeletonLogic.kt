package app.lumeplayer.ui

/**
 * 骨架屏纯逻辑：延迟显示防闪现、网格列数与真实 Adaptive 网格一致、
 * 呼吸透明度曲线。骨架形状在 Components 按各页真实排版绘制。
 */
object SkeletonLogic {
    /** 加载快于此时长直接出内容，不闪骨架。 */
    const val DELAY_MS = 250L

    fun shouldShowSkeleton(elapsedMs: Long): Boolean =
        elapsedMs >= DELAY_MS

    /**
     * 与 GridCells.Adaptive(minCell) 相同列数：
     * 每列至少 minCellDp，列间距 spacingDp，装得下几列算几列。
     */
    fun columnsForWidth(widthDp: Float, minCellDp: Float,
                        spacingDp: Float): Int {
        if (widthDp <= 0f || minCellDp <= 0f) return 1
        return ((widthDp + spacingDp) / (minCellDp + spacingDp))
            .toInt().coerceAtLeast(1)
    }

    /** 呼吸透明度：phase 0..1 三角波，0.45..0.8 平缓往返。 */
    fun pulseAlpha(phase: Float): Float {
        val p = phase.coerceIn(0f, 1f)
        val tri = if (p < 0.5f) p * 2f else (1f - p) * 2f
        return 0.45f + tri * 0.35f
    }
}
