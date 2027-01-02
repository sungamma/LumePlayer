package app.lumeplayer.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.SharedHttp
import app.lumeplayer.data.Ticks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * 图片导出纯逻辑（可单测）：截图/海报长图文件名清洗与时间戳。
 */
object ImageExportLogic {
    fun sanitizeTitle(title: String): String =
        title.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_').take(40).ifBlank { "LumePlayer" }

    /** 文件名：LumePlayer_<片名>_<yyyyMMdd_HHmmss>.png */
    fun fileName(title: String, timestampMs: Long): String {
        val format = java.text.SimpleDateFormat(
            "yyyyMMdd_HHmmss", java.util.Locale.US)
        return "LumePlayer_${sanitizeTitle(title)}_" +
            "${format.format(java.util.Date(timestampMs))}.png"
    }

    /** 长图简介截断：太长截到上限加省略号，避免长图无限高。 */
    fun truncateOverview(overview: String?, maxChars: Int = 600): String {
        val text = overview?.trim().orEmpty()
        return if (text.length <= maxChars) text
        else text.take(maxChars).trimEnd() + "…"
    }
}

/** 保存图片到相册 Pictures/LumePlayer（Android 10+ 免权限）。 */
suspend fun saveImageToAlbum(context: Context, sourceFile: File,
                             displayName: String): Uri? =
    withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH,
                        "Pictures/LumePlayer")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { it.copyTo(out) }
                } ?: return@runCatching null
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                // Android 9 及以下：放应用外部图片目录并经 FileProvider 分享
                val dir = File(context.getExternalFilesDir(
                    android.os.Environment.DIRECTORY_PICTURES),
                    "LumePlayer").apply { mkdirs() }
                val dest = File(dir, displayName)
                sourceFile.copyTo(dest, overwrite = true)
                FileProvider.getUriForFile(context,
                    "${context.packageName}.fileprovider", dest)
            }
        }.getOrNull()
    }

/** 分享图片（系统分享面板）。 */
fun shareImage(context: Context, uri: Uri, title: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享图片")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** 下载图片位图（海报/背景图，失败返回 null 不阻断导出）。 */
private suspend fun fetchBitmap(url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(url).build()
            SharedHttp.serverClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) null
                else resp.body?.bytes()?.let {
                    BitmapFactory.decodeByteArray(it, 0, it.size)
                }
            }
        }.getOrNull()
    }
}

/**
 * 海报长图导出：背景图 + 海报 + 片名/元信息/简介/演职员，
 * 拼成一张 1080 宽长图保存相册并可分享。图片拉不到时用
 * 深色底 + 文字占位，仍能导出。
 */
