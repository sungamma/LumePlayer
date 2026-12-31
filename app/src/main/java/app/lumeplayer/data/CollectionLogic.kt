package app.lumeplayer.data

/**
 * 合集（BoxSet/Collection）纯逻辑（B2，可单测）：
 * Emby/Jellyfin 合集是 Type=BoxSet 的条目，服务器上通常还有一个
 * CollectionType=boxsets 的「合集」媒体库入口；合集内含电影/剧集，
 * 按 ParentId 查直接子条目（不递归，避免把剧集展开成季/集）。
 * 服务器没有合集时查询返回空列表，首页不显示合集板块、不报错。
 */
object CollectionLogic {
    /** 合集条目类型（Emby/Jellyfin 同值）。 */
    const val TYPE = "BoxSet"

    /** 合集媒体库的 CollectionType（Emby/Jellyfin 同值）。 */
    const val LIBRARY_TYPE = "boxsets"

    /** 首页合集板块 key（同时是板块配置/焦点恢复键前缀）。 */
    const val SECTION_KEY = "collections"
    const val SECTION_TITLE = "合集"

    /** 合集内可展示的子条目类型：电影/剧集为主，视频/单集/嵌套合集也认。 */
    private val childTypes =
        setOf("Movie", "Series", "Video", "Episode", TYPE)

    fun isCollection(item: MediaItem): Boolean = item.type == TYPE

    fun isCollectionLibrary(collectionType: String?): Boolean =
        collectionType?.equals(LIBRARY_TYPE, ignoreCase = true) == true

    /**
     * 媒体库列表查询的 IncludeItemTypes：合集库只查 BoxSet
     * （此前统一查 Movie/Series/Video，合集库打开是空的）；
     * 其它库保持一部剧一张卡的原规则。
     */
    fun includeTypesForLibrary(collectionType: String?): List<String> =
        if (isCollectionLibrary(collectionType)) listOf(TYPE)
        else listOf("Movie", "Series", "Video")

    /** 合集列表清理：只留 BoxSet、去重（serverKey|id）、按名称排序。 */
    fun cleanCollections(items: List<MediaItem>): List<MediaItem> {
        val seen = mutableSetOf<String>()
        return items
            .filter { it.id.isNotBlank() && isCollection(it) }
            .filter { seen.add(it.serverKey + "|" + it.id) }
            .sortedWith(compareBy(
                { it.name.lowercase() }, { it.serverKey }, { it.id }))
    }

    /**
     * 首页合集可见性：用户隐藏了某台服务器的合集库时，那台的合集
     * 不在首页出现（与隐藏媒体库规则一致）；服务器没有合集库入口
     * （只建了合集没开库视图）时照常展示，首页板块是唯一入口。
     */
    fun visibleCollections(collections: List<MediaItem>,
                           libraries: List<LibraryView>,
                           hiddenKeys: List<String>): List<MediaItem> {
        if (hiddenKeys.isEmpty()) return collections
        val hidden = hiddenKeys.toSet()
        val hiddenServers = libraries
            .filter { isCollectionLibrary(it.collectionType) }
            .filter { LibraryVisibilityLogic.keyFor(it) in hidden }
            .mapTo(mutableSetOf()) { it.serverKey }
        if (hiddenServers.isEmpty()) return collections
        return collections.filter { it.serverKey !in hiddenServers }
    }

    /**
     * 合集子条目整理：过滤非影视类型、去重，按年份升序
     * （无年份排最后），同年按季/集号、再按名称，保证顺序稳定。
     */
    fun sortChildren(items: List<MediaItem>): List<MediaItem> {
        val seen = mutableSetOf<String>()
        return items
            .filter { it.id.isNotBlank() && it.type in childTypes }
            .filter { seen.add(it.serverKey + "|" + it.id) }
            .sortedWith(compareBy(
                { it.productionYear ?: Int.MAX_VALUE },
                { it.parentIndexNumber ?: Int.MAX_VALUE },
                { it.indexNumber ?: Int.MAX_VALUE },
                { it.name.lowercase() },
                { it.id },
            ))
    }

