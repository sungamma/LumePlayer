package app.lumeplayer.ui

/**
 * 首页焦点联动背景（A4，参照 Netflix/Disney+ billboard、tvOS 焦点
 * 背景思路自行实现）的纯逻辑：
 * - 只在 TV 上生效，手机触摸不触发、排版不变；
 * - 默认跟随「动画增强」：从未手动选过时与动画增强同开同关，
 *   动画增强在低性能设备默认关，所以低性能盒子默认也关；
 *   用户在设置里手动拨过后以手动选择为准；
 * - 焦点停留满 DWELL_MS 才切换背景，快速移动（防抖）不频繁切换；
 * - 切换前预载当前图、并预取同行相邻条目的图进缓存，
 *   焦点慢慢挪时背景图已在缓存里，淡入不闪白/不闪占位色块。
 */
object HomeBackdropLogic {

    /** 焦点停留多久后背景才跟随（毫秒）。 */
    const val DWELL_MS = 300L

    /** 背景交叉淡入时长（毫秒，动画增强开时）。 */
    const val FADE_MS = 450

    /** 预取同行左右各几个条目的背景图。 */
    const val PRELOAD_RADIUS = 2

    /** 背景图请求宽度（TV 全屏背景，1280 足够且省解码）。 */
    const val BACKDROP_WIDTH = 1280

    /**
     * 生效值：手动选择（非 null）优先；没选过跟随动画增强
     * （动画增强本身已含低性能设备默认关的启发式）。
     */
    fun resolveEnabled(stored: Boolean?, animationEnhanced: Boolean): Boolean =
        stored ?: animationEnhanced

    /** 是否跟踪焦点：只有 TV 且开关开时；手机永远不触发。 */
    fun shouldTrack(isTv: Boolean, enabled: Boolean): Boolean =
        isTv && enabled

    /**
     * 淡入时长：动画增强关时直接切换不淡入（与动画增强联动，
     * 手动强开背景的低性能设备也不跑淡入动画）。
     */
    fun fadeMs(animationEnhanced: Boolean): Int =
        if (animationEnhanced) FADE_MS else 0

    /**
     * 停留防抖判定：候选条目与当前已显示的不同、且焦点已在
     * 候选上停留满 DWELL_MS，才允许切换背景。快速划过一排
     * 海报时每个候选停留都不满，背景保持不动不闪烁。
     */
    fun shouldSwitch(displayedKey: String?, candidateKey: String?,
                     dwellElapsedMs: Long): Boolean =
        candidateKey != null && candidateKey != displayedKey &&
            dwellElapsedMs >= DWELL_MS

    /**
     * 同行预取下标：以当前焦点为中心、左右各 radius 个，
     * 按距离由近到远（先预取最可能移到的相邻条目），
     * 不含中心本身、不越界。
     */
    fun preloadIndices(center: Int, size: Int,
                       radius: Int = PRELOAD_RADIUS): List<Int> {
        if (size <= 0 || center !in 0 until size || radius <= 0) {
            return emptyList()
        }
        val result = mutableListOf<Int>()
        for (distance in 1..radius) {
            if (center - distance >= 0) result += center - distance
            if (center + distance < size) result += center + distance
        }
        return result
    }

    /** 背景信息行：年份 · 评分 · 类型，缺项自动省略。 */
    fun metaLine(year: Int?, rating: Double?, genres: List<String>): String =
        listOfNotNull(
            year?.toString(),
            rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
            genres.take(3).joinToString(" / ").ifBlank { null },
        ).joinToString("  ·  ")
}
