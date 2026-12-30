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
    val seasonName: String? = null,
    val indexNumber: Int? = null,
    val parentIndexNumber: Int? = null,
    val playbackPositionTicks: Long = 0,
    val played: Boolean = false,
    val mediaSources: List<MediaSource> = emptyList(),
) {
    val isPlayable: Boolean get() = type in setOf("Movie", "Episode", "Video", "Audio")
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
