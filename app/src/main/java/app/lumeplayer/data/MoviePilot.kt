package app.lumeplayer.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * MoviePilot 集成（wei 已装好 MoviePilot + PT 站点）：
 * LumePlayer 只做通用客户端，调用 MoviePilot 自己的 REST API
 * （X-API-KEY 鉴权），不内置任何站点/资源。搜片走 TMDB
 * 元数据，订阅/挑资源下载交给 MoviePilot 下载整理后通知
 * Emby/Jellyfin 入库，播放链路不变。
 * API Key 是管理员级权限：只存本机加密存储，不随配置同步。
 */
data class MoviePilotConfig(val baseUrl: String = "", val apiKey: String = "") {
    val configured: Boolean get() = baseUrl.isNotBlank() && apiKey.isNotBlank()
}

class MoviePilotStore(context: Context) {
    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "moviepilot_config", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    fun load(): MoviePilotConfig = MoviePilotConfig(
        baseUrl = prefs?.getString("base_url", "") ?: "",
        apiKey = prefs?.getString("api_key", "") ?: "",
    )

    fun save(config: MoviePilotConfig) {
        prefs?.edit()
            ?.putString("base_url", MoviePilotLogic.normalizeBaseUrl(config.baseUrl))
            ?.putString("api_key", config.apiKey.trim())
            ?.apply()
    }

    fun clear() { prefs?.edit()?.clear()?.apply() }
}

data class MpMedia(
    val tmdbId: Int,
    val title: String,
    val year: String,
    val type: String, // 电影 / 电视剧
    val poster: String,
    val overview: String,
    val rating: Double,
    val inLibrary: Boolean,
    val mediaSource: String = "themoviedb",
    val mediaId: String = "",
)

data class MpTorrent(
    val title: String,
    val siteName: String,
    val sizeBytes: Long,
    val seeders: Int,
    val free: Boolean,
    /** 原始 torrent_info / media_info JSON，点选下载时原样回传。 */
    val torrentJson: String,
    val mediaJson: String,
)

data class MpDownloadTask(
    val hash: String,
    val title: String,
    val progress: Double, // 0..1
    val sizeBytes: Long,
    val state: String,
    val speedBytes: Long,
)

data class MpSubscribe(
    val id: Int,
    val name: String,
    val year: String,
    val type: String,
    val state: String,
    val tmdbId: Int,
)

/** 纯逻辑：地址归一、响应解析（容错多字段别名），可单测。 */
object MoviePilotLogic {
    fun normalizeBaseUrl(raw: String): String {
        var url = raw.trim().trimEnd('/')
        if (url.isNotBlank() && !url.startsWith("http://") &&
            !url.startsWith("https://")) url = "http://$url"
        return url
    }

    fun validate(config: MoviePilotConfig): String? {
        if (config.baseUrl.isBlank()) return "请填写 MoviePilot 地址（如 http://192.168.1.10:3000）"
        if (config.apiKey.isBlank()) return "请填写 API Key（MoviePilot 设置里的 API_TOKEN）"
        return null
    }

