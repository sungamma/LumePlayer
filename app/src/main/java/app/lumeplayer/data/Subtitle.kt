package app.lumeplayer.data

/**
 * 外挂字幕与字幕样式（P1-6 第一步）纯逻辑：
 * 样式选项/循环、延迟钳制、服务器外挂轨格式、整季字幕选择记忆的
 * 编解码与匹配、SRT/VTT/ASS 文本字幕解析（DV 内核外挂字幕叠加渲染用，
 * mpv 内核走原生 sub-add 保留 ASS 特效）。
 */

/** 字幕样式：字号档/颜色/背景/位置，存 PlayerSettings，双内核共用。 */
data class SubtitleStyle(
    val sizeIndex: Int = 1,      // 0小 1中 2大 3特大
    val colorIndex: Int = 0,     // 0白 1黄 2青 3绿
    val backgroundIndex: Int = 1, // 0无 1半透明 2不透明
    val positionIndex: Int = 0,  // 0底部 1偏上 2中下
)

object SubtitleStyleLogic {
    val sizeLabels = listOf("小", "中", "大", "特大")
    val sizeScales = listOf(0.8f, 1.0f, 1.25f, 1.5f)
    val colorLabels = listOf("白色", "黄色", "青色", "绿色")
    /** ARGB 颜色值（与 Compose Color / CaptionStyleCompat 共用）。 */
    val colorValues = listOf(
        0xFFFFFFFF.toInt(), 0xFFFFFF00.toInt(),
        0xFF00E5FF.toInt(), 0xFF69F0AE.toInt(),
    )
    val backgroundLabels = listOf("无背景", "半透明黑", "不透明黑")
    val backgroundAlphas = listOf(0, 102, 204)
    val positionLabels = listOf("底部", "偏上", "中下")
    /** DV SubtitleView 底部留白比例（控制栏显示时界面再抬高）。 */
    val bottomPaddingFractions = listOf(0.05f, 0.12f, 0.22f)
    /** mpv sub-pos（0 顶 100 底）。 */
    val mpvSubPositions = listOf(96, 89, 79)

    fun normalize(style: SubtitleStyle): SubtitleStyle = SubtitleStyle(
        sizeIndex = style.sizeIndex.coerceIn(sizeLabels.indices),
        colorIndex = style.colorIndex.coerceIn(colorLabels.indices),
        backgroundIndex = style.backgroundIndex.coerceIn(backgroundLabels.indices),
        positionIndex = style.positionIndex.coerceIn(positionLabels.indices),
    )

    fun nextIndex(current: Int, count: Int): Int =
        if (count <= 0) 0 else (current.coerceIn(0, count - 1) + 1) % count

    /** mpv 颜色字符串 #AARRGGBB。 */
    fun mpvColor(argb: Int): String = "#%08X".format(argb)

    fun mpvBackgroundColor(backgroundIndex: Int): String {
        val alpha = backgroundAlphas[
            backgroundIndex.coerceIn(backgroundAlphas.indices)]
        return mpvColor((alpha shl 24))
    }

    /** mpv sub-font-size 基准 55，按字号档缩放。 */
    fun mpvFontSize(sizeIndex: Int): Int =
        (55 * sizeScales[sizeIndex.coerceIn(sizeScales.indices)]).toInt()

    // ---- 字幕延迟：正=字幕晚出（延后），负=提前；±10 秒，0.5 秒步进 ----
    const val DELAY_STEP_MS = 500L
    const val DELAY_MAX_MS = 10_000L

    fun clampDelayMs(ms: Long): Long = ms.coerceIn(-DELAY_MAX_MS, DELAY_MAX_MS)

    fun formatDelay(ms: Long): String = when {
        ms == 0L -> "0 秒"
        ms > 0 -> "+${trimSeconds(ms)} 秒（晚出）"
        else -> "-${trimSeconds(-ms)} 秒（提前）"
    }

    private fun trimSeconds(ms: Long): String {
        val sec = ms / 1000.0
        return if (sec % 1.0 == 0.0) sec.toInt().toString() else sec.toString()
    }
}

