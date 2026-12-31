package app.lumeplayer.ui

import app.lumeplayer.data.MediaItem

/**
 * 详情选集定位/跳集纯逻辑（A6，可单测，只借鉴 Infuse 自动选下一集与
 * 长剧范围跳集的交互思路，自行实现）：
 * - 进详情自动定位集 = 继续观看集（有进度未看完）或下一未看集，
 *   全部看完回第一集（与 SeriesLogic.pickContinueEpisode 一致）；
 * - 长季按 20 集切范围（1-20 / 21-40 …），范围行 + 集数网格两级跳集；
 * - 翻页键（频道±/PageUp/PageDown）一次跳一个范围；
 * - 遥控数字键输入集号直达（100 集剧 2 次按键）。
 */
object EpisodeJumpLogic {

    /** 一个范围在当前季集列表中的下标区间（0 起，含两端）与展示文案。 */
    data class EpisodeRange(
        val startIndex: Int,
        val endIndex: Int,
        val label: String,
    )

    const val RANGE_SIZE = 20

    /** 集号展示：优先服务器集号，缺失时用季内序号（1 起）。 */
    fun episodeNumber(episode: MediaItem, indexInSeason: Int): Int =
        episode.indexNumber ?: (indexInSeason + 1)

    /** 按 RANGE_SIZE 切范围；文案用真实集号（如 1-20、21-40，末段 81-100）。 */
    fun ranges(episodes: List<MediaItem>,
               rangeSize: Int = RANGE_SIZE): List<EpisodeRange> {
        if (episodes.isEmpty()) return emptyList()
        val size = rangeSize.coerceAtLeast(1)
        return episodes.indices.chunked(size).map { chunk ->
            val start = chunk.first()
            val end = chunk.last()
            val startNo = episodeNumber(episodes[start], start)
            val endNo = episodeNumber(episodes[end], end)
            EpisodeRange(start, end,
                if (startNo == endNo) "$startNo" else "$startNo-$endNo")
        }
    }

    /** 某集（季内下标）落在第几个范围；下标越界时夹到首/末范围，空表返回 0。 */
    fun rangeIndexFor(episodeIndex: Int, episodeCount: Int,
                      rangeSize: Int = RANGE_SIZE): Int {
        if (episodeCount <= 0) return 0
        val size = rangeSize.coerceAtLeast(1)
        return (episodeIndex.coerceIn(0, episodeCount - 1)) / size
    }

    /**
     * 自动定位集在当前季列表中的下标：定位集不在本季（切到别的季看）返回 -1，
     * 界面此时不强行滚动，只在定位集所在季高亮。
     */
    fun targetIndexInSeason(seasonEpisodes: List<MediaItem>,
                            target: MediaItem?): Int =
        if (target == null) -1
        else seasonEpisodes.indexOfFirst { it.id == target.id }

    /** 定位集徽章文案：有进度=继续观看，未看=下一集，全看完回第一集=从头看。 */
    fun targetBadge(episode: MediaItem): String = when {
        episode.playbackPositionTicks > 0 && !episode.played -> "▶ 继续观看"
        !episode.played -> "▶ 下一集"
        else -> "▶ 从头看"
    }

    /** 翻页跳集：从当前集跳 ±一个范围，夹在季内首末集之间。 */
    fun pageJumpIndex(currentIndex: Int, episodeCount: Int, forward: Boolean,
                      rangeSize: Int = RANGE_SIZE): Int {
        if (episodeCount <= 0) return -1
        val size = rangeSize.coerceAtLeast(1)
        val delta = if (forward) size else -size
        return (currentIndex + delta).coerceIn(0, episodeCount - 1)
    }

    /**
     * 数字键直达：按集号在本季找集（集号缺失时按季内序号匹配）。
     * 找不到返回 -1（不乱跳）。输入 0 或负数同样返回 -1。
     */
    fun indexForEpisodeNumber(seasonEpisodes: List<MediaItem>,
                              number: Int): Int {
        if (number <= 0) return -1
        return seasonEpisodes.withIndex().firstOrNull { (index, ep) ->
            episodeNumber(ep, index) == number
        }?.index ?: -1
    }

    /** 集数网格列数：TV 一行 10 个（20 集范围正好两行），手机一行 5 个。 */
    fun gridColumns(isTv: Boolean): Int = if (isTv) 10 else 5

    /** 是否值得显示范围/网格跳集：超过一个范围才需要，短季直接列表选。 */
    fun showJumpUi(episodeCount: Int, rangeSize: Int = RANGE_SIZE): Boolean =
        episodeCount > rangeSize.coerceAtLeast(1)
}
