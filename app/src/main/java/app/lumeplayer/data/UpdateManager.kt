package app.lumeplayer.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 自动更新：检查 GitHub Release 最新版，发现新版后在 App 内下载对应 ABI 的
 * APK 并拉起系统安装器。仓库 sungamma/LumePlayer，资产命名
 * LumePlayer-v<版本>-<abi>.apk（arm64-v8a / armeabi-v7a / universal）。
 */
object UpdateManager {

    data class UpdateInfo(
        val versionName: String,
        val notes: String,
        val apkName: String,
        val downloadUrl: String,
        val sizeBytes: Long,
    )

    sealed interface CheckResult {
        data class UpToDate(val currentVersion: String, val latestVersion: String) : CheckResult
        data class Available(val info: UpdateInfo) : CheckResult
    }

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/sungamma/LumePlayer/releases/latest"
    private const val RELEASES_URL =
        "https://api.github.com/repos/sungamma/LumePlayer/releases"
    private const val COMPARE_URL =
        "https://api.github.com/repos/sungamma/LumePlayer/compare"
    private const val PREFS = "update_check"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun currentVersionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"
    } catch (e: Exception) {
        "0.0.0"
    }

    /** 启动自动检查节流：24 小时内只查一次；手动检查不走这里。 */
    fun shouldAutoCheck(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CHECK, 0L)
        return nowMs - last >= AUTO_CHECK_INTERVAL_MS
    }

    fun markChecked(context: Context, nowMs: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_LAST_CHECK, nowMs).apply()
    }

    suspend fun checkForUpdate(context: Context): CheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("User-Agent", "LumePlayer/${currentVersionName(context)}")
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("GitHub 返回 ${resp.code}")
            resp.body?.string() ?: throw IllegalStateException("响应为空")
        }
        val json = JSONObject(body)
        val latest = json.optString("tag_name").removePrefix("v").trim()
        val current = currentVersionName(context)
        if (latest.isBlank() || compareVersions(latest, current) <= 0) {
            return@withContext CheckResult.UpToDate(current, latest.ifBlank { current })
        }
        val assets = json.optJSONArray("assets")
        val names = mutableListOf<String>()
        val byName = mutableMapOf<String, JSONObject>()
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                if (name.endsWith(".apk")) { names += name; byName[name] = a }
            }
        }
        val picked = pickApkAsset(names, Build.SUPPORTED_ABIS.toList())
            ?: throw IllegalStateException("新版没有可用的 APK")
        val asset = byName.getValue(picked)
        // 更新日志：先清洗 Release 说明；说明里没有功能条目时（目前发布说明
        // 只有下载说明），用两版本之间的 commit 列表（中文）兜底，
        // 保证弹窗里能看到这一版更新了什么。
        var notes = cleanReleaseNotes(json.optString("body"))
        if (notes.isBlank()) {
            notes = runCatching { fetchCommitNotes(context, current, latest) }
                .getOrDefault("")
        }
        CheckResult.Available(
            UpdateInfo(
                versionName = latest,
                notes = notes,
                apkName = picked,
                downloadUrl = asset.optString("browser_download_url"),
                sizeBytes = asset.optLong("size", 0L),
            )
        )
    }

    /**
     * 当前版本更新日志（设置页「查看更新日志」）：拉当前版本 tag 的 Release
     * 说明清洗后返回；说明无功能条目时用与上一版之间的 commit 列表兜底。
     * 拉不到返回空字符串，界面优雅提示，不抛异常。
     */
    suspend fun fetchCurrentReleaseNotes(context: Context): String =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = currentVersionName(context)
                val body = httpGet(context, "$RELEASES_URL?per_page=20")
                val releases = org.json.JSONArray(body)
                var notes = ""
                var previous: String? = null
                for (i in 0 until releases.length()) {
                    val r = releases.optJSONObject(i) ?: continue
                    val tag = r.optString("tag_name").removePrefix("v").trim()
                    if (tag == current) {
                        notes = cleanReleaseNotes(r.optString("body"))
                        // 列表按发布时间倒序，下一条就是上一版
                        previous = releases.optJSONObject(i + 1)
                            ?.optString("tag_name")?.removePrefix("v")?.trim()
                        break
                    }
                }
                if (notes.isBlank() && !previous.isNullOrBlank()) {
                    notes = runCatching {
                        fetchCommitNotes(context, previous, current)
                    }.getOrDefault("")
                }
                notes
            }.getOrDefault("")
        }

    /** 两版本之间的 commit 首行列表（中文条目），过滤版本升级等噪音。 */
    private fun fetchCommitNotes(
        context: Context, fromVersion: String, toVersion: String,
    ): String {
        val body = httpGet(context, "$COMPARE_URL/v$fromVersion...v$toVersion")
        val commits = JSONObject(body).optJSONArray("commits") ?: return ""
        val messages = mutableListOf<String>()
        for (i in 0 until commits.length()) {
            val msg = commits.optJSONObject(i)
                ?.optJSONObject("commit")?.optString("message") ?: continue
            messages += msg
        }
        return formatCommitNotes(messages)
    }

    private fun httpGet(context: Context, url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "LumePlayer/${currentVersionName(context)}")
            .header("Accept", "application/vnd.github+json")
            .build()
        return http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("GitHub 返回 ${resp.code}")
            resp.body?.string() ?: throw IllegalStateException("响应为空")
        }
    }

    /**
     * 清洗 Release 说明（纯函数，可单测）：去掉 GitHub 自动生成模板噪音
     * （What's Changed 标题、Full Changelog 链接行、by @xxx in #PR 后缀、
     * New Contributors 段、下载说明行），只留功能条目；折叠多余空行。
     */
    fun cleanReleaseNotes(body: String?): String {
        if (body.isNullOrBlank()) return ""
        val out = mutableListOf<String>()
        var inContributors = false
        for (raw in body.lines()) {
            var line = raw.trimEnd()
            val trimmed = line.trim()
            when {
                trimmed.equals("## What's Changed", true) ||
                    trimmed.equals("What's Changed", true) -> continue
                trimmed.startsWith("## New Contributors", true) -> {
                    inContributors = true; continue
                }
                trimmed.startsWith("## ") -> inContributors = false
                inContributors -> continue
                trimmed.startsWith("**Full Changelog**", true) ||
                    trimmed.startsWith("Full Changelog", true) -> continue
                trimmed.startsWith("下载说明") -> continue
            }
            // 去掉条目尾巴： by @user in #12 / by @user in https://...
            line = line.replace(
                Regex("""\s+by\s+@\S+\s+in\s+(#\d+|https?://\S+)\s*$"""), "")
            // Markdown 链接只留文字
            line = line.replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
            if (line.isBlank()) {
                if (out.isNotEmpty() && out.last().isNotBlank()) out += ""
            } else out += line.trim()
        }
        return out.joinToString("\n").trim()
    }

    /**
     * commit 信息列表 -> 更新日志条目（纯函数，可单测）：只取首行，
     * 过滤版本升级/合并等噪音，条目加 • 前缀。
     */
    fun formatCommitNotes(messages: List<String>): String =
        messages.asSequence()
            .map { it.lineSequence().firstOrNull()?.trim().orEmpty() }
            .filter { it.isNotBlank() }
            .filterNot { it.startsWith("chore: 版本升级") }
            .filterNot { it.startsWith("Merge ") }
            .distinct()
            .joinToString("\n") { "• $it" }

    /** 下载 APK 到 cacheDir/updates/，onProgress 回调 0..100（未知总大小时 -1）。 */
    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // 清理旧版本安装包，避免缓存越积越大
        dir.listFiles()?.forEach { if (it.name != info.apkName) it.delete() }
        val target = File(dir, info.apkName)
        val request = Request.Builder()
            .url(info.downloadUrl)
            .header("User-Agent", "LumePlayer/${currentVersionName(context)}")
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("下载失败（${resp.code}）")
            val respBody = resp.body ?: throw IllegalStateException("下载响应为空")
            val total = respBody.contentLength().takeIf { it > 0 } ?: info.sizeBytes
            respBody.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val percent = if (total > 0)
                            (downloaded * 100 / total).toInt().coerceIn(0, 100) else -1
                        if (percent != lastPercent) {
                            lastPercent = percent
                            withContext(Dispatchers.Main) { onProgress(percent) }
                        }
                    }
                }
            }
        }
        if (target.length() <= 0L) throw IllegalStateException("下载文件为空")
        target
    }

    /** 拉起系统安装器。首次使用时系统会要求允许本 App「安装未知应用」。 */
    fun installApk(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /** 语义版本比较：a>b 返回正数，a<b 负数，相等 0。容忍 v 前缀与后缀。 */
    fun compareVersions(a: String, b: String): Int {
        val pa = parseVersion(a)
        val pb = parseVersion(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val diff = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
            if (diff != 0) return diff
        }
        return 0
    }

    private fun parseVersion(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** 按设备 ABI 优先级选 APK：精确匹配 ABI 优先，都没有用 universal。 */
    fun pickApkAsset(assetNames: List<String>, supportedAbis: List<String>): String? {
        val apks = assetNames.filter { it.endsWith(".apk") }
        for (abi in supportedAbis) {
            apks.firstOrNull { it.contains("-$abi.apk") }?.let { return it }
        }
        return apks.firstOrNull { it.contains("-universal.apk") } ?: apks.firstOrNull()
    }
}
