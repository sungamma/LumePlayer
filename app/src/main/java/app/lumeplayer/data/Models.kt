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
    /** 服务器 BlurHash 占位串（ImageBlurHashes，Jellyfin 有、
     *  Emby 若返回同字段也认；没有为 null，占位走渐变色）。 */
    val primaryBlurHash: String? = null,
    val backdropBlurHash: String? = null,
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
    val genres: List<String> = emptyList(),
    val people: List<Person> = emptyList(),
    val officialRating: String? = null,
    /** 章节标记（Fields=Chapters 时服务器返回；跳过片头片尾用）。 */
    val chapters: List<Chapter> = emptyList(),
    /** Jellyfin Trickplay 图集档位（Fields=Trickplay；Emby 无此字段为空）。 */
    val trickplay: List<TrickplayInfo> = emptyList(),
    /** 来源服务器账号键（P1-8 聚合）：点播/详情按此找对应登录态；空=当前服务器。 */
    val serverKey: String = "",
    /** 离线下载本地文件路径：非空时播放走本地文件，不协商/不上报。 */
    val localPath: String? = null,
    /** 音乐字段：专辑名/专辑 id（歌曲条目），专辑/艺术家条目为空。 */
    val album: String? = null,
    val albumId: String? = null,
    /** 歌曲艺术家列表与专辑艺术家（Emby/Jellyfin 同字段）。 */
    val artists: List<String> = emptyList(),
    val albumArtist: String? = null,
    /** 子条目数：专辑曲目数/艺术家专辑数/歌单歌曲数（ChildCount）。 */
    val childCount: Int? = null,
    /** 最近播放时间 ISO 字符串（UserData.LastPlayedDate，观看记录用）。 */
    val lastPlayedDate: String? = null,
    /** 服务器上的文件路径（Fields=Path 时返回，下载保持原文件名/结构用）。 */
    val serverPath: String? = null,
) {
    val isAudio: Boolean get() = type == "Audio"
    val isMusicAlbum: Boolean get() = type == "MusicAlbum"
    val isMusicArtist: Boolean get() = type == "MusicArtist"
    val isPlaylist: Boolean get() = type == "Playlist"
    /** 艺术家显示名：歌曲优先 Artists，其次 AlbumArtist。 */
    val artistLabel: String?
        get() = artists.filter { it.isNotBlank() }.joinToString(" / ")
            .ifBlank { null } ?: albumArtist?.ifBlank { null }
    val isPlayable: Boolean get() = type in setOf("Movie", "Episode", "Video", "Audio")
    val isSeries: Boolean get() = type == "Series"
    /** 合集（BoxSet）：本身不可播放，点进合集详情看内含条目。 */
    val isCollection: Boolean get() = type == CollectionLogic.TYPE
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

/** 章节：startTicks 为起始位置；markerType 如 Chapter/IntroStart/IntroEnd/CreditsStart。 */
data class Chapter(
    val name: String? = null,
    val startTicks: Long = 0,
    val markerType: String? = null,
    /** 章节缩略图 tag（服务器生成章节图时才有，没有则界面占位）。 */
    val imageTag: String? = null,
)

/**
 * 章节缩略图条纯逻辑（参照 Infuse 章节浏览思路）：
 * 展示章节按起始时间排序、去重同一起点；当前章节 = 起点不晚于
 * 当前位置的最后一个。片头/片尾标记章节也保留（名字可辨认）。
 */
object ChapterLogic {
    fun displayChapters(chapters: List<Chapter>): List<Chapter> {
        val seen = mutableSetOf<Long>()
        return chapters
            .filter { it.startTicks >= 0 }
            .sortedBy { it.startTicks }
            .filter { seen.add(it.startTicks) }
    }

    fun currentIndex(chapters: List<Chapter>, positionMs: Long): Int {
        var index = -1
        for ((i, chapter) in chapters.withIndex()) {
            if (chapter.startTicks / 10_000 <= positionMs) index = i
            else break
        }
        return index
    }

    fun chapterLabel(chapter: Chapter, index: Int): String =
        chapter.name?.takeIf { it.isNotBlank() } ?: "章节 ${index + 1}"

    fun chapterStartMs(chapter: Chapter): Long = chapter.startTicks / 10_000
}

/** 服务器媒体片段（Jellyfin MediaSegments / Emby 插件）：type 如 Intro/Outro。 */
data class MediaSegment(
    val type: String,
    val startTicks: Long,
    val endTicks: Long,
)

data class MediaSource(
    val id: String,
    val name: String? = null,
    val container: String? = null,
    val sizeBytes: Long? = null,
    val bitrate: Int? = null,
    val runTimeTicks: Long? = null,
    val isInfiniteStream: Boolean = false,
    val liveStreamId: String? = null,
    /** 服务器上的文件路径（下载保持原文件名用）。 */
    val path: String? = null,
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
    /** 该流码率（bps），服务器 MediaStreams[].BitRate */
    val bitRate: Int? = null,
    /** 视频帧率（A9 帧率匹配用），服务器 AverageFrameRate/RealFrameRate */
    val frameRate: Float? = null,
)

/** 演职员（详情 People 字段）：role 是角色名，type 如 Actor/Director。 */
data class Person(
    val id: String,
    val name: String,
    val role: String? = null,
    val type: String? = null,
    val primaryImageTag: String? = null,
    /** 来源服务器账号键（P1-8 聚合），同 MediaItem.serverKey。 */
    val serverKey: String = "",
) {
    /** 角色优先显示；导演/编剧等无角色名时显示职务中文名。 */
    val roleLabel: String?
        get() = role?.ifBlank { null } ?: when (type) {
            "Director" -> "导演"
            "Writer" -> "编剧"
            "Producer" -> "制片"
            "Composer" -> "作曲"
            "Actor", "GuestStar" -> "演员"
            // 人物搜索结果的 Type 是 Person，不是职务，不显示
            "Person" -> null
            else -> type
        }
}

/** 媒体库入口：封面图 tag 来自 Views 接口的 ImageTags/BackdropImageTags，
 *  服务器没给该库设封面时为 null，界面回退文字占位。 */
data class LibraryView(
    val id: String,
    val name: String,
    val collectionType: String? = null,
    val primaryImageTag: String? = null,
    val backdropImageTag: String? = null,
    /** 封面 BlurHash 占位串（同 MediaItem，服务器没给为 null）。 */
    val coverBlurHash: String? = null,
    /** 来源服务器账号键与显示名（P1-8 聚合分组/标识用）。 */
    val serverKey: String = "",
    val serverLabel: String? = null,
) {
    /** 有服务器封面图才拼图片地址；没图不发注定 404 的请求。 */
    val hasCover: Boolean get() = primaryImageTag != null || backdropImageTag != null
}

/** 服务器类型：登录时用 /System/Info/Public 的 ProductName 自动识别。 */
enum class ServerKind(val label: String) {
    EMBY("Emby"),
    JELLYFIN("Jellyfin"),
    ;

    companion object {
        /**
         * 按 ProductName 识别：Jellyfin 返回 "Jellyfin Server"，
         * Emby 返回 "Emby Server" 或不带该字段；识别不到按 Emby 兼容
         * 方式处理（两边接口大体一致，鉴权头双发，见 EmbyApi）。
         */
        fun detect(productName: String?): ServerKind = when {
            productName?.contains("Jellyfin", ignoreCase = true) == true -> JELLYFIN
            else -> EMBY
        }

        fun fromStorage(raw: String?): ServerKind =
            entries.firstOrNull { it.name == raw } ?: EMBY
    }
}

/** /System/Info/Public 的公开信息（登录前可取，用于识别服务器类型）。 */
data class PublicServerInfo(
    val kind: ServerKind,
    val serverName: String? = null,
    val version: String? = null,
)

data class ServerSession(
    val serverUrl: String,
    val userId: String,
    val userName: String,
    val accessToken: String,
    val serverName: String? = null,
    val kind: ServerKind = ServerKind.EMBY,
) {
    /** 设置页服务器类型文案；serverName 是 GUID（旧版存的 ServerId）时不显示。 */
    val serverLabel: String
        get() {
            val name = serverName?.takeIf {
                it.isNotBlank() && !it.matches(Regex("[0-9a-fA-F-]{32,}"))
            }
            return if (name != null) "${kind.label} · $name" else kind.label
        }
}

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

    /** 详情页顶部播放按钮对应的集：用户选了哪集就播哪集，
     *  没选过（或选的集已不在列表）才回落继续观看/下一未看。 */
    fun pickTopEpisode(episodes: List<MediaItem>,
                       selectedEpisodeId: String?): MediaItem? =
        episodes.firstOrNull { it.id == selectedEpisodeId }
            ?: pickContinueEpisode(episodes)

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
            // 列表卡片不需要 MediaSources（详情页自己拉），带上会让
            // 大媒体库响应又慢又大；ChildCount 给合集卡显示部数
            "Fields" to "Overview,ChildCount",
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
        val seen = existing.mapTo(mutableSetOf()) { it.serverKey + "|" + it.id }
        return existing + page.filter { seen.add(it.serverKey + "|" + it.id) }
    }
}