    /** 响应可能是直接数组，也可能是 {success,message,data} 信封。 */
    fun unwrapArray(body: String): JSONArray {
        val trimmed = body.trim()
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrElse { JSONArray() }
        }
        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return JSONArray()
        return obj.optJSONArray("data") ?: JSONArray()
    }

    fun unwrapObject(body: String): JSONObject {
        val obj = runCatching { JSONObject(body.trim()) }.getOrNull()
            ?: return JSONObject()
        return obj.optJSONObject("data") ?: obj
    }

    fun successMessage(body: String): Pair<Boolean, String> {
        val obj = runCatching { JSONObject(body.trim()) }.getOrNull()
            ?: return true to ""
        if (!obj.has("success")) return true to ""
        return obj.optBoolean("success") to obj.optString("message")
    }

    private fun JSONObject.str(vararg keys: String): String {
        for (k in keys) {
            val v = optString(k)
            if (v.isNotBlank() && v != "null") return v
        }
        return ""
    }

    private fun JSONObject.int(vararg keys: String): Int {
        for (k in keys) if (has(k) && !isNull(k)) return optInt(k)
        return 0
    }

    /** exist 字段形态不一：布尔/数字/字符串/对象/数组都认。 */
    private fun JSONObject.boolish(vararg keys: String): Boolean {
        for (k in keys) {
            if (!has(k) || isNull(k)) continue
            when (val v = opt(k)) {
                is Boolean -> if (v) return true
                is Number -> if (v.toDouble() != 0.0) return true
                is String -> if (v.trim().lowercase() in
                    setOf("true", "1", "yes", "exist", "exists",
                        "in_library", "已入库", "库里已有")) return true
                is JSONObject -> if (v.length() > 0) return true
                is JSONArray -> if (v.length() > 0) return true
            }
        }
        return false
    }

    private fun JSONObject.long(vararg keys: String): Long {
        for (k in keys) if (has(k) && !isNull(k)) return optLong(k)
        return 0L
    }

    fun parseMedia(arr: JSONArray): List<MpMedia> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.str("title", "name")
            if (title.isBlank()) return@mapNotNull null
            val typeRaw = o.str("type", "type_name", "media_type")
                .trim().lowercase()
            // 年份只取四位年，完整日期会把卡片一行挤截断
            val yearRaw = o.str("year", "release_date", "first_air_date")
            MpMedia(
                tmdbId = o.int("tmdb_id", "tmdbid", "id"),
                title = title,
                year = Regex("""\d{4}""").find(yearRaw)?.value ?: yearRaw,
                type = when {
                    // 「电影」也含「电」，不能只判单字（盗梦空间曾误显电视剧）
                    typeRaw.contains("电视剧") || typeRaw == "tv" ||
                        typeRaw == "电视剧" -> "电视剧"
                    else -> "电影"
                },
                poster = o.str("poster_path", "poster", "image"),
                overview = o.str("overview"),
                rating = o.optDouble("vote_average", 0.0),
                inLibrary = o.boolish("exist", "exists",
                    "in_library", "library_exist", "is_exist",
                    "existed", "inLibrary") ||
                    o.str("library").isNotBlank(),
                mediaSource = o.str("media_source")
                    .ifBlank { "themoviedb" },
                mediaId = o.str("media_id").ifBlank {
                    o.int("tmdb_id", "tmdbid", "id").toString()
                },
            )
        }

    fun parseTorrents(arr: JSONArray): List<MpTorrent> =
        (0 until arr.length()).mapNotNull { i ->
            val ctx = arr.optJSONObject(i) ?: return@mapNotNull null
            val torrent = ctx.optJSONObject("torrent_info") ?: ctx
            val media = ctx.optJSONObject("media_info") ?: JSONObject()
            val title = torrent.str("title")
            if (title.isBlank()) return@mapNotNull null
            MpTorrent(
                title = title,
                siteName = torrent.str("site_name", "site"),
                sizeBytes = torrent.long("size"),
                seeders = torrent.int("seeders", "seeder"),
                free = torrent.optBoolean("free", false) ||
                    torrent.str("downloadvolumefactor") == "0" ||
                    torrent.optDouble("downloadvolumefactor", 1.0) == 0.0,
                torrentJson = torrent.toString(),
                mediaJson = media.toString(),
            )
        }.sortedByDescending { it.seeders }

    fun parseDownloads(arr: JSONArray): List<MpDownloadTask> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val hash = o.str("hash", "hashString")
            if (hash.isBlank()) return@mapNotNull null
            var progress = o.optDouble("progress", 0.0)
            if (progress > 1.0) progress /= 100.0
            MpDownloadTask(
                hash = hash,
                title = o.str("title", "name"),
                progress = progress.coerceIn(0.0, 1.0),
                sizeBytes = o.long("size"),
                state = o.str("state", "status"),
                speedBytes = o.long("dlspeed", "speed", "download_speed"),
            )
        }

    fun parseSubscribes(arr: JSONArray): List<MpSubscribe> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            MpSubscribe(
                id = o.int("id"),
                name = o.str("name", "title"),
                year = o.str("year"),
                type = o.str("type"),
                state = o.str("state"),
                tmdbId = o.int("tmdbid", "tmdb_id"),
            )
        }

    /**
     * 库里已有检测：v3 搜片结果本身不带 exist，必须逐条调
     * mediaserver/exists。身份同时带 media_source+media_id（v3）
     * 与 tmdbid/title/year/mtype（旧版），两边都认。
     */
    fun libraryExistsPath(media: MpMedia): String {
        val mtype = if (media.type == "电视剧") "tv" else "movie"
        val id = media.mediaId.ifBlank { media.tmdbId.toString() }
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8")
            .replace("+", "%20")
        return "/api/v1/mediaserver/exists" +
            "?media_source=${enc(media.mediaSource)}" +
            "&media_id=${enc(id)}&tmdbid=${enc(id)}" +
            "&title=${enc(media.title)}&year=${enc(media.year)}" +
            "&mtype=$mtype"
    }

    /**
     * exists 响应解析：命中 data.item 非空；未命中 success=true
     * 且 data.item 为空。也容错 exist/exists 布尔与直接条目形态。
     */
    fun parseLibraryExists(body: String): Boolean {
        val obj = runCatching { JSONObject(body.trim()) }
            .getOrNull() ?: return false
        if (obj.has("success") && !obj.optBoolean("success")) {
            return false
        }
        val data = obj.optJSONObject("data") ?: obj
        if (data.boolish("exist", "exists", "in_library",
                "library_exist", "is_exist")) return true
        val item = data.opt("item")
        when (item) {
            is JSONObject -> if (item.length() > 0 &&
                item.boolish("exist", "exists").not() &&
                (item.str("id", "item_id", "title", "name",
                    "path", "server").isNotBlank() ||
                    item.length() > 1)) return true
            is JSONArray -> if (item.length() > 0) return true
            is String -> if (item.isNotBlank() &&
                item != "null") return true
        }
        val items = data.optJSONArray("items")
        if (items != null && items.length() > 0) return true
        // data 本身就是库内条目（带 id/title/path）
        return data !== obj && data.str("id", "item_id", "path")
            .isNotBlank()
    }

    /**
     * v3 精确搜资源：路径只放原生 ID，来源走 media_source
     * （必填，缺了 FastAPI 直接 422），类型用 movie/tv。
     * 旧版 tmdb: 前缀 + title/year 参数在 v3 已不认。
     */
    fun searchTorrentsPath(media: MpMedia): String {
        val mtype = if (media.type == "电视剧") "tv" else "movie"
        val id = media.mediaId.ifBlank { media.tmdbId.toString() }
        return "/api/v1/search/media/$id" +
            "?media_source=${media.mediaSource}&mtype=$mtype"
    }

    /** v3 订阅身份走 media_source+media_id，tmdbid 字段已不认。 */
    fun subscribePayload(media: MpMedia): JSONObject = JSONObject()
        .put("name", media.title)
        .put("year", media.year)
        .put("type", media.type)
        .put("media_source", media.mediaSource)
        .put("media_id", media.mediaId.ifBlank { media.tmdbId.toString() })
        .put("best_version", 0)

    fun subscribeStateText(state: String): String = when (state) {
        "R" -> "等待资源"
        "S" -> "搜索中"
        "P" -> "待处理"
        "N" -> "已完成"
        else -> if (state.isBlank()) "已订阅" else state
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> ""
        bytes >= 1_073_741_824 -> "%.1f GB".format(bytes / 1073741824.0)
        bytes >= 1_048_576 -> "%.0f MB".format(bytes / 1048576.0)
        else -> "%.0f KB".format(bytes / 1024.0)
    }
}