/** 服务器外挂字幕轨 → 下载格式（Emby/Jellyfin Stream.{format}）。 */
object ExternalSubtitleLogic {
    /** 可直接文本解析/加载的格式；图形字幕（PGS 等）外挂无法文本渲染。 */
    fun streamFormat(codec: String?): String? = when (codec?.lowercase()) {
        "srt", "subrip" -> "srt"
        "ass", "ssa" -> "ass"
        "vtt", "webvtt" -> "vtt"
        "smi", "sami" -> "smi"
        else -> null
    }

    fun isTextSubtitle(codec: String?): Boolean = streamFormat(codec) != null

    /** 本地文件扩展名是否支持（选择器过滤与解析共用）。 */
    fun localFormat(fileName: String): String? =
        streamFormat(fileName.substringAfterLast('.', "").lowercase())

    fun label(stream: MediaStream): String {
        val base = stream.displayTitle ?: stream.title
            ?: listOfNotNull(stream.language, stream.codec)
                .joinToString(" ").ifBlank { "外挂字幕 ${stream.index}" }
        return "外挂 · $base"
    }
}

/**
 * 整季记住的字幕选择：关闭 / 内嵌轨（按语言）/ 服务器外挂轨（按语言）/
 * 本地文件（只对当前条目，换集不套用）。编码成短字符串存 prefs。
 */
sealed interface SubtitleChoice {
    data object Off : SubtitleChoice
    data class Internal(val language: String?) : SubtitleChoice
    data class ServerExternal(val language: String?) : SubtitleChoice
    data class LocalFile(val path: String, val name: String) : SubtitleChoice
    /** 在线字幕（迅雷）：按整季记住语言，下一集自动搜最佳匹配下载。 */
    data class Online(val language: String?) : SubtitleChoice
}

object SubtitleChoiceLogic {
    fun encode(choice: SubtitleChoice): String = when (choice) {
        SubtitleChoice.Off -> "off"
        is SubtitleChoice.Internal -> "internal|${choice.language.orEmpty()}"
        is SubtitleChoice.ServerExternal -> "external|${choice.language.orEmpty()}"
        is SubtitleChoice.LocalFile -> "local|${choice.path}|${choice.name}"
        is SubtitleChoice.Online -> "online|${choice.language.orEmpty()}"
    }

    fun decode(raw: String?): SubtitleChoice? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("|")
        return when (parts[0]) {
            "off" -> SubtitleChoice.Off
            "internal" -> SubtitleChoice.Internal(parts.getOrNull(1)?.ifBlank { null })
            "external" -> SubtitleChoice.ServerExternal(
                parts.getOrNull(1)?.ifBlank { null })
            "local" -> parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
                SubtitleChoice.LocalFile(it, parts.getOrNull(2) ?: "本地字幕")
            }
            "online" -> SubtitleChoice.Online(
                parts.getOrNull(1)?.ifBlank { null })
            else -> null
        }
    }

    /** 记忆键：剧集按整季（剧+季），电影/单集按条目。 */
    fun memoryKey(seriesId: String?, season: Int?, itemId: String): String =
        if (!seriesId.isNullOrBlank()) "series_${seriesId}_${season ?: -1}"
        else "item_$itemId"

    /**
     * 在新一集的服务器外挂轨里找与记忆语言匹配的一条；
     * 语言为空时取第一条文本外挂轨；无匹配返回 null（回退默认逻辑）。
     */
    fun matchServerExternal(
        streams: List<MediaStream>, language: String?,
    ): MediaStream? {
        val externals = streams.filter {
            it.isExternal && ExternalSubtitleLogic.isTextSubtitle(it.codec)
        }
        if (externals.isEmpty()) return null
        if (language.isNullOrBlank()) return externals.first()
        return externals.firstOrNull {
            it.language.equals(language, ignoreCase = true)
        }
    }
}

/** 一条文本字幕 cue（DV 外挂叠加渲染用）。 */
data class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