/**
 * 详情页纯逻辑（可单测）：收藏/已看乐观切换、从头播放、版本徽章文案、
 * 演职员与相似推荐的去重过滤。界面只负责把结果画出来、失败时回滚到旧条目。
 */
object DetailLogic {
    /** 有未看完的续播进度时才显示「继续播放 + 从头播放」双入口。 */
    fun hasResume(item: MediaItem): Boolean =
        item.playbackPositionTicks > 0 && !item.played

    /** 收藏切换的乐观新状态（请求失败时界面回滚到切换前的条目）。 */
    fun applyFavorite(item: MediaItem, favorite: Boolean): MediaItem =
        item.copy(isFavorite = favorite)

    /**
     * 已看切换的乐观新状态：标已看同时清掉续播进度（与服务器行为一致，
     * 避免标完已看还显示「继续播放」）；取消已看不动进度。
     */
    fun applyPlayed(item: MediaItem, played: Boolean): MediaItem =
        if (played) item.copy(played = true, playbackPositionTicks = 0,
            playedPercentage = null)
        else item.copy(played = false)

    /** 从头播放：清零续播位置，播放页按位置 0 起播，其余信息原样保留。 */
    fun restartItem(item: MediaItem): MediaItem =
        item.copy(playbackPositionTicks = 0, playedPercentage = null)

    fun favoriteLabel(isFavorite: Boolean): String =
        if (isFavorite) "★ 已收藏" else "☆ 收藏"

    fun playedLabel(played: Boolean): String =
        if (played) "✓ 已看" else "标记已看"

    /** 演职员展示：按服务器顺序，按 id+角色去重，上限 30 人。 */
    fun displayPeople(people: List<Person>, limit: Int = 30): List<Person> {
        val seen = mutableSetOf<String>()
        return people.filter { it.name.isNotBlank() }
            .filter { seen.add(it.id + "|" + (it.role ?: it.type ?: "")) }
            .take(limit.coerceAtLeast(0))
    }

