package app.lumeplayer.data

/**
 * 通用页面数据缓存（先显缓存、后台刷新）：
 * 媒体库/库内列表/详情/搜索与首页同理——切走再回来状态已销毁，
 * 旧实现每次等接口。缓存只放进程内存不落盘，带时间戳：
 * 新鲜期内直接用不发请求，过期先显缓存再后台刷新原地替换，
 * 手动刷新强制重拉。易变数据（继续观看/未看数/收藏已看/续播
 * 位置）新鲜期压到几秒，且过期必刷新，不会长期显示旧状态；
 * 刷新失败保留已显示内容不清屏。图片走 Coil 内存/磁盘缓存。
 */
object PageCacheLogic {
    /** 易变数据新鲜期：首页/详情续播与收藏状态。 */
    const val VOLATILE_FRESH_MS = 8_000L
    /** 媒体库列表新鲜期（未看数易变，同样压短）。 */
    const val LIBRARIES_FRESH_MS = 8_000L
    /** 库内列表新鲜期：新入库几十秒内后台刷新可见。 */
    const val LIBRARY_ITEMS_FRESH_MS = 30_000L
    /** 搜索结果新鲜期：同词重复搜瞬间出，过期后台刷新。 */
    const val SEARCH_FRESH_MS = 30_000L

    fun shouldRefresh(hasCache: Boolean, ageMs: Long, freshMs: Long,
                      forced: Boolean): Boolean =
        forced || !hasCache || ageMs >= freshMs
}

/** 进程内页面快照缓存（键含服务器范围，防串服；上限防膨胀）。 */
object PageCacheStore {
    private const val MAX_ENTRIES = 60
    private val entries =
        LinkedHashMap<String, Pair<Any, Long>>(16, 0.75f, true)

    @Synchronized
    fun <T> get(key: String): Pair<T, Long>? {
        @Suppress("UNCHECKED_CAST")
        return entries[key] as Pair<T, Long>?
    }

    @Synchronized
    fun put(key: String, value: Any, savedAtMs: Long) {
        entries[key] = value to savedAtMs
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
    }

    @Synchronized
    fun clear() { entries.clear() }
}
