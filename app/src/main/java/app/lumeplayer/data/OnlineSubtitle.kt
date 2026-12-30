package app.lumeplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 在线搜索字幕（P1-6 第二步）：迅雷字幕公开接口，无需账号/密钥，
 * 与计划里 Jellume 用的同一类字幕源（只借思路，代码自写）。
 * GET https://api-shoulei-ssl.xunlei.com/oracle/subtitle?name=<关键词>
 * 返回 data 数组：name/simple_name/url/ext/languages/duration(ms)/score。
 * 下载的字幕常见 GBK 编码，落盘前统一转 UTF-8，mpv/DV 双内核都认。
 * 网络失败一律返回失败结果由界面友好提示，不阻断播放。
 */

data class OnlineSubtitleResult(
    val name: String,
    val simpleName: String,
    val url: String,
    val ext: String,
    val languages: List<String>,
    val durationMs: Long,
    val score: Double,
) {
    /** 列表展示：语言 + 格式 + 时长 + 名称。 */
    fun label(): String {
        val lang = languages.joinToString("/").ifBlank { "未知语言" }
        val dur = if (durationMs > 0) {
            val min = durationMs / 60000
            " · ${min}分钟"
        } else ""
        return "[$lang·${ext.uppercase()}$dur] $simpleName"
    }
}

object OnlineSubtitleLogic {
    /** 只保留双内核能文本渲染的格式。 */
    val supportedExts = setOf("srt", "ass", "ssa", "vtt")

    /**
     * 默认搜索词：剧集用「剧名 SxxExx」，电影用「片名 年份」，
     * 提高命中率；界面上可改。
     */
    fun defaultKeyword(item: MediaItem): String {
        if (item.type == "Episode") {
            val series = item.seriesName ?: item.name
            val ep = listOfNotNull(
                item.parentIndexNumber?.let { "S%02d".format(it) },
                item.indexNumber?.let { "E%02d".format(it) },
            ).joinToString("")
            return listOf(series, ep.ifBlank { null })
                .filterNotNull().joinToString(" ")
        }
        return listOf(item.name, item.productionYear?.toString())
            .filterNotNull().joinToString(" ")
    }

    /** 解析迅雷接口响应；格式不对/无结果返回空列表。 */
    fun parseResponse(json: String): List<OnlineSubtitleResult> {
        val root = runCatching { JSONObject(json) }.getOrNull()
            ?: return emptyList()
        val data = root.optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<OnlineSubtitleResult>()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val url = obj.optString("url")
            val ext = obj.optString("ext").lowercase()
                .ifBlank { url.substringAfterLast('.', "").lowercase() }
            if (url.isBlank() || ext !in supportedExts) continue
            val languages = mutableListOf<String>()
            obj.optJSONArray("languages")?.let { arr ->
                for (j in 0 until arr.length()) {
                    arr.optString(j).takeIf { it.isNotBlank() }
                        ?.let { languages += it }
                }
            }
            out += OnlineSubtitleResult(
                name = obj.optString("name").ifBlank { "在线字幕" },
                simpleName = obj.optString("simple_name")
                    .ifBlank { obj.optString("name") }
                    .ifBlank { "在线字幕" },
                url = url,
                ext = if (ext == "ssa") "ass" else ext,
                languages = languages,
                durationMs = obj.optLong("duration", 0),
                score = obj.optDouble("score", 0.0),
            )
        }
        return out
    }

    /**
     * 排序：语言匹配优先（记住的语言，如简体；无记忆默认简体），
     * 其次与片长越接近越靠前（对轴更准），最后接口评分。
     */
    fun rank(results: List<OnlineSubtitleResult>, runtimeMs: Long?,
             preferredLanguage: String?): List<OnlineSubtitleResult> {
        val preferred = preferredLanguage?.takeIf { it.isNotBlank() } ?: "简体"
        fun languageRank(r: OnlineSubtitleResult): Int = when {
            r.languages.any { it.contains(preferred) } -> 0
            r.languages.any { it.contains("简") || it.contains("中") } -> 1
            r.languages.isEmpty() -> 2
            else -> 3
        }
        fun durationDiff(r: OnlineSubtitleResult): Long =
            if (runtimeMs != null && runtimeMs > 0 && r.durationMs > 0)
                kotlin.math.abs(r.durationMs - runtimeMs)
            else Long.MAX_VALUE / 2
        return results.sortedWith(
            compareBy<OnlineSubtitleResult> { languageRank(it) }
                .thenBy { durationDiff(it) }
                .thenByDescending { it.score })
    }

    /** 落盘文件名：清洗特殊字符 + URL 哈希防重名。 */
    fun fileNameFor(result: OnlineSubtitleResult): String {
        val base = result.name.substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_")
            .take(60).ifBlank { "online_subtitle" }
        return "${base}_${result.url.hashCode().toUInt().toString(16)}" +
            ".${result.ext}"
    }
}

class OnlineSubtitleClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    sealed interface SearchOutcome {
        data class Ok(val results: List<OnlineSubtitleResult>) : SearchOutcome
        data class Failed(val message: String) : SearchOutcome
    }

    suspend fun search(keyword: String): SearchOutcome =
        withContext(Dispatchers.IO) {
            val term = keyword.trim()
            if (term.isBlank()) return@withContext SearchOutcome.Failed("先输入片名再搜索")
            runCatching {
                val url = "https://api-shoulei-ssl.xunlei.com/oracle/subtitle" +
                    "?name=" + URLEncoder.encode(term, "UTF-8")
                val request = Request.Builder().url(url)
                    .header("User-Agent", "LumePlayer/0.3.0")
                    .build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        SearchOutcome.Failed(
                            "字幕服务暂时不可用（HTTP ${response.code}），稍后再试")
                    } else {
                        val body = response.body?.string().orEmpty()
                        SearchOutcome.Ok(OnlineSubtitleLogic.parseResponse(body))
                    }
                }
            }.getOrElse {
                SearchOutcome.Failed("网络连接失败，请检查网络后重试")
            }
        }

    /**
     * 下载字幕并转 UTF-8 落盘到 dir；decode 用调用方的
     * UTF-8/GBK 兜底解码（EmbyApi.decodeSubtitleBytes）。
     * 成功返回文件，失败返回 null。
     */
    suspend fun download(result: OnlineSubtitleResult, dir: File,
                         decode: (ByteArray) -> String): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url(result.url)
                    .header("User-Agent", "LumePlayer/0.3.0")
                    .build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body?.bytes() ?: return@use null
                    if (bytes.isEmpty()) return@use null
                    dir.mkdirs()
                    val dest = File(dir, OnlineSubtitleLogic.fileNameFor(result))
                    dest.writeText(decode(bytes), Charsets.UTF_8)
                    dest
                }
            }.getOrNull()
        }
}