    /**
     * 详情渲染前清洗服务器异常字段：显式 null 被解析成字符串、
     * 重复演职员/版本/流、超长简介、异常数值都可能让某个分类
     * 的电影详情闪退而剧集正常。清洗只动展示副本，不改服务器数据。
     */
    fun sanitizeForDetail(item: MediaItem): MediaItem {
        fun clean(value: String?): String? = value?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("null", true) }
        val people = item.people.mapNotNull { person ->
            val name = clean(person.name) ?: return@mapNotNull null
            person.copy(name = name, role = clean(person.role),
                type = clean(person.type),
                primaryImageTag = clean(person.primaryImageTag))
        }.distinctBy { it.id + "|" + it.name + "|" +
            (it.role ?: it.type ?: "") }.take(100)
        val sources = item.mediaSources.map { source ->
            source.copy(
                name = clean(source.name),
                container = clean(source.container),
                sizeBytes = source.sizeBytes?.takeIf { it > 0 },
                bitrate = source.bitrate?.takeIf { it > 0 },
                runTimeTicks = source.runTimeTicks?.takeIf { it > 0 },
                liveStreamId = clean(source.liveStreamId),
                path = clean(source.path),
                streams = source.streams.map { stream ->
                    stream.copy(
                        type = clean(stream.type) ?: "Other",
                        codec = clean(stream.codec),
                        language = clean(stream.language),
                        displayTitle = clean(stream.displayTitle),
                        title = clean(stream.title),
                        videoRangeType = clean(stream.videoRangeType),
                        videoRange = clean(stream.videoRange),
                        width = stream.width?.takeIf { it in 1..32768 },
                        height = stream.height?.takeIf { it in 1..32768 },
                        channels = stream.channels?.takeIf { it in 1..64 },
                        bitRate = stream.bitRate?.takeIf { it > 0 },
                        frameRate = stream.frameRate?.takeIf {
                            it.isFinite() && it > 0f && it < 1000f },
                    )
                }.distinctBy { it.index.toString() + "|" + it.type +
                    "|" + (it.codec ?: "") + "|" +
                    (it.language ?: "") }.take(100),
            )
        }.distinctBy { it.id.ifBlank { it.name ?: "" } +
            "|" + (it.path ?: "") }.take(20)
        return item.copy(
            name = clean(item.name) ?: "未命名",
            type = clean(item.type) ?: "Movie",
            overview = clean(item.overview)?.take(20_000),
            productionYear = item.productionYear
                ?.takeIf { it in 1..9999 },
            communityRating = item.communityRating
                ?.takeIf { it.isFinite() && it > 0.0 && it <= 100.0 },
            runTimeTicks = item.runTimeTicks?.takeIf { it > 0 },
            primaryImageTag = clean(item.primaryImageTag),
            backdropImageTag = clean(item.backdropImageTag),
            primaryBlurHash = clean(item.primaryBlurHash),
            backdropBlurHash = clean(item.backdropBlurHash),
            seriesName = clean(item.seriesName),
            seriesId = clean(item.seriesId),
            seasonName = clean(item.seasonName),
            seasonId = clean(item.seasonId),
            playbackPositionTicks = item.playbackPositionTicks
                .coerceAtLeast(0),
            unplayedItemCount = item.unplayedItemCount
                ?.takeIf { it >= 0 },
            playedPercentage = item.playedPercentage
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.coerceAtMost(100.0),
            mediaSources = sources,
            genres = item.genres.mapNotNull(::clean).distinct()
                .take(50),
            people = people,
            officialRating = clean(item.officialRating),
            chapters = item.chapters.filter { it.startTicks >= 0 }
                .distinctBy { it.startTicks }.take(500),
            artists = item.artists.mapNotNull(::clean).distinct(),
            album = clean(item.album),
            albumId = clean(item.albumId),
            albumArtist = clean(item.albumArtist),
            serverPath = clean(item.serverPath),
        )
    }

    /** 横行/网格条目按服务器+id 去重，避免 Lazy 列表重复 key 闪退。 */
    fun dedupeItems(items: List<MediaItem>): List<MediaItem> =
        items.filter { it.id.isNotBlank() }
            .distinctBy { it.serverKey + "|" + it.id }

    /** 相似推荐：去掉自己、按 id 去重，上限 20 部。 */
    fun filterSimilar(items: List<MediaItem>, selfId: String,
                      limit: Int = 20): List<MediaItem> {
        val seen = mutableSetOf<String>()
        return items.filter {
            it.id.isNotBlank() && it.id != selfId &&
                seen.add(it.serverKey + "|" + it.id) }
            .take(limit.coerceAtLeast(0))
    }

    /** 文件大小：B/KB/MB/GB/TB，保留一位小数（整数不带 .0）。 */
    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0) return ""
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024; unit++
        }
        val text = if (value >= 100 || value % 1.0 == 0.0) "%.0f".format(value)
            else "%.1f".format(value)
        return "$text ${units[unit]}"
    }

    /** 码率（bps）：>=1Mbps 显示 Mbps，否则 kbps。 */
    fun formatBitrate(bps: Int?): String {
        if (bps == null || bps <= 0) return ""
        return if (bps >= 1_000_000) "%.1f Mbps".format(bps / 1_000_000.0)
        else "%d kbps".format(bps / 1000)
    }

    /** 分辨率档位（按宽判，裁切过的电影高度不准）：4K/1080p/720p/480p。 */
    fun resolutionLabel(width: Int?, height: Int?): String? {
        val w = width ?: return null
        return when {
            w >= 3500 -> "4K"
            w >= 1800 -> "1080p"
            w >= 1100 -> "720p"
            w >= 600 -> "480p"
            height != null -> "${w}×${height}"
            else -> null
        }
    }

    /** 动态范围徽章：杜比视界/HDR10+/HDR10/HLG/SDR，判定不到返回 null。 */
    fun dynamicRangeLabel(stream: MediaStream?): String? {
        if (stream == null) return null
        val range = ((stream.videoRangeType ?: "") + (stream.videoRange ?: ""))
            .uppercase().replace(Regex("[^A-Z0-9]"), "")
        return when {
            range.contains("DOVI") || range.contains("DOLBYVISION") ||
                (stream.dvProfile ?: 0) > 0 -> "杜比视界"
            range.contains("HDR10PLUS") || range.contains("HDR10P") -> "HDR10+"
            range.contains("HDR10") -> "HDR10"
            range.contains("HLG") -> "HLG"
            range.contains("SDR") -> "SDR"
            range.isNotBlank() -> stream.videoRangeType ?: stream.videoRange
            else -> null
        }
    }

    /** 音频徽章：编码友好名 + 声道布局（如 TrueHD 7.1、E-AC-3 5.1、AAC 2.0）。 */
    fun audioLabel(stream: MediaStream?): String? {
        if (stream == null) return null
        val codec = when (stream.codec?.lowercase()) {
            "truehd" -> "TrueHD"
            "dts" -> "DTS"
            "eac3" -> "E-AC-3"
            "ac3" -> "AC-3"
            "aac" -> "AAC"
            "flac" -> "FLAC"
            "opus" -> "Opus"
            "mp3" -> "MP3"
            null, "" -> null
            else -> stream.codec.uppercase()
        } ?: return stream.displayTitle
        val layout = when (stream.channels) {
            8 -> "7.1"; 6 -> "5.1"; 2 -> "2.0"; 1 -> "1.0"
            null -> null
            else -> "${stream.channels} 声道"
        }
        return listOfNotNull(codec, layout).joinToString(" ")
    }

    /**
     * 资源版本徽章行：分辨率档位、实际尺寸、动态范围、视频编码、
     * 首选音频、容器、大小、总码率。缺哪项就不显示哪项，不留空徽章。
     */
    fun sourceBadges(source: MediaSource): List<String> {
        val video = source.videoStream
        val audio = source.audioStreams.firstOrNull { it.isDefault }
            ?: source.audioStreams.firstOrNull()
        return listOfNotNull(
            resolutionLabel(video?.width, video?.height),
            if (video?.width != null && video.height != null)
                "${video.width}×${video.height}" else null,
            dynamicRangeLabel(video),
            video?.codec?.uppercase()?.ifBlank { null },
            audioLabel(audio),
            source.container?.uppercase()?.ifBlank { null },
            formatFileSize(source.sizeBytes).ifBlank { null },
            formatBitrate(source.bitrate).ifBlank { null },
        ).distinct()
    }
}

