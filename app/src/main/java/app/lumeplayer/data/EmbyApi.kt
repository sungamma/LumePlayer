package app.lumeplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Emby API 客户端（预留 Jellyfin 兼容：两者接口大体一致，差异点集中在此类）。
 * 保留服务器反向代理路径前缀；token 只走请求头/直连参数，不打日志。
 */
class EmbyApi(private val session: ServerSession?) {
    companion object {
        const val CLIENT_NAME = "LumePlayer"
        const val VERSION = "0.1.0"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        val deviceId: String = UUID.randomUUID().toString().replace("-", "").take(16)

        fun normalizeServerUrl(raw: String): String {
            var url = raw.trim().trimEnd('/')
            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
            return url
        }
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun authHeader(token: String?): String {
        val base = "MediaBrowser Client=\"$CLIENT_NAME\", Device=\"Android\", " +
            "DeviceId=\"$deviceId\", Version=\"$VERSION\""
        return if (token.isNullOrBlank()) base else "$base, Token=\"$token\""
    }

    private suspend fun request(
        method: String, path: String, body: JSONObject? = null,
        baseUrl: String = session?.serverUrl ?: "", token: String? = session?.accessToken,
    ): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("X-Emby-Authorization", authHeader(token))
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("X-Emby-Token", token)
        when (method) {
            "POST" -> builder.post((body?.toString() ?: "{}").toRequestBody(JSON))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
        http.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ApiException(resp.code, "服务器返回 ${resp.code}")
            if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }

    suspend fun login(serverUrlRaw: String, userName: String, password: String): ServerSession {
        val base = normalizeServerUrl(serverUrlRaw)
        val body = JSONObject().put("Username", userName).put("Pw", password)
        val json = request("POST", "/Users/AuthenticateByName", body, base, null)
        val user = json.optJSONObject("User") ?: throw ApiException(0, "登录响应缺少用户信息")
        return ServerSession(
            serverUrl = base,
            userId = user.optString("Id"),
            userName = user.optString("Name", userName),
            accessToken = json.optString("AccessToken"),
            serverName = json.optString("ServerId").ifBlank { null },
        )
    }

    suspend fun libraries(): List<LibraryView> {
        val s = requireSession()
        val json = request("GET", "/Users/${s.userId}/Views")
        return json.optJSONArray("Items").toList().map {
            LibraryView(it.optString("Id"), it.optString("Name"),
                it.optString("CollectionType").ifBlank { null })
        }
    }

    suspend fun resumeItems(limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val json = request("GET",
            "/Users/${s.userId}/Items/Resume?Limit=$limit&Fields=Overview,MediaSources&MediaTypes=Video")
        return json.optJSONArray("Items").toList().map(::parseItem)
    }

    suspend fun latestItems(parentId: String?, limit: Int = 20): List<MediaItem> {
        val s = requireSession()
        val parent = if (parentId != null) "&ParentId=$parentId" else ""
        val json = request("GET", "/Users/${s.userId}/Items/Latest?Limit=$limit$parent&Fields=Overview")
        // Latest 直接返回数组
        return if (json.has("Items")) json.optJSONArray("Items").toList().map(::parseItem)
        else emptyList()
    }

    suspend fun items(parentId: String, limit: Int = 100, startIndex: Int = 0): List<MediaItem> {
        val s = requireSession()
        val json = request("GET",
            "/Users/${s.userId}/Items?ParentId=$parentId&Recursive=true" +
            "&IncludeItemTypes=Movie,Series,Episode,Video&SortBy=SortName&SortOrder=Ascending" +
            "&StartIndex=$startIndex&Limit=$limit&Fields=Overview,MediaSources")
        return json.optJSONArray("Items").toList().map(::parseItem)
    }

    suspend fun itemDetail(itemId: String): MediaItem {
        val s = requireSession()
        val json = request("GET", "/Users/${s.userId}/Items/$itemId")
        return parseItem(json)
    }

    suspend fun search(term: String, limit: Int = 40): List<MediaItem> {
        val s = requireSession()
        val q = URLEncoder.encode(term, "UTF-8")
        val json = request("GET",
            "/Users/${s.userId}/Items?SearchTerm=$q&Recursive=true" +
            "&IncludeItemTypes=Movie,Series,Episode&Limit=$limit&Fields=Overview")
        return json.optJSONArray("Items").toList().map(::parseItem)
    }

    fun imageUrl(item: MediaItem, type: String = "Primary", maxWidth: Int = 480): String? {
        val s = session ?: return null
        val tag = if (type == "Backdrop") item.backdropImageTag else item.primaryImageTag
        val tagPart = if (tag != null) "&tag=$tag" else ""
        return "${s.serverUrl}/Items/${item.id}/Images/$type?maxWidth=$maxWidth&quality=85$tagPart"
    }

    /** 直连（Direct Play）地址：原文件，不转码。带 api_key 供投屏/外部设备使用。 */
    fun directStreamUrl(itemId: String, mediaSourceId: String?): String {
        val s = requireSession()
        val ms = if (mediaSourceId != null) "&MediaSourceId=$mediaSourceId" else ""
        return "${s.serverUrl}/Videos/$itemId/stream?static=true$ms&api_key=${s.accessToken}"
    }

    fun streamHeaders(): Map<String, String> {
        val s = requireSession()
        return mapOf(
            "X-Emby-Token" to s.accessToken,
            "X-Emby-Authorization" to authHeader(s.accessToken),
            "User-Agent" to "$CLIENT_NAME/$VERSION",
        )
    }

    // ---- 播放进度上报 ----
    suspend fun reportPlaying(itemId: String, mediaSourceId: String?, positionTicks: Long,
                              playSessionId: String, isPaused: Boolean = false) {
        request("POST", "/Sessions/Playing", playbackBody(itemId, mediaSourceId, positionTicks, playSessionId, isPaused))
    }

    suspend fun reportProgress(itemId: String, mediaSourceId: String?, positionTicks: Long,
                               playSessionId: String, isPaused: Boolean) {
        request("POST", "/Sessions/Playing/Progress",
            playbackBody(itemId, mediaSourceId, positionTicks, playSessionId, isPaused))
    }

    suspend fun reportStopped(itemId: String, mediaSourceId: String?, positionTicks: Long,
                              playSessionId: String) {
        request("POST", "/Sessions/Playing/Stopped",
            playbackBody(itemId, mediaSourceId, positionTicks, playSessionId, false))
    }

    suspend fun markPlayed(itemId: String) {
        val s = requireSession()
        request("POST", "/Users/${s.userId}/PlayedItems/$itemId")
    }

    private fun playbackBody(itemId: String, mediaSourceId: String?, positionTicks: Long,
                             playSessionId: String, isPaused: Boolean): JSONObject =
        JSONObject()
            .put("ItemId", itemId)
            .put("MediaSourceId", mediaSourceId ?: itemId)
            .put("PositionTicks", positionTicks)
            .put("PlaySessionId", playSessionId)
            .put("IsPaused", isPaused)
            .put("PlayMethod", "DirectStream")
            .put("CanSeek", true)

    private fun requireSession(): ServerSession =
        session ?: throw ApiException(0, "尚未登录")

    class ApiException(val code: Int, message: String) : Exception(message)

    // ---- JSON 解析 ----
    private fun JSONArray?.toList(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun parseItem(j: JSONObject): MediaItem {
        val userData = j.optJSONObject("UserData")
        val imageTags = j.optJSONObject("ImageTags")
        val backdropTags = j.optJSONArray("BackdropImageTags")
        return MediaItem(
            id = j.optString("Id"),
            name = j.optString("Name"),
            type = j.optString("Type"),
            overview = j.optString("Overview").ifBlank { null },
            productionYear = j.optInt("ProductionYear").takeIf { it > 0 },
            communityRating = j.optDouble("CommunityRating").takeIf { !it.isNaN() && it > 0 },
            runTimeTicks = j.optLong("RunTimeTicks").takeIf { it > 0 },
            primaryImageTag = imageTags?.optString("Primary")?.ifBlank { null },
            backdropImageTag = backdropTags?.optString(0)?.ifBlank { null },
            seriesName = j.optString("SeriesName").ifBlank { null },
            seasonName = j.optString("SeasonName").ifBlank { null },
            indexNumber = j.optInt("IndexNumber").takeIf { j.has("IndexNumber") },
            parentIndexNumber = j.optInt("ParentIndexNumber").takeIf { j.has("ParentIndexNumber") },
            playbackPositionTicks = userData?.optLong("PlaybackPositionTicks") ?: 0,
            played = userData?.optBoolean("Played") ?: false,
            mediaSources = j.optJSONArray("MediaSources").toList().map(::parseSource),
        )
    }

    private fun parseSource(j: JSONObject): MediaSource = MediaSource(
        id = j.optString("Id"),
        name = j.optString("Name").ifBlank { null },
        container = j.optString("Container").ifBlank { null },
        sizeBytes = j.optLong("Size").takeIf { it > 0 },
        bitrate = j.optInt("Bitrate").takeIf { it > 0 },
        runTimeTicks = j.optLong("RunTimeTicks").takeIf { it > 0 },
        isInfiniteStream = j.optBoolean("IsInfiniteStream"),
        liveStreamId = j.optString("LiveStreamId").ifBlank { null },
        streams = j.optJSONArray("MediaStreams").toList().map(::parseStream),
    )

    private fun parseStream(j: JSONObject): MediaStream = MediaStream(
        index = j.optInt("Index"),
        type = j.optString("Type"),
        codec = j.optString("Codec").ifBlank { null },
        language = j.optString("Language").ifBlank { null },
        displayTitle = j.optString("DisplayTitle").ifBlank { null },
        title = j.optString("Title").ifBlank { null },
        isExternal = j.optBoolean("IsExternal"),
        isDefault = j.optBoolean("IsDefault"),
        videoRangeType = j.optString("VideoRangeType").ifBlank { null },
        videoRange = j.optString("VideoRange").ifBlank { null },
        dvProfile = when {
            j.has("DvProfile") && !j.isNull("DvProfile") ->
                j.optString("DvProfile").toIntOrNull() ?: j.optInt("DvProfile").takeIf { it > 0 }
            else -> null
        },
        width = j.optInt("Width").takeIf { it > 0 },
        height = j.optInt("Height").takeIf { it > 0 },
        channels = j.optInt("Channels").takeIf { it > 0 },
    )
}
