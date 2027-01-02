package app.lumeplayer.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** 下载状态：等待/下载中/暂停/完成/失败。 */
enum class DownloadStatus { Queued, Downloading, Paused, Done, Failed }

/**
 * 一条离线下载记录：视频文件 + 外挂字幕文件都落在
 * filesDir/downloads/<key>/ 下；条目/版本信息存下来，
 * 离线播放时重建 MediaItem/MediaSource（DV 判定、字幕轨都靠它）。
 */
data class DownloadEntry(
    val key: String,
    val item: MediaItem,
    val source: MediaSource?,
    val fileName: String,
    /** LumePlayer 下载根内的结构相对路径（媒体库/剧名/季/文件名）；
     *  null=旧版下载（应用内部目录 downloads/<key>/），兼容不迁移。 */
    val relativePath: String? = null,
    /** 存储根：public=Download/LumePlayer，app=应用下载目录。 */
    val storageRoot: String? = null,
    val subtitleFiles: List<String> = emptyList(),
    val totalBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.Queued,
    val error: String? = null,
    /** 实时下载速度（字节/秒，瞬时值不落盘）。 */
    val speedBytesPerSec: Long = 0,
) {
    val progress: Float
        get() = if (totalBytes > 0)
            (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
        else 0f
    val progressLabel: String
        get() = when (status) {
            DownloadStatus.Done -> "已下载 · ${DownloadLogic.formatSize(totalBytes)}"
            DownloadStatus.Downloading ->
                "下载中 ${(progress * 100).toInt()}% · " +
                    "${DownloadLogic.formatSize(downloadedBytes)} / " +
                    "${DownloadLogic.formatSize(totalBytes)} · " +
                    DownloadLogic.formatSpeed(speedBytesPerSec)
            DownloadStatus.Paused ->
                "已暂停 ${(progress * 100).toInt()}% · " +
                    DownloadLogic.formatSize(downloadedBytes)
            DownloadStatus.Queued -> "等待下载"
            DownloadStatus.Failed -> "下载失败${error?.let { "：$it" } ?: ""}"
        }
}

/** 离线下载纯逻辑（可单测）：键、文件名、大小文案、JSON 编解码。 */
object DownloadLogic {

    /** 下载唯一键：服务器账号 + 条目 + 版本，聚合多服同 id 不冲突。 */
    fun keyFor(serverKey: String, itemId: String,
               sourceId: String?): String =
        listOf(serverKey, itemId, sourceId ?: "")
            .joinToString("|").hashCode().toUInt().toString(16)

    /** 视频文件名：容器扩展名优先，缺失用 mkv 兜底。 */
    fun fileNameFor(container: String?): String {
        val ext = container?.substringBefore(',')
            ?.trim()?.lowercase()
            ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "mkv"
        return "video.$ext"
    }

    /** 整季/多集批量下载对单集的处置（可单测）。 */
    enum class BatchAction { Enqueue, Resume, SkipDone, SkipActive }

    /**
     * 已下载完成/正在下载/已排队的不重复下载；暂停/失败的
     * 断点续传；没记录的新加入队列。
     */
    fun batchAction(existing: DownloadStatus?): BatchAction = when (existing) {
        null -> BatchAction.Enqueue
        DownloadStatus.Done -> BatchAction.SkipDone
        DownloadStatus.Downloading, DownloadStatus.Queued ->
            BatchAction.SkipActive
        DownloadStatus.Paused, DownloadStatus.Failed ->
            BatchAction.Resume
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "未知大小"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 ->
            "%.1f MB".format(bytes / 1024.0 / 1024)
        else -> "%.2f GB".format(bytes / 1024.0 / 1024 / 1024)
    }

    /** 下载速度文案：按大小自动换单位 B/s、KB/s、MB/s、GB/s。 */
    fun formatSpeed(bytesPerSec: Long): String = when {
        bytesPerSec <= 0 -> "0 B/s"
        bytesPerSec < 1024 -> "$bytesPerSec B/s"
        bytesPerSec < 1024 * 1024 ->
            "%.1f KB/s".format(bytesPerSec / 1024.0)
        bytesPerSec < 1024L * 1024 * 1024 ->
            "%.2f MB/s".format(bytesPerSec / 1024.0 / 1024)
        else -> "%.2f GB/s".format(bytesPerSec / 1024.0 / 1024 / 1024)
    }

    /** 网络中断/慢速超时自动重试上限（断点续传，不用手动点继续）。 */
    const val MAX_AUTO_RETRIES = 20

    /** 自动重试退避：第 1 次 3 秒，翻倍封顶 60 秒。 */
    fun retryDelayMillis(attempt: Int): Long =
        minOf(60_000L, 3_000L shl minOf(attempt - 1, 5).coerceAtLeast(0))

    fun encode(entries: List<DownloadEntry>): String {
        val array = JSONArray()
        for (e in entries) {
            val item = e.item
            val obj = JSONObject()
                .put("key", e.key)
                .put("fileName", e.fileName)
                .put("relativePath", e.relativePath ?: JSONObject.NULL)
                .put("storageRoot", e.storageRoot ?: JSONObject.NULL)
                .put("totalBytes", e.totalBytes)
                .put("downloadedBytes", e.downloadedBytes)
                // 下载中被杀进程后重启按暂停处理，可断点续传
                .put("status", if (e.status == DownloadStatus.Downloading)
                    DownloadStatus.Paused.name else e.status.name)
                .put("subtitleFiles", JSONArray(e.subtitleFiles))
                .put("item", JSONObject()
                    .put("id", item.id).put("name", item.name)
                    .put("type", item.type)
                    .put("overview", item.overview ?: JSONObject.NULL)
                    .put("seriesName", item.seriesName ?: JSONObject.NULL)
                    .put("seriesId", item.seriesId ?: JSONObject.NULL)
                    .put("indexNumber", item.indexNumber ?: JSONObject.NULL)
                    .put("seasonName", item.seasonName ?: JSONObject.NULL)
                    .put("productionYear",
                        item.productionYear ?: JSONObject.NULL)
                    .put("album", item.album ?: JSONObject.NULL)
                    .put("albumArtist", item.albumArtist ?: JSONObject.NULL)
                    .put("artists", JSONArray(item.artists))
                    .put("serverPath", item.serverPath ?: JSONObject.NULL)
                    .put("parentIndexNumber",
                        item.parentIndexNumber ?: JSONObject.NULL)
                    .put("runTimeTicks", item.runTimeTicks ?: JSONObject.NULL)
                    .put("serverKey", item.serverKey))
            e.source?.let { src ->
                obj.put("source", JSONObject()
                    .put("id", src.id)
                    .put("path", src.path ?: JSONObject.NULL)
                    .put("name", src.name ?: JSONObject.NULL)
                    .put("container", src.container ?: JSONObject.NULL)
                    .put("sizeBytes", src.sizeBytes ?: JSONObject.NULL)
                    .put("streams", JSONArray().apply {
                        for (st in src.streams) put(JSONObject()
                            .put("index", st.index).put("type", st.type)
                            .put("codec", st.codec ?: JSONObject.NULL)
                            .put("language", st.language ?: JSONObject.NULL)
                            .put("displayTitle",
                                st.displayTitle ?: JSONObject.NULL)
                            .put("isExternal", st.isExternal)
                            .put("isDefault", st.isDefault)
                            .put("videoRangeType",
                                st.videoRangeType ?: JSONObject.NULL)
                            .put("dvProfile", st.dvProfile ?: JSONObject.NULL)
                            .put("width", st.width ?: JSONObject.NULL)
                            .put("height", st.height ?: JSONObject.NULL)
                            .put("rotation", st.rotation ?: JSONObject.NULL)
                            .put("channels", st.channels ?: JSONObject.NULL)
                            .put("frameRate",
                                st.frameRate?.toDouble() ?: JSONObject.NULL))
                    }))
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun decode(raw: String?): List<DownloadEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: return emptyList()
        val result = mutableListOf<DownloadEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val itemObj = obj.optJSONObject("item") ?: continue
            fun JSONObject.str(name: String): String? =
                optString(name).takeIf { it.isNotBlank() && it != "null" }
            fun JSONObject.intOrNull(name: String): Int? =
                if (has(name) && !isNull(name)) optInt(name) else null
            fun JSONObject.longOrNull(name: String): Long? =
                if (has(name) && !isNull(name)) optLong(name) else null
            val item = MediaItem(
                id = itemObj.optString("id"),
                name = itemObj.optString("name"),
                type = itemObj.optString("type", "Movie"),
                overview = itemObj.str("overview"),
                seriesName = itemObj.str("seriesName"),
                seriesId = itemObj.str("seriesId"),
                indexNumber = itemObj.intOrNull("indexNumber"),
                parentIndexNumber = itemObj.intOrNull("parentIndexNumber"),
                runTimeTicks = itemObj.longOrNull("runTimeTicks"),
                serverKey = itemObj.optString("serverKey"),
                seasonName = itemObj.str("seasonName"),
                productionYear = itemObj.intOrNull("productionYear"),
                album = itemObj.str("album"),
                albumArtist = itemObj.str("albumArtist"),
                artists = itemObj.optJSONArray("artists")?.let { arr ->
                    (0 until arr.length()).map { arr.optString(it) }
                        .filter { it.isNotBlank() }
                } ?: emptyList(),
                serverPath = itemObj.str("serverPath"),
            )
            val source = obj.optJSONObject("source")?.let { src ->
                val streams = mutableListOf<MediaStream>()
                val arr = src.optJSONArray("streams")
                if (arr != null) for (j in 0 until arr.length()) {
                    val st = arr.optJSONObject(j) ?: continue
                    streams += MediaStream(
                        index = st.optInt("index"),
                        type = st.optString("type"),
                        codec = st.str("codec"),
                        language = st.str("language"),
                        displayTitle = st.str("displayTitle"),
                        isExternal = st.optBoolean("isExternal"),
                        isDefault = st.optBoolean("isDefault"),
                        videoRangeType = st.str("videoRangeType"),
                        dvProfile = st.intOrNull("dvProfile"),
                        width = st.intOrNull("width"),
                        height = st.intOrNull("height"),
                        rotation = st.intOrNull("rotation"),
                        channels = st.intOrNull("channels"),
                        frameRate = if (st.has("frameRate") &&
                            !st.isNull("frameRate"))
                            st.optDouble("frameRate").toFloat()
                            .takeIf { it > 0 } else null,
                    )
                }
                MediaSource(
                    id = src.optString("id"),
                    path = src.str("path"),
                    name = src.str("name"),
                    container = src.str("container"),
                    sizeBytes = src.longOrNull("sizeBytes"),
                    streams = streams,
                )
            }
            val subs = mutableListOf<String>()
            obj.optJSONArray("subtitleFiles")?.let { arr ->
                for (j in 0 until arr.length()) subs += arr.optString(j)
            }
            result += DownloadEntry(
                key = obj.optString("key"),
                item = item,
                source = source,
                fileName = obj.optString("fileName", "video.mkv"),
                relativePath = obj.str("relativePath"),
                storageRoot = obj.str("storageRoot"),
                subtitleFiles = subs.filter { it.isNotBlank() },
                totalBytes = obj.optLong("totalBytes"),
                downloadedBytes = obj.optLong("downloadedBytes"),
                status = runCatching {
                    DownloadStatus.valueOf(obj.optString("status"))
                }.getOrDefault(DownloadStatus.Paused),
            )
        }
        return result.filter { it.key.isNotBlank() && it.item.id.isNotBlank() }
    }
}

/**
 * 批量多选纯逻辑（下载页/选集区共用，可单测）：
 * 点选切换、全选、选到此处（从锚点到目标的整段并入已选，
 * 锚点是上次点选的那一项，方便连选一段集数）。
 */
object SelectionLogic {
    fun toggle(selected: Set<String>, key: String): Set<String> =
        if (key in selected) selected - key else selected + key

    fun selectAll(keys: List<String>): Set<String> = keys.toSet()

    /** 全选/取消全选切换：已全选则清空，否则全选。 */
    fun toggleAll(selected: Set<String>, keys: List<String>): Set<String> =
        if (keys.isNotEmpty() && selected.containsAll(keys)) emptySet()
        else keys.toSet()

    /**
     * 选到此处：把锚点与目标之间（含两端）的整段并入已选，
     * 原已选保留；锚点缺失/不在列表时只选目标一项。
     */
    fun selectToHere(selected: Set<String>, orderedKeys: List<String>,
                     anchorKey: String?, targetKey: String): Set<String> {
        val target = orderedKeys.indexOf(targetKey)
        if (target < 0) return selected
        val anchor = anchorKey?.let { orderedKeys.indexOf(it) } ?: -1
        if (anchor < 0) return selected + targetKey
        val range = orderedKeys.subList(
            minOf(anchor, target), maxOf(anchor, target) + 1)
        return selected + range
    }
}

/**
 * 离线下载管理器（单例）：断点续传（Range）、暂停/继续/删除，
 * 外挂字幕一并下载。状态用 Compose snapshot list，界面直接观察。
 * 下载在应用进程内进行（未做前台服务，退到后台可能被系统杀，
 * 重开后按暂停断点续传）。
 */
object DownloadManager {
    val entries = mutableStateListOf<DownloadEntry>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // 顺序下载队列：一个 worker 逐个下，暂停单集只取消当前
    // 子任务、不误杀整批排队（旧版整批共用一个 Job，暂停/
    // 失败会连带后面全部停住变成「继续下载」）。
    private val queue = ArrayDeque<String>()
    private val apis = mutableMapOf<String, EmbyApi>()
    private var workerJob: Job? = null
    private var currentKey: String? = null
    private var currentJob: Job? = null
    // 离线下载走服务器线路代理；专用长读超时，慢速/服务器
    // 停顿不轻易断（普通接口 30 秒超时会把慢下载打成失败）
    private val http get() = SharedHttp.serverClient.newBuilder()
        .readTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    private var appContext: Context? = null

    private fun legacyRootDir(): File =
        File(appContext!!.filesDir, "downloads").apply { mkdirs() }

    /** 条目所在文件夹：新下载按结构路径的父目录，旧下载内部目录。 */
    fun entryDir(entry: DownloadEntry): File {
        val relative = entry.relativePath
        return if (relative.isNullOrBlank()) {
            File(legacyRootDir(), entry.key).apply { mkdirs() }
        } else {
            val root = DownloadStorage.rootFor(appContext!!,
                entry.storageRoot)
            File(root, relative).parentFile?.apply { mkdirs() } ?: root
        }
    }

    fun videoFile(entry: DownloadEntry): File {
        val relative = entry.relativePath
        return if (relative.isNullOrBlank()) {
            File(entryDir(entry), entry.fileName)
        } else {
            val root = DownloadStorage.rootFor(appContext!!,
                entry.storageRoot)
            File(root, relative).apply { parentFile?.mkdirs() }
        }
    }

    /** 给用户看的下载位置（下载页展示）。 */
    fun locationLabel(entry: DownloadEntry): String =
        DownloadStorage.locationLabel(entry.storageRoot,
            entry.relativePath)

    /** 公共下载目录现在能不能写（下载页权限提示用）。 */
    fun canWritePublic(): Boolean = DownloadStorage.canWritePublic()

    /**
     * 新条目落盘位置：结构相对路径（先按条目信息拼，下载开始
     * 前再用祖先链精修媒体库名）+ 存储根（公共优先）；
     * 同名文件已存在且不是本条目时加 (2) 后缀不覆盖。
     */
    private fun newEntryLocation(item: MediaItem,
                                 source: MediaSource?):
        Pair<String, String> {
        val kind = DownloadStorage.preferredRootKind()
        val root = DownloadStorage.rootFor(appContext!!, kind)
        val relative = DownloadPathLogic.relativePath(item, source)
        val deduped = DownloadPathLogic.dedupeRelativePath(relative) {
            File(root, it).exists() &&
                entries.none { e -> e.relativePath == it &&
                    e.storageRoot == kind }
        }
        return deduped to kind
    }

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences("downloads",
            Context.MODE_PRIVATE)
        entries.clear()
        entries += DownloadLogic.decode(prefs.getString("entriesJson", null))
    }

    private fun persist() {
        appContext?.getSharedPreferences("downloads", Context.MODE_PRIVATE)
            ?.edit()
            ?.putString("entriesJson", DownloadLogic.encode(entries))
            ?.apply()
    }

    private fun update(key: String, transform: (DownloadEntry) ->
        DownloadEntry) {
        val index = entries.indexOfFirst { it.key == key }
        if (index >= 0) {
            entries[index] = transform(entries[index])
            persist()
        }
    }

    fun entryFor(serverKey: String, itemId: String,
                 sourceId: String?): DownloadEntry? =
        entries.firstOrNull {
            it.key == DownloadLogic.keyFor(serverKey, itemId, sourceId)
        }

    /** 加入下载并立即开始；已存在则继续未完成的。 */
    fun enqueue(api: EmbyApi, item: MediaItem, source: MediaSource?) {
        val key = DownloadLogic.keyFor(item.serverKey, item.id, source?.id)
        if (entries.none { it.key == key }) {
            val (relative, kind) = newEntryLocation(item, source)
            entries += DownloadEntry(
                key = key, item = item, source = source,
                fileName = relative.substringAfterLast('/'),
                relativePath = relative, storageRoot = kind,
                totalBytes = source?.sizeBytes ?: 0)
            persist()
        }
        start(api, key)
    }

    /** 批量下载结果：新排队/续传数、跳过已下载数、跳过进行中数。 */
    data class BatchResult(val queued: Int, val skippedDone: Int,
                           val skippedActive: Int)

    /**
     * 整季/多集批量下载：已下载的跳过不重复、进行中的不重复排，
     * 暂停/失败的断点续传；多集顺序下载不并行抢带宽，
     * 进度在下载页与详情选集区都能看到。
     */
    fun enqueueMany(api: EmbyApi,
                    items: List<Pair<MediaItem, MediaSource?>>): BatchResult {
        var queued = 0; var skippedDone = 0; var skippedActive = 0
        val keys = mutableListOf<String>()
        for ((item, source) in items) {
            val key = DownloadLogic.keyFor(item.serverKey, item.id,
                source?.id)
            val existing = entries.firstOrNull { it.key == key }
            when (DownloadLogic.batchAction(existing?.status)) {
                DownloadLogic.BatchAction.SkipDone -> skippedDone++
                DownloadLogic.BatchAction.SkipActive -> skippedActive++
                DownloadLogic.BatchAction.Enqueue -> {
                    val (relative, kind) = newEntryLocation(item, source)
                    entries += DownloadEntry(
                        key = key, item = item, source = source,
                        fileName = relative.substringAfterLast('/'),
                        relativePath = relative, storageRoot = kind,
                        totalBytes = source?.sizeBytes ?: 0,
                        status = DownloadStatus.Queued)
                    keys += key; queued++
                }
                DownloadLogic.BatchAction.Resume -> {
                    update(key) { it.copy(
                        status = DownloadStatus.Queued, error = null) }
                    keys += key; queued++
                }
            }
        }
        persist()
        keys.forEach { enqueueKey(api, it) }
        return BatchResult(queued, skippedDone, skippedActive)
    }

    /** 入顺序队列并确保 worker 在跑（已在下/已排队不重复）。 */
    private fun enqueueKey(api: EmbyApi, key: String) {
        apis[key] = api
        if (currentKey == key || key in queue) return
        queue.addLast(key)
        update(key) { it.copy(status = DownloadStatus.Queued,
            error = null, speedBytesPerSec = 0) }
        ensureWorker()
    }

    private fun ensureWorker() {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch {
            while (true) {
                val key = queue.removeFirstOrNull() ?: break
                val api = apis[key] ?: continue
                val entry = entries.firstOrNull { it.key == key }
                    ?: continue
                if (entry.status == DownloadStatus.Done) continue
                currentKey = key
                update(key) { it.copy(
                    status = DownloadStatus.Downloading, error = null) }
                val child = async { downloadWithRetry(api, key) }
                currentJob = child
                runCatching { child.await() }
                currentJob = null
                currentKey = null
            }
        }
    }

    fun start(api: EmbyApi, key: String) {
        val entry = entries.firstOrNull { it.key == key } ?: return
        if (entry.status == DownloadStatus.Done) return
        enqueueKey(api, key)
    }

    /** 批量继续：所有暂停/失败/排队的一键续传，不用逐个点。 */
    fun resumeAll(apiFor: (String) -> EmbyApi): Int {
        val targets = entries.filter {
            it.status == DownloadStatus.Paused ||
                it.status == DownloadStatus.Failed ||
                it.status == DownloadStatus.Queued }
        targets.forEach { start(apiFor(it.item.serverKey), it.key) }
        return targets.size
    }

    /** 批量暂停：当前下载与全部排队一键暂停。 */
    fun pauseAll(): Int {
        val targets = entries.filter {
            it.status == DownloadStatus.Downloading ||
                it.status == DownloadStatus.Queued }
        queue.clear()
        if (currentKey != null) currentJob?.cancel()
        targets.forEach { entry ->
            update(entry.key) { it.copy(
                status = DownloadStatus.Paused, speedBytesPerSec = 0) }
        }
        return targets.size
    }

    fun pause(key: String) {
        queue.remove(key)
        if (currentKey == key) currentJob?.cancel()
        update(key) {
            if (it.status == DownloadStatus.Downloading ||
                it.status == DownloadStatus.Queued)
                it.copy(status = DownloadStatus.Paused,
                    speedBytesPerSec = 0) else it
        }
    }

    fun delete(key: String) {
        queue.remove(key)
        if (currentKey == key) currentJob?.cancel()
        entries.firstOrNull { it.key == key }?.let { deleteFiles(it) }
        entries.removeAll { it.key == key }
        persist()
    }

    /**
     * 删条目文件：旧下载删内部目录；新下载只删本集视频+字幕，
     * 再向上清理空文件夹（到 LumePlayer 根为止），
     * 不误删同季其他集。
     */
    private fun deleteFiles(entry: DownloadEntry) {
        if (entry.relativePath.isNullOrBlank()) {
            entryDir(entry).deleteRecursively()
            return
        }
        val video = videoFile(entry)
        video.delete()
        for (name in entry.subtitleFiles) {
            File(video.parentFile, name).delete()
        }
        val root = DownloadStorage.rootFor(appContext!!,
            entry.storageRoot)
        var dir = video.parentFile
        while (dir != null && dir != root &&
            dir.absolutePath.startsWith(root.absolutePath)) {
            if (!dir.delete()) break
            dir = dir.parentFile
        }
    }

    /** 批量删除（下载页多选）：取消进行中任务并删文件，返回删除数。 */
    fun deleteMany(keys: Set<String>): Int {
        if (keys.isEmpty()) return 0
        var removed = 0
        for (entry in entries.filter { it.key in keys }) {
            queue.remove(entry.key)
            if (currentKey == entry.key) currentJob?.cancel()
            deleteFiles(entry)
            removed++
        }
        entries.removeAll { it.key in keys }
        persist()
        return removed
    }

    /**
     * 自动重试：慢速超时/网络中断不打成暂停失败，退避后断点
     * 续传自动继续（wei 反馈慢速时全部变继续下载要逐个点）。
     * 只有用户手动暂停（取消）才停；重试耗尽才标失败。
     */
    private suspend fun downloadWithRetry(api: EmbyApi, key: String) {
        var attempt = 0
        while (true) {
            try {
                downloadOnce(api, key)
                return
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(Dispatchers.Main) {
                    update(key) {
                        if (it.status == DownloadStatus.Downloading)
                            it.copy(status = DownloadStatus.Paused,
                                speedBytesPerSec = 0,
                                downloadedBytes = videoFile(it).length())
                        else it
                    }
                }
                return
            } catch (e: Exception) {
                attempt++
                if (attempt > DownloadLogic.MAX_AUTO_RETRIES) {
                    withContext(Dispatchers.Main) {
                        update(key) {
                            it.copy(status = DownloadStatus.Failed,
                                speedBytesPerSec = 0,
                                error = e.message ?: "网络错误",
                                downloadedBytes = videoFile(it).length())
                        }
                    }
                    return
                }
                withContext(Dispatchers.Main) {
                    update(key) { it.copy(
                        status = DownloadStatus.Downloading,
                        speedBytesPerSec = 0,
                        error = "网络中断，自动重试 $attempt/" +
                            DownloadLogic.MAX_AUTO_RETRIES) }
                }
                delay(DownloadLogic.retryDelayMillis(attempt))
            }
        }
    }

    private suspend fun downloadOnce(api: EmbyApi, key: String) {
        var entry = entries.firstOrNull { it.key == key } ?: return
        try {
            entry = refinePath(api, entry)
            // 外挂字幕先下（小文件），失败不阻断视频
            downloadSubtitles(api, entry)
            val file = videoFile(entry)
            val existing = if (file.exists()) file.length() else 0L
            val url = api.directStreamUrl(entry.item.id, entry.source?.id)
            val builder = Request.Builder().url(url)
            if (existing > 0) builder.header("Range", "bytes=$existing-")
            http.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    throw IllegalStateException("服务器返回 ${response.code}")
                }
                val body = response.body
                    ?: throw IllegalStateException("空响应")
                // 服务器不支持断点（200 全量）时从头写
                val resume = existing > 0 && response.code == 206
                val total = when {
                    response.code == 206 ->
                        existing + (body.contentLength().takeIf { it > 0 }
                            ?: 0)
                    body.contentLength() > 0 -> body.contentLength()
                    else -> entry.totalBytes
                }
                update(key) { it.copy(totalBytes = total,
                    downloadedBytes = if (resume) existing else 0) }
                var written = if (resume) existing else 0L
                var lastReport = 0L
                var speedMarkBytes = written
                var speedMarkTime = System.nanoTime()
                FileOutputStream(file, resume).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    val input = body.byteStream()
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        written += read
                        val now = System.nanoTime()
                        if (written - lastReport > 2 * 1024 * 1024 ||
                            now - speedMarkTime >= 1_000_000_000L) {
                            lastReport = written
                            val elapsedSec =
                                (now - speedMarkTime) / 1e9
                            val speed = if (elapsedSec > 0)
                                ((written - speedMarkBytes) /
                                    elapsedSec).toLong() else 0L
                            speedMarkBytes = written
                            speedMarkTime = now
                            val snapshot = written
                            withContext(Dispatchers.Main) {
                                update(key) {
                                    it.copy(downloadedBytes = snapshot,
                                        speedBytesPerSec = speed,
                                        error = null)
                                }
                            }
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    update(key) {
                        it.copy(status = DownloadStatus.Done,
                            speedBytesPerSec = 0, error = null,
                            downloadedBytes = written,
                            totalBytes = if (total > 0) total else written)
                    }
                }
            }
        } catch (e: Exception) {
            // 交给 downloadWithRetry：取消=手动暂停，其余自动重试
            throw e
        }
    }

    /**
     * 下载开始前用服务器祖先链精修结构路径（真实媒体库名/剧名/
     * 季名）；已有文件字节（续传）或旧下载不挪位置，
     * 祖先链拉不到保持兜底结构，不阻断下载。
     */
    private suspend fun refinePath(api: EmbyApi,
                                   entry: DownloadEntry): DownloadEntry {
        val relative = entry.relativePath ?: return entry
        if (videoFile(entry).exists() &&
            videoFile(entry).length() > 0) return entry
        val ancestors = runCatching { api.ancestors(entry.item.id) }
            .getOrDefault(emptyList())
        if (ancestors.isEmpty()) return entry
        val refined = DownloadPathLogic.relativePath(
            entry.item, entry.source, ancestors)
        if (refined == relative) return entry
        val root = DownloadStorage.rootFor(appContext!!,
            entry.storageRoot)
        val deduped = DownloadPathLogic.dedupeRelativePath(refined) {
            File(root, it).exists() &&
                entries.none { e -> e.key != entry.key &&
                    e.relativePath == it &&
                    e.storageRoot == entry.storageRoot }
        }
        val updated = entry.copy(
            relativePath = deduped,
            fileName = deduped.substringAfterLast('/'))
        withContext(Dispatchers.Main) {
            update(entry.key) { updated }
        }
        return updated
    }

    private suspend fun downloadSubtitles(api: EmbyApi,
                                          entry: DownloadEntry) {
        val source = entry.source ?: return
        val external = source.subtitleStreams.filter { it.isExternal }
        if (external.isEmpty()) return
        val dir = entryDir(entry)
        val saved = mutableListOf<String>()
        for (stream in external) {
            val url = api.externalSubtitleUrl(entry.item.id, source.id,
                stream) ?: continue
            val format = ExternalSubtitleLogic.streamFormat(stream.codec)
                ?: continue
            // 新下载字幕与视频同文件夹同名加语言后缀；旧下载保持旧名
            val name = entry.relativePath?.let {
                DownloadPathLogic.subtitleFileName(
                    it, stream.language, stream.index, format)
            } ?: "sub-${stream.index}.$format"
            val file = File(dir, name)
            if (!file.exists() || file.length() == 0L) {
                runCatching {
                    http.newCall(Request.Builder().url(url).build())
                        .execute().use { response ->
                            if (response.isSuccessful) {
                                response.body?.bytes()?.let {
                                    file.writeBytes(it)
                                }
                            }
                        }
                }
            }
            if (file.exists() && file.length() > 0) saved += name
        }
        if (saved.isNotEmpty()) withContext(Dispatchers.Main) {
            update(entry.key) { it.copy(subtitleFiles = saved) }
        }
    }
}
