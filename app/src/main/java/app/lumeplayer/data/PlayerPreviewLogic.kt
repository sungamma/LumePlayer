package app.lumeplayer.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/**
 * 播放页遥控增强纯逻辑（A3，参照 Jellyfin Trickplay / Netflix
 * post-play / Aurelia Ends at 的交互思路，自行实现，可单测）：
 * - Trickplay 图集坐标：服务器把每 intervalMs 一张的缩略图拼成
 *   tileWidth×tileHeight 的图集（tile），拖动时按目标时间算出
 *   第几张图集的第几列第几行，界面裁切显示那一格；
 * - 无 Trickplay（Emby / Jellyfin 未生成）时降级章节图、再降级
 *   剧照/背景图，都没有就只显示时间；
 * - 预计结束时间按当前倍速折算剩余真实时长；
 * - 片尾下一集卡触发窗口与倒计时，与自动跳片尾/自动连播协调：
 *   卡片在片尾段（或最后 20 秒）提前出现，倒计时就是剩余播放
 *   时间，播完直接切集不再二次弹卡倒计时；用户取消后本集不再
 *   自动跳片尾、不再自动连播，片尾看完正常退出；手动暂停时
 *   不弹卡、不切集。
 */

/** Jellyfin Trickplay 一档分辨率的图集参数（条目 Trickplay 字段）。 */
data class TrickplayInfo(
    val mediaSourceId: String,
    val width: Int,
    val height: Int,
    val tileWidth: Int,
    val tileHeight: Int,
    val thumbnailCount: Int,
    val intervalMs: Long,
) {
    val isUsable: Boolean
        get() = width > 0 && height > 0 && tileWidth > 0 && tileHeight > 0 &&
            thumbnailCount > 0 && intervalMs > 0
}

/** 目标时间对应的图集位置：第 tileIndex 张图的 column 列 row 行。 */
data class TrickplayTile(
    val tileIndex: Int,
    val column: Int,
    val row: Int,
    val thumbnailIndex: Int,
)

object TrickplayLogic {
    /** 预览框目标宽度（px）：选不小于它的最小一档，没有则选最大档。 */
    const val TARGET_WIDTH = 320

    /**
     * 从条目全部 Trickplay 档位里选一档：优先当前媒体源的档位
     * （多版本时图集按版本生成），当前源没有才用其它源兜底；
     * 宽度选 >= TARGET_WIDTH 的最小档（够清晰又不浪费流量），
     * 全部更小时选最大档。无可用档位返回 null（走降级预览）。
     */
    fun pick(infos: List<TrickplayInfo>,
             mediaSourceId: String?): TrickplayInfo? {
        val usable = infos.filter { it.isUsable }
        if (usable.isEmpty()) return null
        val own = usable.filter { it.mediaSourceId == mediaSourceId }
        val pool = own.ifEmpty { usable }
        return pool.filter { it.width >= TARGET_WIDTH }
            .minByOrNull { it.width }
            ?: pool.maxByOrNull { it.width }
    }

    /**
     * 目标位置 -> 图集坐标：缩略图序号 = 位置 / 间隔（向下取整，
     * 与服务器生成顺序一致），钳制到最后一张；图集内按行优先排布。
     */
    fun locate(info: TrickplayInfo, positionMs: Long): TrickplayTile? {
        if (!info.isUsable) return null
        val thumb = (positionMs.coerceAtLeast(0) / info.intervalMs)
            .coerceAtMost((info.thumbnailCount - 1).toLong()).toInt()
        val perTile = info.tileWidth * info.tileHeight
        val within = thumb % perTile
        return TrickplayTile(
            tileIndex = thumb / perTile,
            column = within % info.tileWidth,
            row = within / info.tileWidth,
            thumbnailIndex = thumb,
        )
    }

    /**
     * 降级章节图：取起始时间不晚于目标位置、且带章节图的最近
     * 一个章节，返回它在原章节列表中的下标（图片地址按下标拼）。
     * 目标在第一个带图章节之前、或没有任何章节图时返回 null，
     * 界面再降级剧照/只显示时间。
     */
    fun fallbackChapterIndex(chapters: List<Chapter>,
                             positionMs: Long): Int? {
        var best: Int? = null
        var bestStart = Long.MIN_VALUE
        for ((index, chapter) in chapters.withIndex()) {
            if (chapter.imageTag.isNullOrBlank()) continue
            val startMs = ChapterLogic.chapterStartMs(chapter)
            if (startMs <= positionMs && startMs >= bestStart) {
                best = index
                bestStart = startMs
            }
        }
        return best
    }
}

/** 预计结束时间（Ends at）：剩余时长按倍速折算成真实时间。 */
object EndsAtLogic {
    /** 剩余真实毫秒：(时长-位置)/倍速；时长未知/已播完返回 null。 */
    fun remainingRealMs(positionMs: Long, durationMs: Long,
                        speed: Float): Long? {
        if (durationMs <= 0 || positionMs >= durationMs) return null
        val rate = if (speed > 0f) speed.toDouble() else 1.0
        return ((durationMs - positionMs.coerceAtLeast(0)) / rate).toLong()
    }

