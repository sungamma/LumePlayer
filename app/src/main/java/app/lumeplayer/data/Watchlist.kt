package app.lumeplayer.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 想看清单一条（B1）：本地标记，与服务器「收藏」区分——收藏是
 * 服务器状态（换客户端也在），想看是本机清单（随配置同步到
 * 自己其它设备）。存条目快照（片名/年份/海报 tag 等）而不是
 * 只存 id：首页「想看清单」板块不用逐条回服务器拉详情就能画
 * 海报、聚合多服务器直接混排，某台服务器暂时连不上也不空行；
 * 点进详情时再按 serverKey+id 拉最新详情，快照旧一点不影响。
 */
data class WatchlistEntry(
    val serverKey: String,
    val itemId: String,
    val name: String,
    val type: String,
    val productionYear: Int? = null,
    val primaryImageTag: String? = null,
    val backdropImageTag: String? = null,
    val primaryBlurHash: String? = null,
    val seriesName: String? = null,
    val seriesId: String? = null,
    val indexNumber: Int? = null,
    val parentIndexNumber: Int? = null,
    /** 加入时间（毫秒）：清单按最近加入倒序，同步合并同条取新。 */
    val addedAt: Long = 0,
) {
    val key: String get() = WatchlistLogic.keyFor(serverKey, itemId)

    /** 还原成海报行/网格可直接展示的条目（详情点播按 id 再拉）。 */
    fun toMediaItem(serverKeyOverride: String = serverKey): MediaItem =
        MediaItem(
            id = itemId,
            name = name,
            type = type,
            productionYear = productionYear,
            primaryImageTag = primaryImageTag,
            backdropImageTag = backdropImageTag,
            primaryBlurHash = primaryBlurHash,
            seriesName = seriesName,
            seriesId = seriesId,
            indexNumber = indexNumber,
            parentIndexNumber = parentIndexNumber,
            serverKey = serverKeyOverride,
        )
}

/**
 * 想看清单纯逻辑（可单测）：增删切换、编解码容错、同步合并、
 * 聚合可见过滤、首页板块移除。持久化在 PlayerSettings
 * （随 settings 配置同步导出/导入/合并）。
 */
object WatchlistLogic {
    /** 清单上限：防无限增长撑爆同步包，超了丢最旧的。 */
    const val MAX_ENTRIES = 500

    /** 首页板块 key（同时是板块配置/焦点恢复键前缀）。 */
    const val SECTION_KEY = "watchlist"
    const val SECTION_TITLE = "想看清单"

    private val eligibleTypes =
        setOf("Movie", "Series", "Episode", "Video", CollectionLogic.TYPE)

    /** 影视条目可加想看；音乐/人物/媒体库等不给（与已看切换同范围）。 */
    fun canAdd(item: MediaItem): Boolean =
        item.id.isNotBlank() && item.type in eligibleTypes

    fun keyFor(serverKey: String, itemId: String): String =
        serverKey + "|" + itemId

    /**
     * 条目转清单快照；条目没带 serverKey 时用调用方连接的
     * 账号键兜底（详情/长按菜单手里有 api），保证聚合时
     * 知道这部片属于哪台服务器。不符合条件返回 null。
     */
    fun entryFor(item: MediaItem, fallbackServerKey: String = "",
                 addedAt: Long = 0): WatchlistEntry? {
        if (!canAdd(item)) return null
        return WatchlistEntry(
            serverKey = item.serverKey.ifBlank { fallbackServerKey },
            itemId = item.id,
            name = item.name.ifBlank { item.id },
            type = item.type,
            productionYear = item.productionYear,
            primaryImageTag = item.primaryImageTag,
            backdropImageTag = item.backdropImageTag,
            primaryBlurHash = item.primaryBlurHash,
            seriesName = item.seriesName,
            seriesId = item.seriesId,
            indexNumber = item.indexNumber,
            parentIndexNumber = item.parentIndexNumber,
            addedAt = addedAt,
        )
    }

    /** 按最近加入倒序（同时间保持原相对顺序），并去重同键取新。 */
    fun sorted(entries: List<WatchlistEntry>): List<WatchlistEntry> {
        val byKey = LinkedHashMap<String, WatchlistEntry>()
        for (entry in entries) {
            if (entry.itemId.isBlank()) continue
            val existing = byKey[entry.key]
            if (existing == null || entry.addedAt >= existing.addedAt) {
                byKey[entry.key] = entry
            }
        }
        return byKey.values.sortedByDescending { it.addedAt }
            .take(MAX_ENTRIES)
    }

    fun contains(entries: List<WatchlistEntry>, item: MediaItem,
                 fallbackServerKey: String = ""): Boolean {
        val serverKey = item.serverKey.ifBlank { fallbackServerKey }
        return entries.any {
            it.itemId == item.id &&
                (it.serverKey == serverKey || it.serverKey.isBlank())
        }
    }

    /** 加入（已在清单则刷新快照并移到最前）。 */
    fun add(entries: List<WatchlistEntry>,
            entry: WatchlistEntry): List<WatchlistEntry> =
        sorted(entries.filterNot { it.key == entry.key } + entry)