/** 首页一个板块（继续观看/收藏/某库最新等）；key 同时用作焦点恢复键前缀。 */
data class HomeSection(
    val key: String,
    val title: String,
    val items: List<MediaItem>,
    val unplayedCount: Int? = null,
)

/**
 * 首页板块组装纯逻辑（可单测）：板块顺序、空板块隐藏、行内去重、
 * 精选轮播选片、按库最新行数上限、未看数文案。
 * 界面只负责把各接口结果喂进来、把返回的板块画出来。
 */
/**
 * 长按海报快捷菜单纯逻辑（参照 Infuse/Plex 长按菜单思路）：
 * 收藏/已看对影视条目都给；下载只给可直接播放的单条目
 * （电影/单集/视频，整剧下载走选集长按逐集下）；详情始终可进。
 */
object QuickMenuLogic {
    fun canDownload(item: MediaItem): Boolean =
        item.type in setOf("Movie", "Episode", "Video")

    fun canTogglePlayed(item: MediaItem): Boolean =
        item.type in setOf("Movie", "Episode", "Video", "Series")

    fun favoriteActionLabel(isFavorite: Boolean): String =
        if (isFavorite) "取消收藏" else "收藏"

    fun playedActionLabel(played: Boolean): String =
        if (played) "取消已看" else "标记已看"

    /** 想看（本地清单，与服务器收藏区分）：影视条目都给。 */
    fun canToggleWatchlist(item: MediaItem): Boolean =
        WatchlistLogic.canAdd(item)

    fun watchlistActionLabel(inWatchlist: Boolean): String =
        WatchlistLogic.actionLabel(inWatchlist)

    /** 继续观看/接下来长按才给「移除」（清进度/隐藏）。 */
    fun canRemoveFromResume(item: MediaItem, fromResume: Boolean): Boolean =
        fromResume && item.type in setOf("Movie", "Episode", "Video")
}

/**
 * 首页板块可配置显隐/排序纯逻辑（参照 Infuse Up Next List 设置思路）：
 * 板块键固定集合，library 代表全部「某库最新添加」行整组，
 * latest 是无库行时的回退行、与 library 同组显隐排序。
 * 存储格式 "key:1,key:0,..."（顺序即展示顺序，1=显示 0=隐藏）；
 * 解析容错：未知键丢弃、缺失键按默认顺序补到末尾并显示，
 * 旧版本/同步过来的配置不会让首页板块消失。
 */
object HomeSectionConfigLogic {
    val DEFAULT_KEYS = listOf(
        "featured", "libraries", "resume", "nextup",
        "favorites", "watchlist", CollectionLogic.SECTION_KEY,
        "random", "library")
    val LABELS = mapOf(
        "featured" to "精选推荐",
        "libraries" to "媒体库",
        "resume" to "继续观看",
        "nextup" to "接下来",
        "favorites" to "我的收藏",
        "watchlist" to "想看清单",
        CollectionLogic.SECTION_KEY to CollectionLogic.SECTION_TITLE,
        "random" to "随机推荐",
        "library" to "各库最新添加",
    )

    /** 解析为 (key, visible) 有序列表，始终包含全部默认键。 */
    fun parse(raw: String?): List<Pair<String, Boolean>> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<Pair<String, Boolean>>()
        raw?.split(",")?.forEach { part ->
            val kv = part.trim().split(":")
            val key = kv.firstOrNull()?.trim().orEmpty()
            if (key in DEFAULT_KEYS && seen.add(key)) {
                result += key to (kv.getOrNull(1)?.trim() != "0")
            }
        }
        val lateKeys = listOf(WatchlistLogic.SECTION_KEY,
            CollectionLogic.SECTION_KEY)
        DEFAULT_KEYS.forEach { key ->
            if (key !in lateKeys && seen.add(key)) {
                result += key to true
            }
        }
        // 旧版配置没有想看清单/合集键：依次插到「我的收藏」后面
        // 并显示，不沉到各库最新之后让用户找不到；用户排过序的
        // 以其为准（已在配置里的键不挪位置）
        lateKeys.forEach { key ->
            if (seen.add(key)) {
                val anchor = result.indexOfLast {
                    it.first == "favorites" ||
                        it.first in lateKeys }
                if (anchor >= 0) {
                    result.add(anchor + 1, key to true)
                } else {
                    result += key to true
                }
            }
        }
        return result
    }

    fun encode(config: List<Pair<String, Boolean>>): String =
        parse(config.joinToString(",") { (k, v) -> "$k:${if (v) 1 else 0}" })
            .joinToString(",") { (k, v) -> "$k:${if (v) 1 else 0}" }

    fun toggle(config: List<Pair<String, Boolean>>,
               key: String): List<Pair<String, Boolean>> =
        config.map { if (it.first == key) it.first to !it.second else it }

    /** 上移/下移一位（delta -1/+1），越界原样返回。 */
    fun move(config: List<Pair<String, Boolean>>, key: String,
             delta: Int): List<Pair<String, Boolean>> {
        val index = config.indexOfFirst { it.first == key }
        val target = index + delta
        if (index < 0 || target !in config.indices) return config
        val mutable = config.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        return mutable
    }

    fun isVisible(config: List<Pair<String, Boolean>>, key: String): Boolean =
        config.firstOrNull { it.first == key }?.second ?: true

    /** 板块 key 归组：library:xxx 与 latest 都归 library 组。 */
    fun groupKey(sectionKey: String): String = when {
        sectionKey.startsWith("library:") -> "library"
        sectionKey == "latest" -> "library"
        else -> sectionKey
    }

    /** 按配置顺序+显隐排列板块；同组多行保持原相对顺序。 */
    fun orderSections(sections: List<HomeSection>,
                      config: List<Pair<String, Boolean>>): List<HomeSection> {
        val order = config.filter { it.second }
            .mapIndexed { index, pair -> pair.first to index }.toMap()
        return sections
            .filter { groupKey(it.key) in order }
            .sortedBy { order[groupKey(it.key)] ?: Int.MAX_VALUE }
    }
}

