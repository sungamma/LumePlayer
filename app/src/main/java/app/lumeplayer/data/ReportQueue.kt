package app.lumeplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 进度上报离线队列：上报失败（断网/服务器重启/远程抖动）不再
 * 丢进度，排队持久化，下次启动/下次播放/网络恢复时重试补报。
 * 队列只存账号键不存 token，补报时按账号键找当前登录态；
 * 账号已删除的条目直接丢弃。同条目同类只保留最新一条，
 * 停止上报覆盖未补的进度上报，避免旧进度盖掉最终位置。
 */
data class ReportQueueEntry(
    val accountKey: String,
    val itemId: String,
    val mediaSourceId: String?,
    val positionTicks: Long,
    val playSessionId: String,
    val playMethod: String,
    /** progress / stopped / markPlayed */
    val kind: String,
    val createdAtMs: Long,
    val attempts: Int = 0,
)

object ReportQueueLogic {
    const val MAX_ENTRIES = 100
    const val MAX_AGE_MS = 7L * 24 * 3600 * 1000

    fun encode(entries: List<ReportQueueEntry>): String {
        val array = JSONArray()
        for (entry in entries) {
            array.put(JSONObject()
                .put("accountKey", entry.accountKey)
                .put("itemId", entry.itemId)
                .put("mediaSourceId", entry.mediaSourceId ?: JSONObject.NULL)
                .put("positionTicks", entry.positionTicks)
                .put("playSessionId", entry.playSessionId)
                .put("playMethod", entry.playMethod)
                .put("kind", entry.kind)
                .put("createdAtMs", entry.createdAtMs)
                .put("attempts", entry.attempts))
        }
        return array.toString()
    }

    fun decode(raw: String?): List<ReportQueueEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<ReportQueueEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val accountKey = obj.optString("accountKey")
                .takeIf { it.isNotBlank() } ?: continue
            val itemId = obj.optString("itemId")
                .takeIf { it.isNotBlank() } ?: continue
            val kind = obj.optString("kind")
                .takeIf { it in setOf("progress", "stopped", "markPlayed") }
                ?: continue
            out += ReportQueueEntry(
                accountKey = accountKey,
                itemId = itemId,
                mediaSourceId = obj.optString("mediaSourceId")
                    .takeIf { it.isNotBlank() && it != "null" },
                positionTicks = obj.optLong("positionTicks", 0),
                playSessionId = obj.optString("playSessionId"),
                playMethod = obj.optString("playMethod", "DirectPlay"),
                kind = kind,
                createdAtMs = obj.optLong("createdAtMs", 0),
                attempts = obj.optInt("attempts", 0),
            )
        }
        return out
    }

    /**
     * 入队去重：同账号+条目+类型只留最新；stopped 入队时
     * 移除同条目未补的 progress（最终位置为准）；
     * 超龄/超量丢最旧。
     */
    fun enqueue(entries: List<ReportQueueEntry>,
                entry: ReportQueueEntry,
                nowMs: Long): List<ReportQueueEntry> {
        var next = entries.filterNot {
            it.accountKey == entry.accountKey &&
                it.itemId == entry.itemId &&
                (it.kind == entry.kind ||
                    (entry.kind == "stopped" && it.kind == "progress"))
        }
        next = next + entry
        return prune(next, nowMs)
    }

    fun prune(entries: List<ReportQueueEntry>,
              nowMs: Long): List<ReportQueueEntry> {
        val fresh = entries.filter { nowMs - it.createdAtMs <= MAX_AGE_MS }
        return if (fresh.size <= MAX_ENTRIES) fresh
        else fresh.takeLast(MAX_ENTRIES)
    }

    /** 补报失败后的退避（毫秒）：1 分钟起翻倍，封顶 1 小时。 */
    fun backoffMs(attempts: Int): Long {
        val shift = attempts.coerceIn(0, 6)
        return minOf(60_000L shl shift, 3600_000L)
    }

    fun isDue(entry: ReportQueueEntry, nowMs: Long): Boolean =
        entry.attempts == 0 ||
            nowMs - entry.createdAtMs >= backoffMs(entry.attempts - 1)
}

/** 队列持久化（普通 prefs：无 token，只有账号键与位置）。 */
class ReportQueueStore(context: Context) {
    private val prefs = context.getSharedPreferences(
        "report_queue", Context.MODE_PRIVATE)

    @Synchronized
    fun entries(): List<ReportQueueEntry> =
        ReportQueueLogic.decode(prefs.getString(KEY, null))

    @Synchronized
    fun enqueue(entry: ReportQueueEntry) {
        val next = ReportQueueLogic.enqueue(
            entries(), entry, System.currentTimeMillis())
        prefs.edit().putString(KEY, ReportQueueLogic.encode(next)).apply()
    }

    @Synchronized
    fun save(entries: List<ReportQueueEntry>) {
        prefs.edit().putString(KEY,
            ReportQueueLogic.encode(entries)).apply()
    }

    companion object { private const val KEY = "entries" }
}

/** 队列补报：按账号键找登录态逐条补，成功移除、失败留队退避。 */
object ReportQueueFlusher {
    private val flushing = java.util.concurrent.atomic.AtomicBoolean(false)

    /** 返回成功补报条数；并发调用直接返回 0 不重复补。 */
    suspend fun flush(context: Context): Int {
        if (!flushing.compareAndSet(false, true)) return 0
        try {
            val store = ReportQueueStore(context)
            val now = System.currentTimeMillis()
            var entries = ReportQueueLogic.prune(store.entries(), now)
            if (entries.isEmpty()) {
                store.save(entries)
                return 0
            }
            val accounts = SessionStore(context).loadAccounts().first
                .associateBy { it.key }
            var flushed = 0
            val remaining = mutableListOf<ReportQueueEntry>()
            for (entry in entries) {
                val account = accounts[entry.accountKey]
                if (account == null) continue // 账号已删，丢弃
                if (!ReportQueueLogic.isDue(entry, now)) {
                    remaining += entry
                    continue
                }
                val api = EmbyApi(account.session)
                val ok = runCatching {
                    when (entry.kind) {
                        "progress" -> api.reportProgress(entry.itemId,
                            entry.mediaSourceId, entry.positionTicks,
                            entry.playSessionId, isPaused = true,
                            playMethod = entry.playMethod)
                        "stopped" -> api.reportStopped(entry.itemId,
                            entry.mediaSourceId, entry.positionTicks,
                            entry.playSessionId, entry.playMethod)
                        else -> api.markPlayed(entry.itemId)
                    }
                }.isSuccess
                if (ok) flushed++
                else remaining += entry.copy(
                    attempts = entry.attempts + 1,
                    createdAtMs = now)
            }
            store.save(remaining)
            return flushed
        } finally {
            flushing.set(false)
        }
    }
}