object SubtitleParser {
    /** 按格式分发解析；未知格式返回空。 */
    fun parse(content: String, format: String?): List<SubtitleCue> =
        when (format?.lowercase()) {
            "srt", "subrip" -> parseSrt(content)
            "vtt", "webvtt" -> parseVtt(content)
            "ass", "ssa" -> parseAss(content)
            else -> emptyList()
        }

    /** 当前时刻应显示的文本（延迟已由调用方加到 positionMs 上）。 */
    fun textAt(cues: List<SubtitleCue>, positionMs: Long): String? =
        cues.firstOrNull { positionMs in it.startMs until it.endMs }?.text

    private val timeRange = Regex(
        """(\d+):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d+):(\d{2}):(\d{2})[,.](\d{1,3})""")

    private fun toMs(h: String, m: String, s: String, ms: String): Long =
        ((h.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1000 +
            ms.padEnd(3, '0').take(3).toLong()

    fun parseSrt(content: String): List<SubtitleCue> {
        val out = mutableListOf<SubtitleCue>()
        val blocks = content.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val timeIdx = lines.indexOfFirst { timeRange.containsMatchIn(it) }
            if (timeIdx < 0) continue
            val match = timeRange.find(lines[timeIdx]) ?: continue
            val g = match.groupValues
            val text = lines.drop(timeIdx + 1).joinToString("\n")
                .replace(Regex("<[^>]+>"), "").trim()
            if (text.isEmpty()) continue
            out += SubtitleCue(
                toMs(g[1], g[2], g[3], g[4]), toMs(g[5], g[6], g[7], g[8]), text)
        }
        return out.sortedBy { it.startMs }
    }

    fun parseVtt(content: String): List<SubtitleCue> {
        // VTT 与 SRT 块结构相同（多了 WEBVTT 头与 cue 设置），复用 SRT 解析，
        // 时间可为 MM:SS.mmm 形式，补 00: 前缀后再解析
        val normalized = content.replace("\r\n", "\n").lines().joinToString("\n") { line ->
            if (line.contains("-->") && !Regex("""\d+:\d{2}:\d{2}""").containsMatchIn(line))
                line.replace(Regex("""(\d{2}:\d{2}[.]\d{1,3})"""), "00:$1")
            else line
        }
        return parseSrt(normalized)
    }

    fun parseAss(content: String): List<SubtitleCue> {
        val out = mutableListOf<SubtitleCue>()
        var inEvents = false
        var formatFields: List<String>? = null
        for (rawLine in content.replace("\r\n", "\n").lines()) {
            val line = rawLine.trim()
            when {
                line.startsWith("[") -> inEvents =
                    line.equals("[Events]", ignoreCase = true)
                inEvents && line.startsWith("Format:", ignoreCase = true) ->
                    formatFields = line.substringAfter(':').split(',')
                        .map { it.trim().lowercase() }
                inEvents && line.startsWith("Dialogue:", ignoreCase = true) -> {
                    val fields = formatFields ?: listOf(
                        "layer", "start", "end", "style", "name",
                        "marginl", "marginr", "marginv", "effect", "text")
                    val body = line.substringAfter(':').trim()
                    // Text 字段本身可含逗号：按字段数-1 次切分
                    val parts = body.split(",", limit = fields.size)
                    if (parts.size < fields.size) continue
                    val start = assTime(parts[fields.indexOf("start")]) ?: continue
                    val end = assTime(parts[fields.indexOf("end")]) ?: continue
                    val text = parts[fields.indexOf("text")]
                        .replace(Regex("\\{[^}]*\\}"), "")
                        .replace("\\N", "\n").replace("\\n", "\n")
                        .replace("\\h", " ").trim()
                    if (text.isNotEmpty()) out += SubtitleCue(start, end, text)
                }
            }
        }
        return out.sortedBy { it.startMs }
    }

    /** ASS 时间 H:MM:SS.cc（厘秒）。 */
    private fun assTime(raw: String): Long? {
        val match = Regex("""(\d+):(\d{2}):(\d{2})[.](\d{1,2})""")
            .find(raw.trim()) ?: return null
        val g = match.groupValues
        return toMs(g[1], g[2], g[3], g[4].padEnd(3, '0'))
    }
}
