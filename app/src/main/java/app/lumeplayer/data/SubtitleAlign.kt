package app.lumeplayer.data

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 字幕自动对齐纯逻辑（可单测）：拿一条时间轴可信的参考轨
 * （通常是服务器外挂轨）校正目标字幕（在线下载/本地/另一条外挂）的
 * 整体偏移与漂移（帧率不一致导致的越播越偏，如 25fps 字幕配
 * 23.976fps 片源）。
 *
 * 方法：先按 cue 起始时刻做偏移投票找整体平移，再对匹配上的
 * cue 对做线性回归得到 slope（漂移）+ offset，迭代两轮收敛。
 * 匹配度 = 双向匹配率的调和平均（参考轨与目标轨各有多大比例
 * 的 cue 能在校正后对上），低于阈值（默认 85%）不套用，
 * 宁可不对齐也不把字幕改坏。手动延迟仍可在此基础上微调。
 */
object SubtitleAlignLogic {

    /** 默认匹配度阈值（百分比）：低于此值不自动套用。 */
    const val DEFAULT_THRESHOLD_PERCENT = 85

    /** 参与对齐的最少 cue 数：太少统计不可靠，直接放弃。 */
    const val MIN_CUES = 20

    /** 偏移搜索范围：字幕整体错位超过这个数多半是错集/错版本。 */
    const val MAX_OFFSET_MS = 120_000L

    /** 漂移斜率合理范围：覆盖 23.976↔25、24↔25 等帧率换算。 */
    const val MIN_SLOPE = 0.90
    const val MAX_SLOPE = 1.11

    /** 匹配容差：校正后起始时刻差在此内算对上同一句。 */
    const val MATCH_TOLERANCE_MS = 600L

    data class Result(
        /** 校正公式：correctedMs = slope * targetMs + offsetMs。 */
        val slope: Double,
        val offsetMs: Long,
        /** 匹配度 0-100（整数百分比）。 */
        val matchPercent: Int,
        /** 匹配上的 cue 对数。 */
        val matchedPairs: Int,
        /** 是否达到阈值、可以套用。 */
        val applied: Boolean,
    ) {
        /** 给用户看的一句话说明。 */
        fun describe(): String {
            val offsetSec = offsetMs / 1000.0
            val offsetText = when {
                offsetMs == 0L -> "无整体偏移"
                offsetMs > 0 -> "整体延后 ${trimSec(offsetSec)} 秒"
                else -> "整体提前 ${trimSec(-offsetSec)} 秒"
            }
            val driftText = if (abs(slope - 1.0) < 0.0005) ""
            else "，漂移校正 ×${"%.4f".format(slope)}"
            return "匹配度 $matchPercent%，$offsetText$driftText"
        }

        private fun trimSec(sec: Double): String =
            if (sec % 1.0 == 0.0) sec.toInt().toString()
            else "%.1f".format(sec)
    }

    /**
     * 计算对齐参数。reference/target 为已解析 cue 列表；
     * thresholdPercent 低于此匹配度不套用（applied=false，
     * 但仍返回算出的参数供界面说明）。
     */
    fun align(reference: List<SubtitleCue>, target: List<SubtitleCue>,
              thresholdPercent: Int = DEFAULT_THRESHOLD_PERCENT): Result {
        val ref = reference.sortedBy { it.startMs }
        val tgt = target.sortedBy { it.startMs }
        if (ref.size < MIN_CUES || tgt.size < MIN_CUES) {
            return Result(1.0, 0, 0, 0, applied = false)
        }
        // 第一轮：偏移投票。把参考与目标起始时刻两两作差，
        // 差值按 100ms 分桶计数，票最高且在搜索范围内的桶
        // 即整体偏移候选；为控复杂度只取前段 cue 投票
        // （片头对齐最能代表整体偏移，漂移在后续回归修正）。
        val voteRef = ref.take(300)
        val voteTgt = tgt.take(300)
        val buckets = HashMap<Long, Int>()
        for (r in voteRef) {
            for (t in voteTgt) {
                val diff = r.startMs - t.startMs
                if (abs(diff) > MAX_OFFSET_MS) continue
                val bucket = diff / 100
                buckets[bucket] = (buckets[bucket] ?: 0) + 1
            }
        }
        val bestBucket = buckets.maxByOrNull { it.value }?.key ?: 0L
        // 候选初值两组：偏移投票（纯平移）与首尾跨度比（漂移：
        // 两轨覆盖同一片长时跨度比即帧率比，取 5%/95% 分位
        // 抗片头片尾多余 cue）；各迭代回归后取匹配度高者。
        fun spanCandidate(): Pair<Double, Double> {
            fun at(list: List<SubtitleCue>, fraction: Double): Long =
                list[(list.size * fraction).toInt()
                    .coerceIn(list.indices)].startMs
            val refSpan = at(ref, 0.95) - at(ref, 0.05)
            val tgtSpan = at(tgt, 0.95) - at(tgt, 0.05)
            if (refSpan <= 0 || tgtSpan <= 0) return 1.0 to 0.0
            val slope0 = (refSpan.toDouble() / tgtSpan)
                .coerceIn(MIN_SLOPE, MAX_SLOPE)
            return slope0 to (at(ref, 0.05) - slope0 * at(tgt, 0.05))
        }
        fun refine(slope0: Double, offset0: Double):
                Triple<Double, Double, List<Pair<Long, Long>>> {
            var slope = slope0
            var offset = offset0
            var pairs: List<Pair<Long, Long>> = emptyList()
            repeat(3) {
                pairs = matchPairs(ref, tgt, slope, offset)
                if (pairs.size < MIN_CUES) return@repeat
                val (newSlope, newOffset) = regress(pairs)
                slope = newSlope.coerceIn(MIN_SLOPE, MAX_SLOPE)
                offset = newOffset
            }
            return Triple(slope, offset, matchPairs(ref, tgt, slope, offset))
        }
        val (spanSlope, spanOffset) = spanCandidate()
        val candidates = listOf(
            refine(1.0, (bestBucket * 100).toDouble()),
            refine(spanSlope, spanOffset),
        )
        val (slope, offset, pairs) =
            candidates.maxByOrNull { it.third.size }!!
        if (pairs.size < MIN_CUES) {
            return Result(slope, offset.roundToLong(), 0, pairs.size,
                applied = false)
        }
        // 双向匹配率调和平均：参考轨匹配率与目标轨匹配率都高
        // 才算真对上（错集字幕偶然对上几句拉不高双向率）。
        val refMatched = pairs.map { it.first }.distinct().size
        val tgtMatched = pairs.map { it.second }.distinct().size
        val refRate = refMatched.toDouble() / ref.size
        val tgtRate = tgtMatched.toDouble() / tgt.size
        val matchRate = if (refRate + tgtRate > 0)
            2 * refRate * tgtRate / (refRate + tgtRate) else 0.0
        val percent = (matchRate * 100).roundToLong().toInt()
            .coerceIn(0, 100)
        val threshold = thresholdPercent.coerceIn(50, 100)
        return Result(
            slope = slope,
            offsetMs = offset.roundToLong(),
            matchPercent = percent,
            matchedPairs = pairs.size,
            applied = percent >= threshold,
        )
    }