    /**
     * 「预计 21:35 结束」文案；跨天时加「次日」前缀。
     * nowMs/zoneId 可注入便于单测，界面传当前时间与系统时区。
     */
    fun label(nowMs: Long, positionMs: Long, durationMs: Long,
              speed: Float, zoneId: ZoneId = ZoneId.systemDefault()): String? {
        val remaining = remainingRealMs(positionMs, durationMs, speed)
            ?: return null
        val now = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val end = Instant.ofEpochMilli(nowMs + remaining).atZone(zoneId)
        val time = end.format(DateTimeFormatter.ofPattern("HH:mm"))
        val dayPrefix = if (end.toLocalDate() > now.toLocalDate()) "次日 " else ""
        return "预计 $dayPrefix$time 结束"
    }

    /** 「还剩 32 分钟 / 还剩 1 小时 5 分钟」文案（按倍速折算）。 */
    fun remainingLabel(positionMs: Long, durationMs: Long,
                       speed: Float): String? {
        val remaining = remainingRealMs(positionMs, durationMs, speed)
            ?: return null
        val minutes = ceil(remaining / 60_000.0).toInt().coerceAtLeast(1)
        return if (minutes < 60) "还剩 $minutes 分钟"
        else "还剩 ${minutes / 60} 小时 ${minutes % 60} 分钟"
    }
}

/** 片尾下一集卡（Up Next）触发与倒计时判定。 */
object NextUpLogic {
    /** 没有片尾标记时，提前这么久出卡（最后 20 秒）。 */
    const val FALLBACK_WINDOW_MS = 20_000L

    /**
     * 出卡时刻：有片尾段（服务器 Outro/章节 CreditsStart/手动
     * 记片尾）就在片尾段开始时出卡，用户可立即播放跳过片尾或
     * 取消看完片尾；没有片尾段就在最后 20 秒出卡。时长太短
     * （<= 窗口）不出卡，避免刚开播就弹。
     */
    fun triggerAtMs(durationMs: Long, outroStartMs: Long?): Long? {
        if (durationMs <= FALLBACK_WINDOW_MS) return null
        val trigger = outroStartMs?.takeIf { it in 1 until durationMs }
            ?: (durationMs - FALLBACK_WINDOW_MS)
        // 片尾段异常长时最多提前 3 分钟出卡，避免正片还没看完
        // 卡片就挂在角落（正常片尾 1-2 分钟不受影响）
        return maxOf(trigger, durationMs - 180_000L)
            .takeIf { it < durationMs }
    }

    /**
     * 是否应提前（播完前）显示下一集卡。手动暂停不弹卡（不抢
     * 焦点、不抢播）；已取消过本集不再弹；播完后的卡片由
     * handleEnded 兜底，这里只管播完前窗口。
     */
    fun shouldShowPreEnd(
        isEpisode: Boolean,
        autoPlayNext: Boolean,
        hasNext: Boolean,
        hasStartedPlaying: Boolean,
        playing: Boolean,
        userPaused: Boolean,
        dismissed: Boolean,
        alreadyEnded: Boolean,
        positionMs: Long,
        durationMs: Long,
        outroStartMs: Long?,
    ): Boolean {
        if (!isEpisode || !autoPlayNext || !hasNext) return false
        if (!hasStartedPlaying || !playing || userPaused) return false
        if (dismissed || alreadyEnded) return false
        val trigger = triggerAtMs(durationMs, outroStartMs) ?: return false
        return positionMs >= trigger && positionMs < durationMs
    }

    /**
     * 卡片显示中用户倒回触发点之前（如拖回正片）：收起卡片但
     * 不算取消，再进片尾窗口时可重新出现。留 2 秒迟滞防抖动。
     */
    fun shouldHidePreEnd(positionMs: Long, durationMs: Long,
                         outroStartMs: Long?): Boolean {
        val trigger = triggerAtMs(durationMs, outroStartMs) ?: return true
        return positionMs < trigger - 2_000
    }

    /** 倒计时秒数 = 剩余播放时间按倍速折算，向上取整，最少 1。 */
    fun countdownSec(positionMs: Long, durationMs: Long,
                     speed: Float): Int {
        val remaining = EndsAtLogic.remainingRealMs(
            positionMs, durationMs, speed) ?: return 0
        return ceil(remaining / 1_000.0).toInt().coerceAtLeast(1)
    }

    /**
     * 自动跳片尾是否应让位给下一集卡：自动连播开且有下一集时，
     * 片尾段开始改为出卡倒计时，不直接跳走（否则卡片和跳片尾
     * 重复触发）；用户已取消卡片时同样不自动跳（他要看片尾）。
     * 无下一集/关连播时保持原自动跳片尾行为。
     */
    fun outroSkipYieldsToCard(
        isEpisode: Boolean,
        autoPlayNext: Boolean,
        hasNext: Boolean,
        dismissed: Boolean,
    ): Boolean = isEpisode && autoPlayNext && (hasNext || dismissed)
}