suspend fun generatePosterLongImage(context: Context, api: EmbyApi,
                                    item: MediaItem): File? {
    val backdrop = fetchBitmap(api.imageUrl(item, "Backdrop", 1280))
    val poster = fetchBitmap(api.imageUrl(item, "Primary", 600))
    return withContext(Dispatchers.Default) {
        runCatching {
            val width = 1080
            val margin = 56
            val contentWidth = width - margin * 2
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 58f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB9C6DA.toInt()
                textSize = 34f
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE8EEF7.toInt()
                textSize = 36f
            }
            val smallPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF8FA3BF.toInt()
                textSize = 30f
            }
            fun layout(text: String, paint: TextPaint,
                       lineSpacing: Float = 1.35f): StaticLayout =
                StaticLayout.Builder.obtain(text, 0, text.length, paint,
                    contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, lineSpacing)
                    .build()
            val titleLayout = layout(item.displayTitle, titlePaint, 1.2f)
            val meta = listOfNotNull(
                item.productionYear?.toString(),
                item.communityRating?.let { "★ %.1f".format(it) },
                Ticks.formatDuration(item.runTimeTicks).ifBlank { null },
                item.officialRating,
                item.genres.takeIf { it.isNotEmpty() }
                    ?.joinToString(" / "),
            ).joinToString("  ·  ")
            val metaLayout = if (meta.isBlank()) null
                else layout(meta, metaPaint)
            val overview = ImageExportLogic.truncateOverview(item.overview)
            val overviewLayout = if (overview.isBlank()) null
                else layout(overview, bodyPaint)
            val cast = item.people.take(10).joinToString("\n") { person ->
                listOfNotNull(person.name, person.roleLabel)
                    .joinToString(" · ")
            }
            val castLayout = if (cast.isBlank()) null
                else layout("演职员\n$cast", bodyPaint, 1.5f)

            val backdropHeight = 608
            val posterWidth = 300
            val posterHeight = 450
            var height = backdropHeight + 40
            height += titleLayout.height + 18
            if (metaLayout != null) height += metaLayout.height + 24
            if (overviewLayout != null) height += overviewLayout.height + 30
            if (castLayout != null) height += castLayout.height + 30
            height += 90 // 页脚

            val bitmap = Bitmap.createBitmap(
                width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(0xFF0B1220.toInt())
            // 背景图裁切铺满顶部
            if (backdrop != null) {
                val scale = maxOf(width.toFloat() / backdrop.width,
                    backdropHeight.toFloat() / backdrop.height)
                val srcW = (width / scale).toInt()
                val srcH = (backdropHeight / scale).toInt()
                val srcX = (backdrop.width - srcW) / 2
                val srcY = (backdrop.height - srcH) / 2
                canvas.drawBitmap(backdrop,
                    Rect(srcX, srcY, srcX + srcW, srcY + srcH),
                    Rect(0, 0, width, backdropHeight), null)
            }
            // 顶部到底部渐变压暗，文字衔接自然
            val gradient = android.graphics.LinearGradient(
                0f, backdropHeight - 260f, 0f, backdropHeight.toFloat(),
                android.graphics.Color.TRANSPARENT,
                0xFF0B1220.toInt(), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(0f, backdropHeight - 260f, width.toFloat(),
                backdropHeight.toFloat(),
                Paint().apply { shader = gradient })
            // 海报左下压住背景图底部
            if (poster != null) {
                val posterTop = backdropHeight - posterHeight + 120
                val dest = RectF(margin.toFloat(), posterTop.toFloat(),
                    (margin + posterWidth).toFloat(),
                    (posterTop + posterHeight).toFloat())
                canvas.drawRoundRect(
                    RectF(dest.left - 4, dest.top - 4,
                        dest.right + 4, dest.bottom + 4),
                    18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF2A3B5C.toInt() })
                canvas.save()
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(dest, 16f, 16f,
                        android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(clipPath)
                canvas.drawBitmap(poster, null, dest, null)
                canvas.restore()
            }
            var y = backdropHeight + 40
            canvas.save()
            canvas.translate(margin.toFloat(), y.toFloat())
            titleLayout.draw(canvas)
            canvas.restore()
            y += titleLayout.height + 18
            if (metaLayout != null) {
                canvas.save()
                canvas.translate(margin.toFloat(), y.toFloat())
                metaLayout.draw(canvas)
                canvas.restore()
                y += metaLayout.height + 24
            }
            if (overviewLayout != null) {
                canvas.save()
                canvas.translate(margin.toFloat(), y.toFloat())
                overviewLayout.draw(canvas)
                canvas.restore()
                y += overviewLayout.height + 30
            }
            if (castLayout != null) {
                canvas.save()
                canvas.translate(margin.toFloat(), y.toFloat())
                castLayout.draw(canvas)
                canvas.restore()
                y += castLayout.height + 30
            }
            canvas.drawText("LumePlayer · ${item.displayTitle}",
                margin.toFloat(), (height - 36).toFloat(), smallPaint)

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, ImageExportLogic.fileName(
                item.displayTitle, System.currentTimeMillis()))
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            file.takeIf { it.length() > 0 }
        }.getOrNull()
    }
}