/** 观看记录一条（按剧聚合后）：representative 是最近看的那一集/那部片。 */
data class HistoryEntry(
    val key: String,
    val title: String,
    val representative: MediaItem,
    val episodeCount: Int,
    val lastPlayedDate: String?,
    val dateLabel: String,
)

/**
 * 观看记录纯逻辑：单集按剧聚合（同剧多集合并成一条，显示已看集数与
 * 最近一集），电影/视频单条；按最近播放时间倒序；日期分今天/昨天/
 * 本周内/更早。日期只取 ISO 前 10 位 yyyy-MM-dd 比较，不做时区换算
 * （服务器时间与本地差几小时只影响临界归组，可接受）。
 */
object HistoryLogic {
    fun group(items: List<MediaItem>, today: String): List<HistoryEntry> {
        val watched = items.filter {
            it.lastPlayedDate != null || it.played ||
                it.playbackPositionTicks > 0
        }
        val groups = LinkedHashMap<String, MutableList<MediaItem>>()
        for (item in watched) {
            val key = if (item.type == "Episode" && item.seriesId != null)
                item.serverKey + "|series|" + item.seriesId
            else item.serverKey + "|item|" + item.id
            groups.getOrPut(key) { mutableListOf() } += item
        }
        return groups.map { (key, list) ->
            val sorted = list.sortedByDescending { it.lastPlayedDate ?: "" }
            val rep = sorted.first()
            val isSeriesGroup = rep.type == "Episode" && rep.seriesId != null
            HistoryEntry(
                key = key,
                title = if (isSeriesGroup) rep.seriesName ?: rep.name
                    else rep.name,
                representative = rep,
                episodeCount = if (isSeriesGroup) list.size else 0,
                lastPlayedDate = rep.lastPlayedDate,
                dateLabel = dateLabel(rep.lastPlayedDate, today),
            )
        }.sortedByDescending { it.lastPlayedDate ?: "" }
    }

    fun dateLabel(iso: String?, today: String): String {
        val date = iso?.take(10).orEmpty()
        if (date.length != 10 || today.length != 10) return "更早"
        val days = daysBetween(date, today) ?: return "更早"
        return when {
            days <= 0 -> "今天"
            days == 1 -> "昨天"
            days <= 7 -> "本周"
            else -> "更早"
        }
    }

    /** yyyy-MM-dd 相差天数（to - from），格式不对返回 null。 */
    fun daysBetween(from: String, to: String): Int? {
        fun parse(d: String): Int? {
            val parts = d.split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val day = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || day !in 1..31) return null
            // Howard Hinnant days-from-civil，纯整数可单测
            val yy = if (m <= 2) y - 1 else y
            val era = (if (yy >= 0) yy else yy - 399) / 400
            val yoe = yy - era * 400
            val mp = (m + 9) % 12
            val doy = (153 * mp + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146097 + doe
        }
        val a = parse(from) ?: return null
        val b = parse(to) ?: return null
        return b - a
    }

    /** 记录行副标题：剧显示已看集数+最近一集，电影显示年份/已看完。 */
    fun subtitle(entry: HistoryEntry): String {
        val rep = entry.representative
        return if (entry.episodeCount > 0) {
            listOfNotNull(
                "看过 ${entry.episodeCount} 集",
                listOfNotNull(
                    rep.parentIndexNumber?.let { "S$it" },
                    rep.indexNumber?.let { "E$it" },
                ).joinToString("").ifBlank { null }
                    ?.let { "最近 $it" },
                if (rep.played) "最近一集已看完"
                else if (rep.progressFraction > 0f)
                    "看到 ${(rep.progressFraction * 100).toInt()}%"
                else null,
            ).joinToString("  ·  ")
        } else {
            listOfNotNull(
                rep.productionYear?.toString(),
                if (rep.played) "已看完"
                else if (rep.progressFraction > 0f)
                    "看到 ${(rep.progressFraction * 100).toInt()}%"
                else null,
            ).joinToString("  ·  ")
        }
    }
}

/**
 * 详情页背景图取色氛围纯逻辑（参照 Infuse/Plex 详情氛围思路）：
 * 对小尺寸缩略图像素按色相分桶、饱和度加权，取主导色相的平均色；
 * 近黑/近白/灰像素不参与（不然氛围色总是灰的）。纯整数/浮点运算，
 * 不依赖 Android Bitmap，可单测。低性能盒子只解码 64px 小图采样。
 */
object DominantColorLogic {
    /** pixels 为 ARGB 数组；无足够彩色像素返回 null（界面用默认底色）。 */
    fun fromPixels(pixels: IntArray): Int? {
        if (pixels.isEmpty()) return null
        val buckets = 12
        val weight = DoubleArray(buckets)
        val sumR = DoubleArray(buckets)
        val sumG = DoubleArray(buckets)
        val sumB = DoubleArray(buckets)
        var colorful = 0
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val max = maxOf(r, g, b); val min = minOf(r, g, b)
            val lightness = (max + min) / 510f
            if (lightness < 0.08f || lightness > 0.94f) continue
            val delta = (max - min) / 255f
            val saturation = if (delta == 0f) 0f
                else delta / (1f - kotlin.math.abs(2f * lightness - 1f))
            if (saturation < 0.18f) continue
            colorful++
            val hue = hueOf(r, g, b, max, min)
            val bucket = ((hue / 360f) * buckets).toInt()
                .coerceIn(0, buckets - 1)
            val w = saturation.toDouble()
            weight[bucket] += w
            sumR[bucket] += r * w; sumG[bucket] += g * w
            sumB[bucket] += b * w
        }
        if (colorful < pixels.size / 50) return null
        var best = -1; var bestWeight = 0.0
        for (i in 0 until buckets) {
            if (weight[i] > bestWeight) { bestWeight = weight[i]; best = i }
        }
        if (best < 0 || bestWeight <= 0) return null
        val r = (sumR[best] / bestWeight).toInt().coerceIn(0, 255)
        val g = (sumG[best] / bestWeight).toInt().coerceIn(0, 255)
        val b = (sumB[best] / bestWeight).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun hueOf(r: Int, g: Int, b: Int, max: Int, min: Int): Float {
        if (max == min) return 0f
        val d = (max - min).toFloat()
        val h = when (max) {
            r -> ((g - b) / d + if (g < b) 6f else 0f) * 60f
            g -> ((b - r) / d + 2f) * 60f
            else -> ((r - g) / d + 4f) * 60f
        }
        return h
    }

