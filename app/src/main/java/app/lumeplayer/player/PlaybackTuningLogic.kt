package app.lumeplayer.player

/**
 * 起播提速调优纯逻辑（可单测）：
 * - mpv 预读参数按设备内存分档（内存大预读多、起播后少卡；
 *   内存小收紧防被系统杀）；
 * - 服务器在局域网时缓冲更激进（起播等待短），远程保守；
 * - 缓冲提示分级与下载速度文案。
 */
object PlaybackTuningLogic {

    data class MpvCache(
        val demuxerMaxBytes: Long,
        val demuxerMaxBackBytes: Long,
        val readaheadSecs: Int,
        val streamBufferSize: Int,
    )

    /** 按总内存分档：>=6GB 大、>=3GB 中、其余小。 */
    fun mpvCache(totalMemBytes: Long): MpvCache {
        val gb = totalMemBytes / (1024L * 1024 * 1024)
        return when {
            gb >= 6 -> MpvCache(
                demuxerMaxBytes = 256L * 1024 * 1024,
                demuxerMaxBackBytes = 64L * 1024 * 1024,
                readaheadSecs = 30,
                streamBufferSize = 4 * 1024 * 1024)
            gb >= 3 -> MpvCache(
                demuxerMaxBytes = 128L * 1024 * 1024,
                demuxerMaxBackBytes = 32L * 1024 * 1024,
                readaheadSecs = 20,
                streamBufferSize = 2 * 1024 * 1024)
            else -> MpvCache(
                demuxerMaxBytes = 64L * 1024 * 1024,
                demuxerMaxBackBytes = 16L * 1024 * 1024,
                readaheadSecs = 12,
                streamBufferSize = 1024 * 1024)
        }
    }

    /** 缓冲档位缩放：0小=0.5倍 1标准=1倍 2大=2倍（封顶防爆内存）。 */
    fun scaleMpvCache(cache: MpvCache, bufferTier: Int): MpvCache {
        val factor = when (bufferTier.coerceIn(0, 2)) {
            0 -> 0.5; 2 -> 2.0; else -> 1.0
        }
        if (factor == 1.0) return cache
        return MpvCache(
            demuxerMaxBytes = (cache.demuxerMaxBytes * factor).toLong()
                .coerceAtMost(512L * 1024 * 1024),
            demuxerMaxBackBytes = (cache.demuxerMaxBackBytes * factor)
                .toLong().coerceAtMost(128L * 1024 * 1024),
            readaheadSecs = (cache.readaheadSecs * factor).toInt()
                .coerceIn(5, 60),
            streamBufferSize = (cache.streamBufferSize * factor).toInt()
                .coerceAtMost(8 * 1024 * 1024),
        )
    }

    fun scaleDvBuffer(buffer: DvBuffer, bufferTier: Int): DvBuffer {
        val factor = when (bufferTier.coerceIn(0, 2)) {
            0 -> 0.5; 2 -> 2.0; else -> 1.0
        }
        if (factor == 1.0) return buffer
        return DvBuffer(
            minBufferMs = (buffer.minBufferMs * factor).toInt()
                .coerceIn(5_000, 60_000),
            maxBufferMs = (buffer.maxBufferMs * factor).toInt()
                .coerceIn(10_000, 90_000),
            bufferForPlaybackMs = buffer.bufferForPlaybackMs,
            bufferForPlaybackAfterRebufferMs =
                buffer.bufferForPlaybackAfterRebufferMs,
        )
    }

    /** Media3 缓冲时长（毫秒）：局域网激进起播，远程保守防卡。 */
    data class DvBuffer(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
    )

    fun dvBuffer(isLan: Boolean): DvBuffer = if (isLan) {
        // 局域网带宽足：攒 1 秒就起播，卡顿后攒 2 秒恢复
        DvBuffer(10_000, 30_000, 1_000, 2_000)
    } else {
        DvBuffer(15_000, 30_000, 2_500, 5_000)
    }

    /**
     * 服务器是否局域网地址：私网 IP / localhost / .local /
     * 无点主机名（内网别名）算局域网；公网域名/IP 算远程。
     */
    fun isLanUrl(url: String): Boolean {
        val host = url.substringAfter("://", url)
            .substringBefore('/').substringBefore(':')
            .trim().lowercase()
        if (host.isEmpty()) return false
        if (host == "localhost" || host.endsWith(".local")) return true
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() != null }) {
            val a = parts[0].toInt(); val b = parts[1].toInt()
            return a == 10 || a == 127 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254)
        }
        // 无点主机名多为内网别名（如 nas、emby-server）
        return !host.contains('.')
    }

    /** 下载速度文案：B/s -> KB/s / MB/s，速度未知返回 null。 */
    fun formatSpeed(bytesPerSec: Long): String? = when {
        bytesPerSec <= 0 -> null
        bytesPerSec < 1024 * 1024 ->
            "%.0f KB/s".format(bytesPerSec / 1024.0)
        else -> "%.1f MB/s".format(bytesPerSec / 1024.0 / 1024)
    }

    /**
     * 缓冲提示分级：起播中 / 缓冲中 / 等太久提示网络较慢。
     * bufferingMs 为本次缓冲已持续时长。
     */
    fun bufferingLabel(started: Boolean, bufferingMs: Long): String = when {
        !started && bufferingMs < 8_000 -> "正在起播…"
        bufferingMs >= 8_000 -> "网络较慢，正在缓冲…"
        else -> "缓冲中…"
    }
}
