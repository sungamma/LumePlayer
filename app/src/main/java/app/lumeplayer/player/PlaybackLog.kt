package app.lumeplayer.player

import android.content.Context
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地播放日志：每次进入播放页新建 playback-*.log，记录引擎选择、错误事件与退出原因，
 * 与崩溃日志同目录（Android/data/<包名>/files/），不自动外发。
 * 只记录 URL 的主机名，绝不记录 token 或完整带凭据 URL。
 */
object PlaybackLog {
    @Volatile private var file: File? = null

    fun start(context: Context, engineKind: EngineKind, url: String) {
        runCatching {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            file = dir.resolve("playback-$stamp.log")
            val host = runCatching { Uri.parse(url).host }.getOrNull() ?: "?"
            log("start engine=$engineKind host=$host")
        }
    }

    fun log(message: String) {
        val f = file ?: return
        runCatching {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            f.appendText("$time $message\n")
        }
    }
}
