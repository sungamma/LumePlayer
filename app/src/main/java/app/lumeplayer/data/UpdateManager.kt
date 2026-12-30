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
        CheckResult.Available(
            UpdateInfo(
                versionName = latest,
                notes = json.optString("body").trim(),
                apkName = picked,
                downloadUrl = asset.optString("browser_download_url"),
                sizeBytes = asset.optLong("size", 0L),
            )
        )
    }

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