    /**
     * 氛围色调整：保留色相，把明度压到适合做背景渐变的范围
     * （暗色主题压暗、亮色主题提亮），饱和度适中不刺眼。
     */
    fun ambienceArgb(argb: Int, dark: Boolean): Int {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        val hue = hueOf((r * 255).toInt(), (g * 255).toInt(),
            (b * 255).toInt(), (max * 255).toInt(), (min * 255).toInt())
        val lightness = (max + min) / 2f
        val saturation = if (max == min) 0f else {
            val d = max - min
            if (lightness > 0.5f) d / (2f - max - min) else d / (max + min)
        }
        val targetL = if (dark) lightness.coerceIn(0.16f, 0.30f)
            else lightness.coerceIn(0.78f, 0.88f)
        val targetS = saturation.coerceIn(0.30f, 0.65f)
        return hslToArgb(hue, targetS, targetL)
    }

    private fun hslToArgb(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return (0xFF shl 24) or
            (((r + m) * 255).toInt().coerceIn(0, 255) shl 16) or
            (((g + m) * 255).toInt().coerceIn(0, 255) shl 8) or
            ((b + m) * 255).toInt().coerceIn(0, 255)
    }
}

object HomeLogic {
    /** 按库最新最多显示几行（库很多时首页不无限拉长，全部库仍可在媒体库页进）。 */
    const val MAX_LIBRARY_ROWS = 6
    const val FEATURED_LIMIT = 5

    private val visibleTypes =
        setOf("Movie", "Series", "Episode", "Video", CollectionLogic.TYPE)

    /** 行内去重（保序）、过滤非影视条目与 excludeIds、上限 limit。 */
    fun dedupe(items: List<MediaItem>, excludeIds: Set<String> = emptySet(),
               limit: Int = Int.MAX_VALUE): List<MediaItem> {
        val seen = excludeIds.toMutableSet()
        return items.filter { it.id.isNotBlank() && it.type in visibleTypes }
            .filter { seen.add(it.serverKey + "|" + it.id) }
            .take(limit.coerceAtLeast(0))
    }

    /**
     * 精选轮播选片：优先随机池，其次收藏、最新补位；有横版背景图的排前面
     * （轮播是大横图，没背景图的竖海报裁出来不好看），同组保原序。
     * 只选电影/剧集/视频，单集不进轮播（点进去应是整部剧的详情）。
     */
    fun featuredItems(random: List<MediaItem>, favorites: List<MediaItem>,
                      latest: List<MediaItem>,
                      limit: Int = FEATURED_LIMIT): List<MediaItem> {
        // 单集与合集不进轮播：轮播点进去应是整部片/剧的详情，
        // 合集在下方「合集」板块单独成行
        val pool = dedupe(random + favorites + latest)
            .filter { it.type != "Episode" && !it.isCollection }
        val (withBackdrop, without) = pool.partition { it.backdropImageTag != null }
        return (withBackdrop + without).take(limit.coerceAtLeast(0))
    }

    /** 某媒体库最新板块的 key（焦点恢复键形如 "library:<库id>:<条目id>"）。 */
    fun librarySectionKey(libraryId: String): String = "library:$libraryId"

    /** 媒体库类型中文名（CollectionType 原始值如 movies 不直接上屏）。 */
    fun libraryTypeLabel(collectionType: String?): String? =
        when (collectionType?.lowercase()) {
            "movies" -> "电影"
            "tvshows" -> "电视剧"
            "music" -> "音乐"
            "photos" -> "照片"
            "books" -> "书籍"
            "homevideos" -> "家庭视频"
            "boxsets" -> "合集"
            "playlists" -> "播放列表"
            "mixed", "" , null -> null
            else -> collectionType
        }

    /** 未看数文案：拿不到（null）或为 0 时不显示，不硬凑。 */
    fun unplayedLabel(count: Int?): String? =
        count?.takeIf { it > 0 }?.let { "未看 $it" }

    /** 板块标题带未看数，如「电影 · 未看 12」；没未看数就只有标题。 */
    fun sectionTitle(title: String, unplayedCount: Int?): String =
        unplayedLabel(unplayedCount)?.let { "$title · $it" } ?: title

    /**
     * 组装首页板块，顺序：继续观看、接下来、收藏、想看清单、
     * 随机推荐、各库最新添加（实际展示顺序/显隐再按用户板块
     * 配置排）。空板块不显示；随机行去掉已进轮播/收藏/想看的
     * 条目，避免同一部片连着出现三次；按库最新为空（无库或
     * 接口全失败）时回退到全局最新一行，不让首页没新片行。
     */
    fun assemble(resume: List<MediaItem>, nextUp: List<MediaItem>,
                 favorites: List<MediaItem>, random: List<MediaItem>,
                 featured: List<MediaItem>,
                 libraryRows: List<HomeSection>,
                 globalLatest: List<MediaItem>,
                 watchlist: List<MediaItem> = emptyList(),
                 collections: List<MediaItem> = emptyList()):
                     List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        fun add(key: String, title: String, items: List<MediaItem>,
                unplayedCount: Int? = null) {
            val cleaned = dedupe(items)
            if (cleaned.isNotEmpty()) {
                sections += HomeSection(key, title, cleaned, unplayedCount)
            }
        }
        add("resume", "继续观看", resume)
        add("nextup", "接下来", nextUp)
        add("favorites", "我的收藏", favorites)
        add(WatchlistLogic.SECTION_KEY, WatchlistLogic.SECTION_TITLE,
            watchlist)
        // 合集板块：服务器无合集时 collections 为空，板块自动隐藏
        add(CollectionLogic.SECTION_KEY, CollectionLogic.SECTION_TITLE,
            collections)
        val randomCleaned = dedupe(random,
            excludeIds = (featured + favorites + watchlist)
                .mapTo(mutableSetOf()) { it.serverKey + "|" + it.id })
        if (randomCleaned.isNotEmpty()) {
            sections += HomeSection("random", "随机推荐", randomCleaned)
        }
        var libraryRowCount = 0
        for (row in libraryRows) {
            if (libraryRowCount >= MAX_LIBRARY_ROWS) break
            val before = sections.size
            add(row.key, row.title, row.items, row.unplayedCount)
            if (sections.size > before) libraryRowCount++
        }
        if (libraryRowCount == 0) add("latest", "最新添加", globalLatest)
        return sections
    }
}

