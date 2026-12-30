package app.lumeplayer.data

/** Emby/Jellyfin 媒体条目（本期以 Emby 为准，字段与 Jellyfin 基本兼容）。 */
data class MediaItem(
    val id: String,
    val name: String,
    val type: String,
    val overview: String? = null,
    val productionYear: Int? = null,
    val communityRating: Double? = null,
    val runTimeTicks: Long? = null,
    val primaryImageTag: String? = null,
    val backdropImageTag: String? = null,
    val seriesName: String? = null,
    val seriesId: String? = null,
    val seasonName: String? = null,
    val seasonId: String? = null,
    val indexNumber: Int? = null,
    val parentIndexNumber: Int? = null,
    val playbackPositionTicks: Long = 0,
    val played: Boolean = false,
    val isFavorite: Boolean = false,
    val unplayedItemCount: Int? = null,
    val playedPercentage: Double? = null,
    val mediaSources: List<MediaSource> = emptyList(),
) {
    val isPlayable: Boolean get() = type in setOf("Movie", "Episode", "Video", "Audio")
    val isSeries: Boolean get() = type == "Series"
    /** 播放进度 0~1：优先服务器 PlayedPercentage，其次位置/时长。 */
    val progressFraction: Float
        get() = when {
            playedPercentage != null && playedPercentage > 0 ->
                (playedPercentage / 100.0).toFloat().coerceIn(0f, 1f)
            playbackPositionTicks > 0 && (runTimeTicks ?: 0) > 0 ->
                (playbackPositionTicks.toFloat() / runTimeTicks!!).coerceIn(0f, 1f)
            else -> 0f
        }
    val displayTitle: String
        get() = if (type == "Episode" && seriesName != null) {
            val ep = listOfNotNull(
                parentIndexNumber?.let { "S$it" },
                indexNumber?.let { "E$it" },
            ).joinToString("")
            listOf(seriesName, ep.ifBlank { null }, name).filterNotNull().joinToString(" · ")
        } else name
}

data class MediaSource(
    val id: String,
    val name: String? = null,
    val container: String? = null,
    val sizeBytes: Long? = null,
    val bitrate: Int? = null,
    val runTimeTicks: Long? = null,
    val isInfiniteStream: Boolean = false,
    val liveStreamId: String? = null,
    val streams: List<MediaStream> = emptyList(),
) {
    val videoStream: MediaStream? get() = streams.firstOrNull { it.type == "Video" && !it.isExternal }
    val audioStreams: List<MediaStream> get() = streams.filter { it.type == "Audio" }
    val subtitleStreams: List<MediaStream> get() = streams.filter { it.type == "Subtitle" }
}

data class MediaStream(
    val index: Int,
    val type: String,
    val codec: String? = null,
    val language: String? = null,
    val displayTitle: String? = null,
    val title: String? = null,
    val isExternal: Boolean = false,
    val isDefault: Boolean = false,
    val videoRangeType: String? = null,
    val videoRange: String? = null,
    val dvProfile: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    /** 视频旋转角度（手机竖拍常见 90/270），判竖屏/横屏时宽高互换 */
    val rotation: Int? = null,
    val channels: Int? = null,
)

data class LibraryView(val id: String, val name: String, val collectionType: String? = null)

data class ServerSession(
    val serverUrl: String,
    val userId: String,
    val userName: String,
    val accessToken: String,
    val serverName: String? = null,
)

/**
 * 电视剧续播集选择（纯逻辑，可单测）：
 * 优先有播放进度且未看完的集，其次第一集未看的，全部看完则回到第一集。
 * 入参应按季号、集号排序；本函数内部再排一次保证稳定。
 */
object SeriesLogic {
    fun sortedEpisodes(episodes: List<MediaItem>): List<MediaItem> =
        episodes.sortedWith(compareBy(
            { it.parentIndexNumber ?: Int.MAX_VALUE },
            { it.indexNumber ?: Int.MAX_VALUE },
        ))

    fun pickContinueEpisode(episodes: List<MediaItem>): MediaItem? {
        val sorted = sortedEpisodes(episodes)
        return sorted.firstOrNull { it.playbackPositionTicks > 0 && !it.played }
            ?: sorted.firstOrNull { !it.played }
            ?: sorted.firstOrNull()
    }

    /**
     * 下一集（纯逻辑，可单测）：按季号、集号排序后取当前集的下一集，
     * 季末自动跨到下一季第一集，最后一集返回 null。
     * 当前集不在列表里时（如列表数据较旧）按季/集号定位其后第一集；
     * 季/集号也缺失时无法定位，返回 null。
     */
    fun nextEpisode(episodes: List<MediaItem>, current: MediaItem): MediaItem? {
        val sorted = sortedEpisodes(episodes)
        val index = sorted.indexOfFirst { it.id == current.id }
        if (index >= 0) return sorted.getOrNull(index + 1)
        val season = current.parentIndexNumber ?: return null
        val episode = current.indexNumber ?: return null
        return sorted.firstOrNull {
            val s = it.parentIndexNumber ?: Int.MAX_VALUE
            val e = it.indexNumber ?: Int.MAX_VALUE
            s > season || (s == season && e > episode)
        }
    }

