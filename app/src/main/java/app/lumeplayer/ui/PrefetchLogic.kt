package app.lumeplayer.ui

/**
 * 首页相邻行图片预取纯逻辑（A10，参照 tvOS/Netflix 焦点行预载
 * 思路自行实现）：
 * - 焦点落在某行时，提前把上下相邻行的海报图载入 Coil 缓存，
 *   遥控上下移动/快速滚动到那行时图已在缓存，不闪白块；
 * - 限量防内存/带宽爆：每行最多预取若干张、一次总预算封顶，
 *   以焦点列为中心由近到远（先载最可能先看到的那几张）；
 * - 低性能降级：动画增强关（低性能设备默认关或用户手动关）时
 *   预算减半，只预取相邻行靠焦点列的几张，不抢解码资源；
 * - 手机无焦点行，初始按第一行规划、触摸滚动靠 BlurHash 占位
 *   与磁盘缓存兜底，预算比 TV 小。
 */
object PrefetchLogic {

    /** 一次预取预算：每行上限与总上限。 */
    data class Budget(val perRow: Int, val total: Int)

    /** 焦点停稳多久才预取（毫秒）：快速划过不触发一串无用预取。 */
    const val DWELL_MS = 150L

    fun budget(isTv: Boolean, animationEnhanced: Boolean): Budget = when {
        isTv && animationEnhanced -> Budget(perRow = 10, total = 20)
        isTv -> Budget(perRow = 5, total = 10)
        animationEnhanced -> Budget(perRow = 6, total = 12)
        else -> Budget(perRow = 4, total = 8)
    }

    /**
     * 规划要预取的 (行, 列) 列表：先下一行（向下滚动更常见）、
     * 再上一行；行内以焦点列为中心由近到远（同列、右一、左一…），
     * 每行不超过 budget.perRow、总共不超过 budget.total。
     * 焦点行本身不预取（正在看，图已在载）；行列越界自动收敛。
     */
    fun plan(rowSizes: List<Int>, focusedRow: Int, focusedCol: Int,
             budget: Budget): List<Pair<Int, Int>> {
        if (rowSizes.isEmpty() || budget.total <= 0 ||
            budget.perRow <= 0) return emptyList()
        val row = focusedRow.coerceIn(0, rowSizes.lastIndex)
        val result = mutableListOf<Pair<Int, Int>>()
        for (targetRow in listOf(row + 1, row - 1)) {
            if (targetRow !in rowSizes.indices) continue
            val size = rowSizes[targetRow]
            if (size <= 0) continue
            val center = focusedCol.coerceIn(0, size - 1)
            var taken = 0
            var distance = 0
            while (taken < budget.perRow && result.size < budget.total &&
                (center - distance >= 0 || center + distance < size)) {
                val columns = if (distance == 0) listOf(center)
                    else listOf(center + distance, center - distance)
                for (col in columns) {
                    if (col in 0 until size && taken < budget.perRow &&
                        result.size < budget.total) {
                        result += targetRow to col
                        taken++
                    }
                }
                distance++
            }
            if (result.size >= budget.total) break
        }
        return result
    }
}