    fun remove(entries: List<WatchlistEntry>, serverKey: String,
               itemId: String): List<WatchlistEntry> =
        entries.filterNot {
            it.itemId == itemId &&
                (it.serverKey == serverKey || it.serverKey.isBlank())
        }

    /**
     * 切换想看状态，返回 (新清单, 切换后是否在清单)；
     * 条目不符合条件时原样返回且状态为 false。
     */
    fun toggle(entries: List<WatchlistEntry>, item: MediaItem,
               fallbackServerKey: String = "",
               addedAt: Long = 0): Pair<List<WatchlistEntry>, Boolean> {
        val entry = entryFor(item, fallbackServerKey, addedAt)
            ?: return entries to false
        return if (contains(entries, item, fallbackServerKey)) {
            remove(entries, entry.serverKey, entry.itemId) to false
        } else {
            add(entries, entry) to true
        }
    }

    /**
     * 同步合并：两边清单并集，同条取加入时间新的快照。
     * 注意合并模式下删除不传播（另一台删掉的会被并回来），
     * 要让删除生效用「下载覆盖」模式；这与服务器列表合并
     * 同理，避免一台设备误删清掉另一台的清单。
     */
    fun merge(local: List<WatchlistEntry>,
              remote: List<WatchlistEntry>): List<WatchlistEntry> =
        sorted(local + remote)

    /**
     * 首页展示过滤：只显示当前可见服务器的条目（聚合=勾选
     * 参与聚合的子集，单服务器=当前一台），其它服务器的
     * 条目留在清单里不删，切回去还在。serverKey 为空的旧
     * 条目归当前服务器。
     */
    fun visibleItems(entries: List<WatchlistEntry>,
                     visibleServerKeys: Set<String>,
                     currentServerKey: String?): List<MediaItem> =
        sorted(entries).mapNotNull { entry ->
            val effectiveKey =
                entry.serverKey.ifBlank { currentServerKey.orEmpty() }
            if (effectiveKey in visibleServerKeys) {
                entry.toMediaItem(effectiveKey)
            } else null
        }

    /** 从首页「想看清单」板块移除某条目，空板块一并去掉。 */
    fun removeFromSection(sections: List<HomeSection>,
                          item: MediaItem): List<HomeSection> =
        sections.map { section ->
            if (section.key == SECTION_KEY) {
                section.copy(items = section.items.filterNot {
                    it.serverKey == item.serverKey && it.id == item.id
                })
            } else section
        }.filter { it.items.isNotEmpty() }

    /** 长按菜单文案（与收藏区分：收藏是服务器状态，想看是本地清单）。 */
    fun actionLabel(inWatchlist: Boolean): String =
        if (inWatchlist) "移出想看" else "加入想看"

    /** 详情页图标按钮无障碍文案。 */
    fun detailLabel(inWatchlist: Boolean): String =
        if (inWatchlist) "已加入想看，点击移出" else "加入想看"

    // ---- 编解码：JSON 数组存 PlayerSettings 一个字符串键，
    // 随 settings 同步整体导出；解析容错，坏条目跳过不崩 ----

    fun encode(entries: List<WatchlistEntry>): String {
        val array = JSONArray()
        for (entry in sorted(entries)) {
            array.put(JSONObject()
                .put("serverKey", entry.serverKey)
                .put("itemId", entry.itemId)
                .put("name", entry.name)
                .put("type", entry.type)
                .put("year", entry.productionYear ?: JSONObject.NULL)
                .put("primary", entry.primaryImageTag ?: JSONObject.NULL)
                .put("backdrop", entry.backdropImageTag ?: JSONObject.NULL)
                .put("blur", entry.primaryBlurHash ?: JSONObject.NULL)
                .put("seriesName", entry.seriesName ?: JSONObject.NULL)
                .put("seriesId", entry.seriesId ?: JSONObject.NULL)
                .put("index", entry.indexNumber ?: JSONObject.NULL)
                .put("parentIndex",
                    entry.parentIndexNumber ?: JSONObject.NULL)
                .put("addedAt", entry.addedAt))
        }
        return array.toString()
    }

    fun decode(raw: String?): List<WatchlistEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: return emptyList()
        val entries = mutableListOf<WatchlistEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val itemId = obj.optString("itemId").trim()
            val type = obj.optString("type").trim()
            if (itemId.isBlank() || type !in eligibleTypes) continue
            fun text(key: String): String? =
                obj.optString(key).takeIf {
                    it.isNotBlank() && it != "null" }
            fun number(key: String): Int? =
                if (obj.has(key) && !obj.isNull(key)) {
                    obj.optInt(key).takeIf { it != 0 }
                } else null
            entries += WatchlistEntry(
                serverKey = obj.optString("serverKey"),
                itemId = itemId,
                name = text("name") ?: itemId,
                type = type,
                productionYear = number("year"),
                primaryImageTag = text("primary"),
                backdropImageTag = text("backdrop"),
                primaryBlurHash = text("blur"),
                seriesName = text("seriesName"),
                seriesId = text("seriesId"),
                indexNumber = number("index"),
                parentIndexNumber = number("parentIndex"),
                addedAt = obj.optLong("addedAt", 0),
            )
        }
        return sorted(entries)
    }
}