    /**
     * 切集时选版本（纯逻辑，可单测）：优先与上一集同名的版本
     * （如整季都是「4K 杜比」版），没有同名时用第一个（服务器首选）；
     * 该集没有版本信息时返回 null，播放时不带 MediaSourceId。
     */
    fun pickEpisodeSource(episode: MediaItem,
                          preferredSourceName: String?): MediaSource? =
        episode.mediaSources.firstOrNull {
            preferredSourceName != null && it.name == preferredSourceName
        } ?: episode.mediaSources.firstOrNull()
}


/** 媒体库排序方式（label 显示在界面，sortBy/sortOrder 是服务器参数）。 */
enum class LibrarySort(val label: String, val sortBy: String, val sortOrder: String) {
    NameAsc("名称 ↑", "SortName", "Ascending"),
    NameDesc("名称 ↓", "SortName", "Descending"),
    DateCreatedDesc("最近添加", "DateCreated", "Descending"),
    ProductionYearDesc("年份 ↓", "ProductionYear", "Descending"),
    ProductionYearAsc("年份 ↑", "ProductionYear", "Ascending"),
    CommunityRatingDesc("评分 ↓", "CommunityRating", "Descending"),
    PremiereDateDesc("首映日期 ↓", "PremiereDate", "Descending"),
}

/** 媒体库观看状态/收藏筛选；isPlayed 为 null 表示不按已看状态过滤。 */
enum class LibraryFilter(val label: String, val isPlayed: Boolean?,
                         val isFavorite: Boolean = false) {
    All("全部", null),
    Unplayed("未看", false),
    Played("已看", true),
    Favorite("收藏", null, isFavorite = true),
}

/**
 * 媒体库查询（纯逻辑，可单测）：分页 + 排序 + 筛选拼成 items 接口参数。
 * 一部剧一张卡：IncludeItemTypes 只含 Movie/Series/Video，不含 Episode，
 * 单集不会平铺进媒体库（P0-1 规则）。
 */
data class LibraryQuery(
    val sort: LibrarySort = LibrarySort.NameAsc,
    val filter: LibraryFilter = LibraryFilter.All,
    val year: Int? = null,
    val includeItemTypes: List<String> = listOf("Movie", "Series", "Video"),
) {
    fun queryParams(parentId: String, startIndex: Int, limit: Int): Map<String, String> {
        val params = linkedMapOf(
            "ParentId" to parentId,
            "Recursive" to "true",
            "IncludeItemTypes" to includeItemTypes.joinToString(","),
            "SortBy" to sort.sortBy,
            "SortOrder" to sort.sortOrder,
            "StartIndex" to startIndex.coerceAtLeast(0).toString(),
            "Limit" to limit.coerceAtLeast(1).toString(),
            "EnableTotalRecordCount" to "true",
            "EnableUserData" to "true",
            "ImageTypeLimit" to "1",
            "Fields" to "Overview,MediaSources",
        )
        filter.isPlayed?.let { params["IsPlayed"] = it.toString() }
        if (filter.isFavorite) params["IsFavorite"] = "true"
        year?.let { params["Years"] = it.toString() }
        return params
    }

    fun toQueryString(parentId: String, startIndex: Int, limit: Int): String =
        queryParams(parentId, startIndex, limit).entries
            .joinToString("&") { "${it.key}=${it.value}" }
}

/** 一页媒体库结果：条目 + 服务器返回的总数（供界面显示计数、判断是否到底）。 */
data class ItemsPage(
    val items: List<MediaItem>,
    val totalRecordCount: Int,
    val startIndex: Int,
)

/** 媒体库分页状态逻辑（纯函数，可单测）。 */
object LibraryPaging {
    const val PAGE_SIZE = 60

    /** 还有下一页吗：已加载数小于总数；总数未知（<=0）时按本页是否满页判断。 */
    fun hasMore(loadedCount: Int, totalRecordCount: Int, lastPageSize: Int): Boolean =
        if (totalRecordCount > 0) loadedCount < totalRecordCount
        else lastPageSize >= PAGE_SIZE

    /** 下一页的 StartIndex；没有下一页返回 null。 */
    fun nextStartIndex(loadedCount: Int, totalRecordCount: Int,
                       lastPageSize: Int): Int? =
        if (hasMore(loadedCount, totalRecordCount, lastPageSize)) loadedCount else null

    /**
     * 滚到接近底部时触发下一页：最后一个可见下标进入末尾 threshold 条内，
     * 且不在加载中、还有下一页。列表为空或还没布局（lastVisible<0）不触发。
     */
    fun shouldLoadMore(lastVisibleIndex: Int, loadedCount: Int,
                       hasMore: Boolean, loading: Boolean,
                       threshold: Int = 12): Boolean =
        hasMore && !loading && loadedCount > 0 && lastVisibleIndex >= 0 &&
            lastVisibleIndex >= loadedCount - threshold

    /** 合并新一页：按 id 去重（服务器数据变动时分页可能重叠），保序。 */
    fun mergePage(existing: List<MediaItem>, page: List<MediaItem>): List<MediaItem> {
        val seen = existing.mapTo(mutableSetOf()) { it.id }
        return existing + page.filter { seen.add(it.id) }
    }
}
