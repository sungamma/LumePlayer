package app.lumeplayer

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地崩溃日志：未捕获异常写入应用外部文件目录（Android/data/<包名>/files/），
 * 不自动外发。用户闪退后可用文件管理器取出日志发回排查。
 */
object CrashLog {
    fun install(context: Context) {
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

    /** 最近一次崩溃日志文件（没有则 null），供界面提示路径。 */
    fun latest(context: Context): File? =
        runCatching {
            dir(context).listFiles { f -> f.name.startsWith("crash-") && f.name.endsWith(".log") }
                ?.maxByOrNull { it.lastModified() }
        }.getOrNull()
}
