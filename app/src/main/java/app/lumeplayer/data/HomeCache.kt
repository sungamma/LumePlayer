package app.lumeplayer.data

/**
 * 首页数据缓存（先显缓存、后台刷新）：
 * 首页一屏要拉十几个接口（各板块+按库最新+未看数），页面切走
 * 再回来时 Compose 状态已销毁，旧实现每次都从骨架屏等全部接口
 * 返回（真机约 1 秒多）。图片本就有 Coil 内存/磁盘缓存，缺的是
 * 数据缓存。这里把组装好的首页快照放进程内存：二次进入瞬间显示
 * 上次内容，同时后台刷新、回来后原地替换；短时间内反复进出
 * （FRESH_MS 内）不重复拉接口。只存内存不落盘：冷启动仍拉一次，
 * 不把片名等观看信息写进本地文件。
 */
data class HomeSnapshot(
    val featured: List<MediaItem>,
    val sections: List<HomeSection>,
    val libraries: List<LibraryView>,
    val unplayedCounts: Map<String, Int>,
    val savedAtMs: Long,
)

object HomeCacheLogic {
    /** 缓存新鲜期：期内再进首页直接用缓存、不发请求。 */
    const val FRESH_MS = 8_000L

    /**
     * 缓存键：可见服务器集合/聚合模式变化、隐藏库/隐藏继续观看/
     * 想看清单变化都让旧快照失效，避免切服务器后闪出上一台内容。
     */
    fun cacheKey(visibleServerKeys: List<String>, aggregate: Boolean,
                 hiddenLibraryKeys: List<String>,
                 hiddenResumeKeys: List<String>,
                 watchlistKeys: List<String>): String =
        listOf(
            if (aggregate) "agg" else "single",
            visibleServerKeys.sorted().joinToString(","),
            hiddenLibraryKeys.sorted().joinToString(","),
            hiddenResumeKeys.sorted().joinToString(","),
            watchlistKeys.sorted().joinToString(","),
        ).joinToString("|")

    /** 是否要发请求刷新：无缓存/手动重试/缓存过期才拉。 */
    fun shouldRefresh(hasCache: Boolean, ageMs: Long,
                      forced: Boolean): Boolean =
        forced || !hasCache || ageMs >= FRESH_MS

    /** 有缓存就不显示骨架屏，瞬间显示上次内容。 */
    fun showSkeleton(hasCache: Boolean): Boolean = !hasCache
}

/** 进程内单份首页快照（键不符视为无缓存）。 */
object HomeCacheStore {
    @Volatile private var entry: Pair<String, HomeSnapshot>? = null

    fun get(key: String): HomeSnapshot? =
        entry?.takeIf { it.first == key }?.second

    fun put(key: String, snapshot: HomeSnapshot) {
        entry = key to snapshot
    }

    /** 本页内增删条目（移除继续观看/想看切换）后同步快照，
     *  免得切走再回来被旧缓存把条目变回来。 */
    fun updateSections(key: String, sections: List<HomeSection>) {
        val current = entry ?: return
        if (current.first != key) return
        entry = key to current.second.copy(sections = sections)
    }

    fun clear() { entry = null }
}