/** 搜索联想词（SearchHints 接口）：name 是可点选的词，type 标明它是什么。 */
data class SearchHint(
    val name: String,
    val type: String? = null,
    val productionYear: Int? = null,
    val itemId: String? = null,
)

/** 搜索结果一个分组（电影/电视剧/单集/视频）；演职员单独走 people。 */
data class SearchGroup(
    val key: String,
    val title: String,
    val items: List<MediaItem>,
)

/** 一次搜索的分组结果：条目分组 + 演职员，空分组不出现。 */
data class SearchResults(
    val groups: List<SearchGroup> = emptyList(),
    val people: List<Person> = emptyList(),
) {
    val isEmpty: Boolean get() = groups.isEmpty() && people.isEmpty()
    val itemCount: Int get() = groups.sumOf { it.items.size }
}

/**
 * 搜索纯逻辑（可单测）：结果分组组装、联想词去重、类型中文名。
 * 分组顺序电影 → 电视剧 → 单集 → 视频，演职员由界面排在最后；
 * 组内保服务器相关度顺序，只按 id 去重（分页追加可能重叠）。
 */
object SearchLogic {
    /** 条目每页条数（分页加载更多）；人物一次最多取这么多。 */
    const val PAGE_SIZE = 60
    const val PEOPLE_LIMIT = 30
    const val HINT_LIMIT = 8
    /** 输入停顿多久后自动搜（防抖），太短费服务器、太长显得迟钝。 */
    const val DEBOUNCE_MS = 450L

    private val groupOrder = listOf(
        "Movie" to "电影",
        "Series" to "电视剧",
        CollectionLogic.TYPE to CollectionLogic.SECTION_TITLE,
        "Episode" to "单集",
        "Video" to "视频",
    )

    fun typeLabel(type: String?): String? = when (type) {
        "Movie" -> "电影"
        "Series" -> "电视剧"
        "Episode" -> "单集"
        "Video" -> "视频"
        "Person" -> "演职员"
        "BoxSet" -> "合集"
        else -> null
    }

    /**
     * 组装分组结果：条目按类型分桶（合集单独成组；未知类型不进
     * 搜索结果，避免点进去
     * 无处可去），按 id 去重；人物按 id 去重、过滤无 id/无名（点不进作品页）。
     */
    fun group(items: List<MediaItem>, people: List<Person>): SearchResults {
        val seenItems = mutableSetOf<String>()
        val deduped = items.filter {
            it.id.isNotBlank() && seenItems.add(it.serverKey + "|" + it.id)
        }
        val groups = groupOrder.mapNotNull { (type, title) ->
            val bucket = deduped.filter { it.type == type }
            if (bucket.isEmpty()) null else SearchGroup(type, title, bucket)
        }
        val seenPeople = mutableSetOf<String>()
        val cleanedPeople = people
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .filter { seenPeople.add(it.serverKey + "|" + it.id) }
            .take(PEOPLE_LIMIT)
        return SearchResults(groups, cleanedPeople)
    }

    /**
     * 联想词清理：去掉与当前输入完全相同的词（点了没变化）、按词去重
     * （同名电影和剧集只留一个 Chip，点选都是按词重搜）、上限 8 个。
     */
    fun dedupeHints(hints: List<SearchHint>, query: String): List<SearchHint> {
        val seen = mutableSetOf(query.trim().lowercase())
        return hints.filter { it.name.isNotBlank() }
            .filter { seen.add(it.name.trim().lowercase()) }
            .take(HINT_LIMIT)
    }

    /** 空结果提示文案（搜过且什么都没找到时显示）。 */
    fun emptyMessage(term: String): String =
        "没有找到「${term.trim()}」相关的内容，换个关键词试试"
}

/**
 * 搜索历史纯逻辑（可单测）：最近搜的排前面、重复搜的移到最前、
 * 上限 12 条；持久化编码用单元分隔符拼接（词里的分隔符/换行先剔除）。
 * 只在明确搜索时记录（点搜索按钮/联想词/结果），防抖自动搜的
 * 中间词不记录，避免历史里全是半截词。
 */
object SearchHistoryLogic {
    const val MAX_ENTRIES = 12
    private const val SEPARATOR = "\u001F"

    /** 清理一个搜索词：去首尾空白、剔除分隔符与换行；清理后为空返回 null。 */
    fun clean(term: String): String? = term
        .replace(SEPARATOR, " ")
        .replace(Regex("[\\r\\n\\t]"), " ")
        .trim()
        .ifBlank { null }

    /** 加入一条历史：已存在的（忽略大小写）先移除再置顶，超上限截断。 */
    fun add(history: List<String>, term: String): List<String> {
        val cleaned = clean(term) ?: return sanitize(history)
        val rest = sanitize(history)
            .filterNot { it.equals(cleaned, ignoreCase = true) }
        return (listOf(cleaned) + rest).take(MAX_ENTRIES)
    }

    /** 删除一条历史（忽略大小写匹配）。 */
    fun remove(history: List<String>, term: String): List<String> =
        sanitize(history).filterNot { it.equals(term.trim(), ignoreCase = true) }