class MoviePilotApi(private val config: MoviePilotConfig) {
    private val base = MoviePilotLogic.normalizeBaseUrl(config.baseUrl)

    private suspend fun request(
        method: String, path: String, jsonBody: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(base + path)
            .header("X-API-KEY", config.apiKey.trim())
        when (method) {
            "POST" -> builder.post(
                (jsonBody ?: "{}").toRequestBody(JSON_MEDIA))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
        SharedHttp.serverClient.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string() ?: ""
            if (resp.code == 401 || resp.code == 403) {
                throw IllegalStateException("API Key 不对或没权限（HTTP ${resp.code}）")
            }
            if (!resp.isSuccessful) {
                // 带上服务端 detail，422 等参数错误能直接看出缺什么
                val detail = runCatching {
                    JSONObject(body).optString("detail")
                        .ifBlank { JSONObject(body).optString("message") }
                }.getOrDefault("").take(200)
                throw IllegalStateException(
                    "MoviePilot 请求失败 HTTP ${resp.code}" +
                        if (detail.isNotBlank()) "：$detail" else "")
            }
            body
        }
    }

    private fun enc(s: String): String =
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    suspend fun testConnection(): String {
        val body = request("GET", "/api/v1/subscribe/")
        MoviePilotLogic.unwrapArray(body)
        return "连接成功"
    }

