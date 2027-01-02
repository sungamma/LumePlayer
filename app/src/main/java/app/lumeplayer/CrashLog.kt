package app.lumeplayer

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.IOException
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * 本地崩溃日志：未捕获异常写入应用外部文件目录（Android/data/<包名>/files/），
 * 不自动外发。用户闪退后可用文件管理器取出日志发回排查。
 */
object CrashLog {
    @Volatile private var appContext: Context? = null

    /**
     * 全局 API 异常兜底：服务器 404/500、断网等异常若从某个
     * 协程漏出，只记日志不闪退（真机反馈：电影详情预取剧集
     * 接口 404 未捕获直接崩溃）。非 API 异常仍按崩溃处理。
     * 所有 rememberCoroutineScope 都挂这个处理器。
     */
    val apiExceptionHandler = CoroutineExceptionHandler { _, error ->
        var cause: Throwable? = error
        var isApi = false
        while (cause != null) {
            if (cause is app.lumeplayer.data.EmbyApi.ApiException ||
                cause is IOException) { isApi = true; break }
            cause = cause.cause
        }
        if (isApi) {
            appContext?.let { ctx ->
                runCatching { write(ctx, Thread.currentThread(), error) }
            }
        } else {
            Thread.getDefaultUncaughtExceptionHandler()
                ?.uncaughtException(Thread.currentThread(), error)
        }
    }

    fun install(context: Context) {
        appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(context, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun dir(context: Context): File =
        context.getExternalFilesDir(null) ?: context.filesDir

    private fun write(context: Context, thread: Thread, error: Throwable) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        dir(context).resolve("crash-$stamp.log").writeText(
            "time=$stamp\nthread=${thread.name}\n" +
                "device=${Build.MANUFACTURER} ${Build.MODEL}\n" +
                "android=${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n\n$sw"
        )
    }

    /** 全部崩溃日志（新到旧），供关于页查看/导出。 */
    fun list(context: Context): List<File> =
        runCatching {
            dir(context).listFiles {
                f -> f.name.startsWith("crash-") &&
                    f.name.endsWith(".log") }
                ?.sortedByDescending { it.lastModified() }
                ?: emptyList()
        }.getOrDefault(emptyList())

    /** 最近一次崩溃日志文件（没有则 null），供界面提示路径。 */
    fun latest(context: Context): File? = list(context).firstOrNull()

    /** 直接读日志文本供界面显示；过长只保留尾部关键堆栈。 */
    fun readText(file: File, maxChars: Int = 200_000): String =
        runCatching {
            val text = file.readText()
            if (text.length <= maxChars) text
            else "…（日志过长，仅显示最后 $maxChars 字）\n" +
                text.takeLast(maxChars)
        }.getOrDefault("崩溃日志读取失败：${file.absolutePath}")

    /** 清除全部崩溃日志，返回删除数量。 */
    fun clear(context: Context): Int =
        list(context).count { runCatching { it.delete() }
            .getOrDefault(false) }
}
