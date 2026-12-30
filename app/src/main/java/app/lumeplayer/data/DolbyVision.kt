package app.lumeplayer.data

/**
 * 杜比视界判定：按 MediaSource 元数据判断是否为杜比视界片源。
 * 依据服务器为所选 MediaSource 报告的元数据，判定不到保守走 mpv。
 */
object DolbyVision {
    fun isDolbyVision(source: MediaSource?): Boolean {
        if (source == null) return false
        if (source.isInfiniteStream || source.liveStreamId != null) return false
        val video = source.videoStream ?: return false
        val range = ((video.videoRangeType ?: "") + (video.videoRange ?: ""))
            .uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (range.contains("DOVI") || range.contains("DOLBYVISION")) return true
        if ((video.dvProfile ?: 0) > 0) return true
        return false
    }
}

/** Emby ticks（100 纳秒）与毫秒互转。 */
object Ticks {
    const val PER_MS: Long = 10_000L
    const val PER_SECOND: Long = 10_000_000L
    fun msToTicks(ms: Long): Long = ms * PER_MS
    fun ticksToMs(ticks: Long): Long = ticks / PER_MS
    fun formatDuration(ticks: Long?): String {
        if (ticks == null || ticks <= 0) return ""
        val totalSeconds = ticks / PER_SECOND
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
    fun formatMs(ms: Long): String = formatDuration(msToTicks(ms.coerceAtLeast(0)))
}
