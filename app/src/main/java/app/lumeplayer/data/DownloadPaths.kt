package app.lumeplayer.data

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * 下载落盘路径（wei 要求）：公共下载目录下统一放 LumePlayer
 * 文件夹，里面按 Emby/Jellyfin 的组织结构保持文件夹层级：
 * Download/LumePlayer/媒体库/剧名/季/集文件名（电影为
 * 媒体库/片名 (年)/文件名）。结构优先用服务器祖先链
 * （媒体库名/剧名/季名都是服务器上的原名），拿不到时按
 * 条目类型拼兜底结构。旧版下载（应用内部目录）不迁移，
 * 仍可播放/删除，见 DownloadManager。
 */
object DownloadPathLogic {
    /** 路径段清洗：非法字符换空格，首尾点/空格去掉，限长。 */
    fun sanitizeSegment(raw: String?): String {
        val cleaned = raw.orEmpty()
            .map { c ->
                if (c in "/\\:*?\"<>|" || c.code < 32) ' ' else c
            }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim().trim('.').trim()
        return cleaned.take(120).trim().ifBlank { "未命名" }
    }

    /** 服务器路径（/或\分隔）取文件名段。 */
    fun baseName(serverPath: String?): String? =
        serverPath?.trim()?.trimEnd('/', '\\')
            ?.substringAfterLast('/')?.substringAfterLast('\\')
            ?.ifBlank { null }

    /** 集文件名：服务器原文件名优先，否则 剧名 S01E02 集名.ext。 */
    fun episodeFileName(item: MediaItem, source: MediaSource?): String {
        baseName(source?.path ?: item.serverPath)?.let {
            return sanitizeSegment(it)
        }
        val ext = DownloadLogic.fileNameFor(source?.container)
            .substringAfterLast('.')
        val season = item.parentIndexNumber ?: 1
        val episode = item.indexNumber ?: 0
        val parts = listOfNotNull(
            item.seriesName?.ifBlank { null },
            "S%02dE%02d".format(season, episode),
            item.name.ifBlank { null },
        )
        return sanitizeSegment(parts.joinToString(" ")) + "." + ext
    }

    fun fileName(item: MediaItem, source: MediaSource?): String {
        if (item.type == "Episode") return episodeFileName(item, source)
        baseName(source?.path ?: item.serverPath)?.let {
            return sanitizeSegment(it)
        }
        val ext = DownloadLogic.fileNameFor(source?.container)
            .substringAfterLast('.')
        return sanitizeSegment(item.name) + "." + ext
    }

    /**
     * 相对路径（LumePlayer 文件夹内）：祖先链从媒体库到季/文件夹
     * 逐层保留；祖先为空时按类型兜底。ancestors 顺序不限，
     * 这里按类型层级重排：媒体库(CollectionFolder) → 剧/合集/
     * 文件夹 → 季(Season)。
     */
    fun relativePath(item: MediaItem, source: MediaSource?,
                     ancestors: List<MediaItem> = emptyList()): String {
        val folders = ancestorFolders(item, ancestors)
            .ifEmpty { fallbackFolders(item) }
        return (folders + fileName(item, source))
            .joinToString("/") { sanitizeSegment(it) }
    }

    private fun ancestorFolders(item: MediaItem,
                                ancestors: List<MediaItem>): List<String> {
        if (ancestors.isEmpty()) return emptyList()
        val usable = ancestors.filter {
            it.name.isNotBlank() && it.id != item.id &&
                it.type !in setOf("UserRootFolder", "UserView",
                    "RootFolder", "AggregateFolder")
        }
        if (usable.isEmpty()) return emptyList()
        // 层级权重：媒体库最外，季最内；同层保持服务器给的顺序
        fun rank(type: String): Int = when (type) {
            "CollectionFolder" -> 0
            "Series", "BoxSet" -> 2
            "Season" -> 3
            else -> 1
        }
        val sorted = usable.withIndex()
            .sortedWith(compareBy({ rank(it.value.type) }, { it.index }))
            .map { it.value }
        // 同名相邻去重（服务器偶尔把剧名重复给两层）
        val names = mutableListOf<String>()
        for (folder in sorted) {
            if (names.lastOrNull() != folder.name) names += folder.name
        }
        return names
    }

