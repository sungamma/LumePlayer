package app.lumeplayer.data

/** 可跳过时段：kind 为 intro/outro，startMs/endMs 为毫秒区间。 */
data class SkipSegment(val kind: String, val startMs: Long, val endMs: Long) {
    val label: String get() = if (kind == "intro") "跳过片头" else "跳过片尾"
}

/**
 * 跳过片头片尾判定（纯函数，可单测）。优先级：
 * 1. 服务器媒体片段（MediaSegments 的 Intro/Outro）；
 * 2. 章节 MarkerType（IntroStart/IntroEnd/CreditsStart）；
 * 3. 章节名识别（片头/Opening/OP、片尾/Ending/Credits/ED 等）；
 * 4. 按季手动秒数（播放页「记片头/记片尾」保存）；
 * 5. 设置里的全局手动秒数（仅剧集）。
 * 高优先级来源只要给出任一时段就整组采用，不与低优先级混拼，
 * 避免服务器标记与手动秒数互相打架。
 */
object SkipLogic {
    fun resolve(
        segments: List<MediaSegment>,
        chapters: List<Chapter>,
        durationMs: Long,
        isEpisode: Boolean,
        seasonIntroSec: Int = 0,
        seasonOutroSec: Int = 0,
        globalIntroSec: Int = 0,
        globalOutroSec: Int = 0,
    ): List<SkipSegment> {
        fromSegments(segments, durationMs).takeIf { it.isNotEmpty() }
            ?.let { return it }
        fromMarkers(chapters, durationMs).takeIf { it.isNotEmpty() }
            ?.let { return it }
        fromChapterNames(chapters, durationMs).takeIf { it.isNotEmpty() }
            ?.let { return it }
        if (!isEpisode || durationMs <= 0) return emptyList()
        val introSec = if (seasonIntroSec > 0) seasonIntroSec else globalIntroSec
        val outroSec = if (seasonOutroSec > 0) seasonOutroSec else globalOutroSec
        return manual(introSec, outroSec, durationMs)
    }

    /** 当前位置落在哪个可跳过时段（结束前 1 秒内不再提示，避免刚跳完又弹）。 */
    fun activeAt(segments: List<SkipSegment>, positionMs: Long): SkipSegment? =
        segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - 1_000 }

    private fun fromSegments(segments: List<MediaSegment>,
                             durationMs: Long): List<SkipSegment> =
        segments.mapNotNull { seg ->
            val kind = when (seg.type.lowercase()) {
                "intro" -> "intro"
                "outro", "credits" -> "outro"
                else -> null
            } ?: return@mapNotNull null
            val start = Ticks.ticksToMs(seg.startTicks).coerceAtLeast(0)
            var end = Ticks.ticksToMs(seg.endTicks)
            if (durationMs > 0) end = end.coerceAtMost(durationMs)
            if (end - start < 3_000) null else SkipSegment(kind, start, end)
        }.sortedBy { it.startMs }

    private fun fromMarkers(chapters: List<Chapter>,
                            durationMs: Long): List<SkipSegment> {
        val sorted = chapters.sortedBy { it.startTicks }
        val result = mutableListOf<SkipSegment>()
        val introStart = sorted.firstOrNull {
            it.markerType.equals("IntroStart", true) }
        val introEnd = sorted.firstOrNull {
            it.markerType.equals("IntroEnd", true) }
        if (introStart != null && introEnd != null &&
            introEnd.startTicks > introStart.startTicks) {
            result += SkipSegment("intro",
                Ticks.ticksToMs(introStart.startTicks),
                Ticks.ticksToMs(introEnd.startTicks))
        }
        val credits = sorted.firstOrNull {
            it.markerType.equals("CreditsStart", true) ||
                it.markerType.equals("OutroStart", true) }
        if (credits != null && durationMs > 0) {
            val start = Ticks.ticksToMs(credits.startTicks)
            if (durationMs - start >= 3_000)
                result += SkipSegment("outro", start, durationMs)
        }
        return result
    }

    private fun fromChapterNames(chapters: List<Chapter>,
                                 durationMs: Long): List<SkipSegment> {
        val sorted = chapters.sortedBy { it.startTicks }
        if (sorted.size < 2) return emptyList()
        val result = mutableListOf<SkipSegment>()
        sorted.forEachIndexed { index, chapter ->
            val kind = classifyChapterName(chapter.name) ?: return@forEachIndexed
            val start = Ticks.ticksToMs(chapter.startTicks).coerceAtLeast(0)
            val nextStart = sorted.getOrNull(index + 1)
                ?.let { Ticks.ticksToMs(it.startTicks) }
            val end = when {
                kind == "outro" && durationMs > 0 -> durationMs
                nextStart != null -> nextStart
                durationMs > 0 -> durationMs
                else -> return@forEachIndexed
            }
            // 片头只认前半段、片尾只认后半段，防章节名误伤正片
            if (durationMs > 0) {
                if (kind == "intro" && start > durationMs / 2) return@forEachIndexed
                if (kind == "outro" && start < durationMs / 2) return@forEachIndexed
            }
            if (end - start >= 3_000 && result.none { it.kind == kind })
                result += SkipSegment(kind, start, end)
        }
        return result.sortedBy { it.startMs }
    }

    /** 章节名分类：返回 intro/outro/null。OP/ED 只认独立词，避免误伤英文标题。 */
    fun classifyChapterName(name: String?): String? {
        val raw = name?.trim()?.lowercase().orEmpty()
        if (raw.isBlank()) return null
        val introWords = listOf("片头", "op曲", "主题曲", "opening", "intro",
            "main title", "title sequence")
        val outroWords = listOf("片尾", "ed曲", "片尾曲", "ending", "outro",
            "credits", "end credits", "closing")
        if (outroWords.any { raw.contains(it) }) return "outro"
        if (introWords.any { raw.contains(it) }) return "intro"
        val tokens = raw.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        if ("op" in tokens) return "intro"
        if ("ed" in tokens) return "outro"
        return null
    }

    private fun manual(introSec: Int, outroSec: Int,
                       durationMs: Long): List<SkipSegment> {
        val result = mutableListOf<SkipSegment>()
        if (introSec > 0) {
            val end = introSec * 1_000L
            if (end in 3_000 until durationMs)
                result += SkipSegment("intro", 0, end)
        }
        if (outroSec > 0) {
            val start = durationMs - outroSec * 1_000L
            if (start > 0 && durationMs - start >= 3_000)
                result += SkipSegment("outro", start, durationMs)
        }
        return result
    }

    /** 设置里全局秒数循环档位（0=关）。 */
    fun nextSeconds(current: Int): Int = when {
        current <= 0 -> 30
        current < 60 -> 60
        current < 90 -> 90
        current < 120 -> 120
        else -> 0
    }

    fun formatSeconds(sec: Int): String = if (sec <= 0) "关" else "${sec}秒"
}
