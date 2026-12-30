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