    private fun fallbackFolders(item: MediaItem): List<String> =
        when (item.type) {
            "Episode" -> listOfNotNull(
                "电视剧",
                item.seriesName?.ifBlank { null } ?: "未知剧集",
                item.seasonName?.ifBlank { null }
                    ?: item.parentIndexNumber?.let { "Season $it" },
            )
            "Movie" -> listOf(
                "电影",
                item.productionYear?.let { "${item.name} ($it)" }
                    ?: item.name,
            )
            "Audio" -> listOfNotNull(
                "音乐",
                item.albumArtist?.ifBlank { null }
                    ?: item.artists.firstOrNull()?.ifBlank { null }
                    ?: "未知艺术家",
                item.album?.ifBlank { null },
            )
            else -> listOf("视频")
        }

    /** 同名冲突时加 (2)/(3)…，exists 由调用方查文件系统。 */
    fun dedupeRelativePath(relativePath: String,
                           exists: (String) -> Boolean): String {
        if (!exists(relativePath)) return relativePath
        val dir = relativePath.substringBeforeLast('/', "")
        val name = relativePath.substringAfterLast('/')
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        for (n in 2..999) {
            val candidateName = if (ext.isBlank()) "$base ($n)"
                else "$base ($n).$ext"
            val candidate = if (dir.isBlank()) candidateName
                else "$dir/$candidateName"
            if (!exists(candidate)) return candidate
        }
        return relativePath
    }

    /** 外挂字幕文件名：与视频同名加语言后缀，播放器也认。 */
    fun subtitleFileName(videoRelativePath: String,
                         language: String?, index: Int,
                         format: String): String {
        val videoName = videoRelativePath.substringAfterLast('/')
        val base = videoName.substringBeforeLast('.', videoName)
        val suffix = language?.ifBlank { null } ?: "sub$index"
        return sanitizeSegment("$base.$suffix") + "." + format
    }
}

/**
 * 下载存储根目录：优先公共下载目录 Download/LumePlayer/
 * （需「所有文件访问」权限，Android 11+；旧系统/部分盒子
 * 直接可写），没权限时回退应用专属 Download/LumePlayer/
 * 并在下载页明示+给授权入口，新下载授权后自动改走公共目录。
 */
object DownloadStorage {
    const val ROOT_PUBLIC = "public"
    const val ROOT_APP = "app"

    fun publicRoot(): File = File(
        Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_DOWNLOADS), "LumePlayer")

    fun appRoot(context: Context): File {
        val base = context.getExternalFilesDir(
            Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        return File(base, "LumePlayer")
    }

    /** 公共目录现在能不能写（权限+实际探针，不只看声明）。 */
    fun canWritePublic(): Boolean {
        if (Build.VERSION.SDK_INT >= 30 &&
            !Environment.isExternalStorageManager()) return false
        return runCatching {
            val root = publicRoot()
            root.mkdirs()
            val probe = File(root, ".lume_write_probe")
            probe.writeText("ok")
            probe.delete()
            true
        }.getOrDefault(false)
    }

    /** 新下载用哪条根：能写公共就公共，否则应用目录。 */
    fun preferredRootKind(): String =
        if (canWritePublic()) ROOT_PUBLIC else ROOT_APP

    fun rootFor(context: Context, kind: String?): File =
        if (kind == ROOT_PUBLIC) publicRoot() else appRoot(context)

    /** 给用户看的位置文案。 */
    fun locationLabel(kind: String?, relativePath: String?): String =
        when {
            relativePath.isNullOrBlank() -> "应用内部目录（旧版下载）"
            kind == ROOT_PUBLIC -> "Download/LumePlayer/$relativePath"
            else -> "应用下载目录/LumePlayer/$relativePath"
        }
}
