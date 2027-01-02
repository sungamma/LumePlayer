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
        /** GitHub 资产 digest（sha256:<hex>），可得时下载后校验完整性。 */
        val sha256: String? = null,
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

    // 检查/下载更新走更新线路代理（与 Emby 服务器线路分开）；
    // 下载 APK 读超时放宽，连接池与代理选择器与 externalClient 共用
    private val http: OkHttpClient
        get() = SharedHttp.externalClient.newBuilder()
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
                sha256 = asset.optString("digest")
                    .removePrefix("sha256:").trim()
                    .takeIf { it.length == 64 },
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

    /** 续传决策（纯函数，可单测）：已有字节数 + HTTP 状态码 -> 动作。 */
    enum class ResumeAction { APPEND, RESTART, ALREADY_COMPLETE, FAIL }

    fun resumeAction(existingBytes: Long, httpCode: Int): ResumeAction = when {
        httpCode == 206 && existingBytes > 0 -> ResumeAction.APPEND
        httpCode == 416 && existingBytes > 0 -> ResumeAction.ALREADY_COMPLETE
        httpCode in 200..299 -> ResumeAction.RESTART
        else -> ResumeAction.FAIL
    }

    /** 完整性校验（纯函数）：大小对得上（已知时）且哈希对得上（可得时）。 */
    fun isComplete(
        fileBytes: Long, expectedBytes: Long,
        actualSha256: String?, expectedSha256: String?,
    ): Boolean {
        if (fileBytes <= 0) return false
        if (expectedBytes > 0 && fileBytes != expectedBytes) return false
        if (!expectedSha256.isNullOrBlank() &&
            !actualSha256.equals(expectedSha256, ignoreCase = true)) return false
        return true
    }

    private fun sha256Hex(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * 更新包目录：公共下载目录 Download/LumePlayer/更新包/
     * （与离线下载同一 LumePlayer 文件夹，位置明示给用户）；
     * 没授权写公共目录时回退应用缓存 updates/。
     */
    fun updatePackageDir(context: Context): File =
        if (DownloadStorage.canWritePublic()) {
            File(DownloadStorage.publicRoot(), "更新包")
                .apply { mkdirs() }
        } else {
            File(context.cacheDir, "updates").apply { mkdirs() }
        }

    private fun legacyUpdateDir(context: Context): File =
        File(context.cacheDir, "updates")

    /** 更新包位置文案（弹窗/设置页告知用户）。 */
    fun updatePackageLocationLabel(context: Context,
                                   apkName: String): String =
        if (DownloadStorage.canWritePublic()) {
            "Download/LumePlayer/更新包/$apkName"
        } else {
            "应用缓存/updates/$apkName（授权所有文件访问后改放 " +
                "Download/LumePlayer/更新包/）"
        }

    /** 从更新包文件名解析版本号：LumePlayer-v0.8.2-arm64-v8a.apk(.part)。 */
    fun packageVersionOf(fileName: String): String? =
        Regex("""LumePlayer-v([0-9]+(?:\.[0-9]+)*)-""")
            .find(fileName)?.groupValues?.get(1)

    /** 包版本不高于当前版本=已更新完（或更旧），应删除。 */
    fun shouldDeletePackage(fileName: String,
                            currentVersion: String): Boolean {
        val version = packageVersionOf(fileName) ?: return false
        return compareVersions(version, currentVersion) <= 0
    }

    /**
     * 更新完成后删除更新包：安装器拉起时还不能删（正在用），
     * 下次启动发现当前版本已不低于包版本就删掉包与残片；
     * 用户取消安装时包版本高于当前，保留供重试不重下。
     * 返回删除文件数。
     */
    fun cleanupInstalledPackages(context: Context): Int {
        val current = currentVersionName(context)
        var removed = 0
        for (dir in listOf(updatePackageDir(context),
            legacyUpdateDir(context))) {
            dir.listFiles()?.forEach { file ->
                if (shouldDeletePackage(file.name, current) &&
                    file.delete()) removed++
            }
        }
        return removed
    }

    /**
     * 下载 APK 到更新包目录（见 updatePackageDir），支持断点续传：先写 <apk>.part，
     * 中断（网络断/切后台/App 重启）后凭已有字节发 Range 继续；
     * 服务器不支持 Range（200）则从头写；416 表示已下完。
     * 失败自动重试最多 3 次（退避 2s/5s），每次都从断点继续。
     * 大小/哈希校验通过后才改名为正式 APK 拉起安装。
     * onProgress 回调 0..100（未知总大小时 -1），含已续传部分。
     */
    suspend fun downloadApk(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = updatePackageDir(context)
        // 清理旧版本安装包与残片，避免缓存越积越大（保留本版 .part 续传）
        dir.listFiles()?.forEach {
            if (it.name != info.apkName && it.name != info.apkName + ".part") it.delete()
        }
        val target = File(dir, info.apkName)
        val part = File(dir, info.apkName + ".part")
        // 已有完整包直接用
        if (target.exists() && isComplete(
                target.length(), info.sizeBytes,
                if (info.sha256 != null) sha256Hex(target) else null, info.sha256)) {
            withContext(Dispatchers.Main) { onProgress(100) }
            return@withContext target
        }
        var lastError: Exception? = null
        for (attempt in 0..2) {
            try {
                downloadOnce(context, info, part, onProgress)
                // 校验完整性，不过关删残片重下（下一轮从头）
                val ok = isComplete(
                    part.length(), info.sizeBytes,
                    if (info.sha256 != null) sha256Hex(part) else null, info.sha256)
                if (!ok) {
                    part.delete()
                    throw IllegalStateException("下载文件校验不通过，已清除请重试")
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true); part.delete()
                }
                withContext(Dispatchers.Main) { onProgress(100) }
                return@withContext target
            } catch (e: Exception) {
                lastError = e
                if (attempt < 2) kotlinx.coroutines.delay(
                    if (attempt == 0) 2000L else 5000L)
            }
        }
        throw lastError ?: IllegalStateException("下载失败")
    }

    private suspend fun downloadOnce(
        context: Context, info: UpdateInfo, part: File,
        onProgress: (Int) -> Unit,
    ) {
        val existing = if (part.exists()) part.length() else 0L
        // 残片比目标还大说明对不上，删掉重下
        if (info.sizeBytes > 0 && existing > info.sizeBytes) part.delete()
        val resumeFrom = if (part.exists()) part.length() else 0L
        val builder = Request.Builder()
            .url(info.downloadUrl)
            .header("User-Agent", "LumePlayer/${currentVersionName(context)}")
        if (resumeFrom > 0) builder.header("Range", "bytes=$resumeFrom-")
        http.newCall(builder.build()).execute().use { resp ->
            when (resumeAction(resumeFrom, resp.code)) {
                ResumeAction.ALREADY_COMPLETE -> return
                ResumeAction.FAIL ->
                    throw IllegalStateException("下载失败（${resp.code}）")
                ResumeAction.APPEND, ResumeAction.RESTART -> Unit
            }
            val append = resumeAction(resumeFrom, resp.code) == ResumeAction.APPEND
            val respBody = resp.body ?: throw IllegalStateException("下载响应为空")
            val total = when {
                info.sizeBytes > 0 -> info.sizeBytes
                append -> resumeFrom + respBody.contentLength().coerceAtLeast(0)
                else -> respBody.contentLength()
            }
            respBody.byteStream().use { input ->
                java.io.FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = if (append) resumeFrom else 0L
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
                    output.flush()
                }
            }
        }
        if (part.length() <= 0L) throw IllegalStateException("下载文件为空")
        // 没下满（连接提前断）抛错走重试，残片保留续传
        if (info.sizeBytes > 0 && part.length() < info.sizeBytes) {
            throw IllegalStateException(
                "下载中断（${part.length()}/${info.sizeBytes}），将自动续传")
        }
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