    /** 按公式校正全部 cue 时刻（负时刻钳到 0，结束不早于开始）。 */
    fun applyTo(cues: List<SubtitleCue>, result: Result): List<SubtitleCue> =
        cues.map { cue ->
            val start = (result.slope * cue.startMs + result.offsetMs)
                .roundToLong().coerceAtLeast(0)
            val end = (result.slope * cue.endMs + result.offsetMs)
                .roundToLong().coerceAtLeast(start + 100)
            cue.copy(startMs = start, endMs = end)
        }.sortedBy { it.startMs }

    /** cue 列表写成 SRT 文本（对齐后落盘给 mpv/DV 共用）。 */
    fun toSrt(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.sortedBy { it.startMs }.forEachIndexed { index, cue ->
            sb.append(index + 1).append('\n')
            sb.append(srtTime(cue.startMs)).append(" --> ")
                .append(srtTime(cue.endMs)).append('\n')
            sb.append(cue.text.trim()).append("\n\n")
        }
        return sb.toString()
    }

    private fun srtTime(ms: Long): String {
        val total = ms.coerceAtLeast(0)
        val h = total / 3_600_000
        val m = (total % 3_600_000) / 60_000
        val s = (total % 60_000) / 1000
        val milli = total % 1000
        return "%02d:%02d:%02d,%03d".format(h, m, s, milli)
    }

    /**
     * 配对：每个目标 cue 按公式预测时刻，在参考轨里二分找
     * 最近起始时刻，差在容差内算一对。返回 (参考起始, 目标起始)。
     */
    private fun matchPairs(ref: List<SubtitleCue>, tgt: List<SubtitleCue>,
                           slope: Double, offset: Double):
            List<Pair<Long, Long>> {
        val refStarts = ref.map { it.startMs }
        val pairs = mutableListOf<Pair<Long, Long>>()
        for (t in tgt) {
            val predicted = (slope * t.startMs + offset).roundToLong()
            val idx = refStarts.binarySearch(predicted)
            val candidates = if (idx >= 0) listOf(idx)
            else listOf(-idx - 2, -idx - 1)
            var best: Long? = null
            var bestDiff = Long.MAX_VALUE
            for (c in candidates) {
                if (c !in refStarts.indices) continue
                val diff = abs(refStarts[c] - predicted)
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = refStarts[c]
                }
            }
            if (best != null && bestDiff <= MATCH_TOLERANCE_MS) {
                pairs += best to t.startMs
            }
        }
        return pairs
    }

    /** 最小二乘 ref = slope * tgt + offset；退化时回退平移。 */
    private fun regress(pairs: List<Pair<Long, Long>>): Pair<Double, Double> {
        val n = pairs.size.toDouble()
        val meanT = pairs.sumOf { it.second } / n
        val meanR = pairs.sumOf { it.first } / n
        var numerator = 0.0
        var denominator = 0.0
        for ((r, t) in pairs) {
            numerator += (t - meanT) * (r - meanR)
            denominator += (t - meanT) * (t - meanT)
        }
        if (denominator < 1.0) return 1.0 to (meanR - meanT)
        val slope = numerator / denominator
        return slope to (meanR - slope * meanT)
    }
}
