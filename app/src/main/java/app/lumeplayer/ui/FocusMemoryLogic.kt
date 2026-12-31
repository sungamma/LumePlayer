package app.lumeplayer.ui

/**
 * TV 焦点记忆纯逻辑（参照 tvOS/Google TV 焦点恢复思路，自行实现）：
 * - 返回/弹窗关闭时回到原条目；原条目已不在列表（被移除/刷新变化）
 *   时落到同位置的邻居，焦点永不丢到导航或无处可去；
 * - 行间上下移动保持列位置：目标行同列（越界钳到末列）；
 * - 列表刷新后焦点条目被删时，落到原下标处的条目（钳制）。
 * 界面层负责把返回的 key 对应控件挂 FocusRequester 并请求焦点。
 */
object FocusMemoryLogic {

    /**
     * 恢复目标：preferred 还在 keys 里就回它；不在时按 preferredIndex
     * 钳制落到同位置条目；keys 为空或没有恢复意图时返回 null。
     */
    fun fallbackKey(preferred: String?, keys: List<String>,
                    preferredIndex: Int = 0): String? {
        if (preferred == null || keys.isEmpty()) return null
        if (preferred in keys) return preferred
        return keys[preferredIndex.coerceIn(0, keys.lastIndex)]
    }

    /** 条目被移除后焦点邻居：优先下一个，没有则上一个，都没有返回 null。 */
    fun neighborAfterRemoval(keys: List<String>, removedKey: String): String? {
        val index = keys.indexOf(removedKey)
        if (index < 0) return keys.firstOrNull()
        val remaining = keys - removedKey
        if (remaining.isEmpty()) return null
        return remaining[index.coerceAtMost(remaining.lastIndex)]
    }

    /** 行间移动保持列：目标行同列下标，目标行更短时钳到最后一列。 */
    fun columnIndex(focusedIndex: Int, targetSize: Int): Int {
        if (targetSize <= 0) return -1
        return focusedIndex.coerceIn(0, targetSize - 1)
    }

    /** 记住的条目是否仍在当前可见区间（决定能否把焦点重定向过去）。 */
    fun isVisibleIndex(index: Int, visibleIndices: Collection<Int>): Boolean =
        index >= 0 && index in visibleIndices
}