    /** 合集详情概要，如「共 9 部 · 2001–2011」；空合集返回空串。 */
    fun summary(children: List<MediaItem>): String {
        if (children.isEmpty()) return ""
        val years = children.mapNotNull { it.productionYear }
        val yearLabel = when {
            years.isEmpty() -> null
            years.min() == years.max() -> years.min().toString()
            else -> "${years.min()}–${years.max()}"
        }
        return listOfNotNull("共 ${children.size} 部", yearLabel)
            .joinToString("  ·  ")
    }

    /**
     * 合集海报卡副标题，如「合集 · 共 9 部 · 未看 3 部」；
     * 服务器没给 ChildCount 时只显示「合集」，不硬凑数字。
     * 非合集条目返回 null（卡片走原副标题）。
     */
    fun cardSubtitle(item: MediaItem): String? {
        if (!isCollection(item)) return null
        return listOfNotNull(
            SECTION_TITLE,
            item.childCount?.takeIf { it > 0 }?.let { "共 $it 部" },
            item.unplayedItemCount?.takeIf { it > 0 }
                ?.let { "未看 $it 部" },
        ).joinToString("  ·  ")
    }

    /**
     * 合集「播放」按钮选哪一部：优先看到一半的，其次第一部未看的
     * 可直接播放条目（电影/视频/单集），全部看完回到第一部；
     * 合集里只有剧集/嵌套合集时返回 null（按钮改为打开它进详情）。
     * 入参应为 sortChildren 排好的顺序。
     */
    fun pickPlayable(children: List<MediaItem>): MediaItem? {
        val playable = children.filter { it.isPlayable }
        return playable.firstOrNull {
            it.playbackPositionTicks > 0 && !it.played }
            ?: playable.firstOrNull { !it.played }
            ?: playable.firstOrNull()
    }

    /** 合集主按钮目标：可播放的优先，否则第一部剧集/嵌套合集。 */
    fun pickEntry(children: List<MediaItem>): MediaItem? =
        pickPlayable(children)
            ?: children.firstOrNull { it.isSeries || isCollection(it) }
            ?: children.firstOrNull()

    /** 合集主按钮文案；空合集返回 null（界面不显示按钮）。 */
    fun playButtonLabel(children: List<MediaItem>): String? {
        val entry = pickEntry(children) ?: return null
        return when {
            entry.isPlayable && DetailLogic.hasResume(entry) ->
                "▶ 继续播放《${entry.name}》 " +
                    Ticks.formatDuration(entry.playbackPositionTicks)
            entry.isPlayable -> "▶ 播放《${entry.name}》"
            else -> "▶ 打开《${entry.name}》"
        }
    }

    /** 全部合集查询参数（Recursive 全库找 BoxSet，无合集返回空）。 */
    fun collectionsQueryParams(limit: Int = 60): Map<String, String> =
        linkedMapOf(
            "Recursive" to "true",
            "IncludeItemTypes" to TYPE,
            "SortBy" to "SortName",
            "SortOrder" to "Ascending",
            "Limit" to limit.coerceAtLeast(1).toString(),
            "EnableUserData" to "true",
            "ImageTypeLimit" to "1",
            "EnableImageTypes" to "Primary,Backdrop,Thumb",
            "Fields" to "Overview,ChildCount",
        )

    /**
     * 合集子条目查询参数：ParentId 查直接子条目、Recursive=false
     * （递归会把剧集展开成季/单集）；带 MediaSources 以便主按钮
     * 直接播放选版本（与剧集集列表同一做法）。客户端再按年份重排。
     */
    fun childrenQueryParams(parentId: String,
                            limit: Int = 1000): Map<String, String> =
        linkedMapOf(
            "ParentId" to parentId,
            "Recursive" to "false",
            "IncludeItemTypes" to childTypes.joinToString(","),
            "SortBy" to "ProductionYear,SortName",
            "SortOrder" to "Ascending",
            "Limit" to limit.coerceAtLeast(1).toString(),
            "EnableUserData" to "true",
            "ImageTypeLimit" to "1",
            "EnableImageTypes" to "Primary,Backdrop,Thumb",
            "Fields" to "Overview,MediaSources,ChildCount",
        )

    fun toQueryString(params: Map<String, String>): String =
        params.entries.joinToString("&") { "${it.key}=${it.value}" }
}