    suspend fun searchMedia(title: String): List<MpMedia> {
        val body = request("GET",
            "/api/v1/media/search?title=${enc(title)}&page=1&count=30")
        return MoviePilotLogic.parseMedia(MoviePilotLogic.unwrapArray(body))
    }

    /** 单条库里已有检测；失败按未检测到处理，不阻断找片。 */
    suspend fun checkInLibrary(media: MpMedia): Boolean {
        if (media.inLibrary) return true
        val body = request("GET",
            MoviePilotLogic.libraryExistsPath(media))
        return MoviePilotLogic.parseLibraryExists(body)
    }

    suspend fun subscribes(): List<MpSubscribe> {
        val body = request("GET", "/api/v1/subscribe/")
        return MoviePilotLogic.parseSubscribes(
            MoviePilotLogic.unwrapArray(body))
    }

    suspend fun subscribe(media: MpMedia): String {
        val body = request("POST", "/api/v1/subscribe/",
            MoviePilotLogic.subscribePayload(media).toString())
        val (ok, msg) = MoviePilotLogic.successMessage(body)
        if (!ok) throw IllegalStateException(msg.ifBlank { "订阅失败" })
        return msg.ifBlank { "已订阅，MoviePilot 会自动找资源下载" }
    }

    /** 搜站点资源，跨站可能几十秒，调用方给加载状态可取消。 */
    suspend fun searchTorrents(media: MpMedia): List<MpTorrent> {
        val body = request("GET", MoviePilotLogic.searchTorrentsPath(media))
        val (ok, msg) = MoviePilotLogic.successMessage(body)
        val list = MoviePilotLogic.parseTorrents(
            MoviePilotLogic.unwrapArray(body))
        if (!ok && list.isEmpty()) {
            throw IllegalStateException(msg.ifBlank { "未搜索到资源" })
        }
        return list
    }

    suspend fun downloadTorrent(torrent: MpTorrent): String {
        val payload = JSONObject()
            .put("media_in", runCatching { JSONObject(torrent.mediaJson) }
                .getOrElse { JSONObject() })
            .put("torrent_in", runCatching { JSONObject(torrent.torrentJson) }
                .getOrElse { JSONObject() })
        val body = request("POST", "/api/v1/download/", payload.toString())
        val (ok, msg) = MoviePilotLogic.successMessage(body)
        if (!ok) throw IllegalStateException(msg.ifBlank { "添加下载失败" })
        return "已添加到 NAS 下载"
    }

    suspend fun downloads(): List<MpDownloadTask> {
        val body = request("GET", "/api/v1/download/")
        return MoviePilotLogic.parseDownloads(
            MoviePilotLogic.unwrapArray(body))
    }

    suspend fun pauseDownload(hash: String) {
        request("GET", "/api/v1/download/stop/${enc(hash)}")
    }

    suspend fun resumeDownload(hash: String) {
        request("GET", "/api/v1/download/start/${enc(hash)}")
    }

    suspend fun deleteDownload(hash: String) {
        request("DELETE", "/api/v1/download/${enc(hash)}")
    }

    companion object {
        private val JSON_MEDIA = "application/json".toMediaType()
    }
}