    /** 整理一份历史：逐条清理、去重（忽略大小写，保首次出现）、截断上限。 */
    fun sanitize(history: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        return history.mapNotNull { clean(it) }
            .filter { seen.add(it.lowercase()) }
            .take(MAX_ENTRIES)
    }

    fun encode(history: List<String>): String =
        sanitize(history).joinToString(SEPARATOR)

    fun decode(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList()
        else sanitize(raw.split(SEPARATOR))
}

/** 搜索第一页合并结果：条目已按匹配度排序，分页信息仍按服务器口径。 */
data class SearchFetch(
    val items: List<MediaItem>,
    val serverTotal: Int,
    val nextStart: Int,
    val lastPageSize: Int,
    /** 本地包含/模糊匹配多找出的条目数（服务器总数之外）。 */
    val localExtraCount: Int,
)

/**
 * 搜索匹配纯逻辑（可单测）：包含匹配 + 模糊匹配 + 拼音匹配。
 * 背景：Emby/Jellyfin 的 SearchTerm 对中文标题基本只做前缀/分词匹配，
 * 搜「虫子」找不到「爆笑虫子」；客户端拉候选池在本地按本逻辑匹配兜底。
 * 匹配度分档：精确 > 开头 > 包含 > 拼音首字母/全拼 > 子序列（少字）>
 * 拆字全含；合并时服务器结果保底分，避免模糊结果淹没服务器相关结果。
 */
object SearchMatchLogic {
    /** 服务器返回但标题不匹配（如简介命中）的保底分：高于模糊、低于包含。 */
    const val SERVER_BASE_SCORE = 66

    /** 归一化：小写、去掉空格与标点符号，只留字母/数字/汉字。 */
    fun normalize(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    /** 标题全拼（无声调连写）；非汉字字母/数字原样保留，表外汉字跳过。 */
    fun fullPinyin(title: String): String = buildString {
        for (c in title.lowercase()) {
            val py = PinyinTable.map[c]
            when {
                py != null -> append(py)
                c.isLetterOrDigit() && c.code < 128 -> append(c)
            }
        }
    }

    /** 标题拼音首字母（如「爆笑虫子」-> bxcz）；英文词取每词首字母。 */
    fun pinyinInitials(title: String): String = buildString {
        var prevWasLatinLetter = false
        for (c in title.lowercase()) {
            val py = PinyinTable.map[c]
            when {
                py != null -> { append(py[0]); prevWasLatinLetter = false }
                c in 'a'..'z' || c in '0'..'9' -> {
                    if (!prevWasLatinLetter) append(c)
                    prevWasLatinLetter = c in 'a'..'z'
                }
                else -> prevWasLatinLetter = false
            }
        }
    }

    /** 子序列判定：query 的字符按顺序在 text 中依次出现（允许少字/间隔）。 */
    fun isSubsequence(query: String, text: String): Boolean {
        if (query.isEmpty()) return false
        var i = 0
        for (c in text) {
            if (c == query[i]) {
                i++
                if (i == query.length) return true
            }
        }
        return false
    }

    /**
     * 标题与搜索词的匹配分；不匹配返回 null。分越高越靠前。
     * 英文大小写、空格、标点差异先归一化再比。
     */
    fun score(title: String, query: String): Int? {
        val q = normalize(query)
        if (q.isEmpty() || title.isBlank()) return null
        val t = normalize(title)
        var best: Int? = null
        fun offer(value: Int) {
            if (best == null || value > best!!) best = value
        }
        when {
            t == q -> offer(100)
            t.startsWith(q) -> offer(92)
            t.contains(q) -> offer(84)
        }
        val queryIsLatin = q.all { it.code < 128 }
        if (queryIsLatin && q.length >= 2) {
            val initials = pinyinInitials(title)
            val full = fullPinyin(title)
            // ü 输入习惯 u/v 两种都认
            val fullAlt = full.replace('v', 'u')
            when {
                initials == q -> offer(78)
                initials.startsWith(q) -> offer(74)
                initials.contains(q) -> offer(70)
            }
            when {
                full.startsWith(q) || fullAlt.startsWith(q) -> offer(68)
                full.contains(q) || fullAlt.contains(q) -> offer(64)
            }
            if (q.length >= 3 && isSubsequence(q, initials)) offer(56)
        }
        if (q.length >= 2 && isSubsequence(q, t)) offer(60)
        if (q.length >= 2 && q.all { it in t }) offer(48)
        return best
    }

    /**
     * 合并服务器结果与本地候选池匹配：按 id 去重（保留高分），
     * 按匹配分降序、同分保原序（服务器结果在前）。
     * 本地只收标题真匹配的；服务器结果即使标题不匹配也保留（保底分）。
     */
    fun mergeResults(serverItems: List<MediaItem>,
                     localPool: List<MediaItem>,
                     query: String): List<MediaItem> {
        val scored = LinkedHashMap<String, Pair<MediaItem, Int>>()
        fun put(item: MediaItem, score: Int) {
            val old = scored[item.id]
            if (old == null || score > old.second) scored[item.id] = item to score
        }
        for (item in serverItems) {
            if (item.id.isBlank()) continue
            put(item, maxOf(score(item.name, query) ?: 0, SERVER_BASE_SCORE))
        }
        for (item in localPool) {
            if (item.id.isBlank()) continue
            val s = score(item.name, query) ?: continue
            put(item, s)
        }
        return scored.values
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /** 人物合并同理：服务器人物 + 本地人物池包含/拼音匹配。 */
    fun mergePeople(serverPeople: List<Person>,
                    localPool: List<Person>,
                    query: String): List<Person> {
        val scored = LinkedHashMap<String, Pair<Person, Int>>()
        fun put(person: Person, score: Int) {
            val old = scored[person.id]
            if (old == null || score > old.second) {
                scored[person.id] = person to score
            }
        }
        for (person in serverPeople) {
            if (person.id.isBlank() || person.name.isBlank()) continue
            put(person, maxOf(score(person.name, query) ?: 0, SERVER_BASE_SCORE))
        }
        for (person in localPool) {
            if (person.id.isBlank() || person.name.isBlank()) continue
            val s = score(person.name, query) ?: continue
            put(person, s)
        }
        return scored.values
            .sortedByDescending { it.second }
            .map { it.first }
            .take(SearchLogic.PEOPLE_LIMIT)
    }
}
