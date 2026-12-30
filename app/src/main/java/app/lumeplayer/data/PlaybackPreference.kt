package app.lumeplayer.data

/**
 * 播放偏好记忆（P1-7）纯逻辑：按整部剧记音轨与倍速。
 * 字幕继续复用 P1-6 的按季记忆（SubtitleChoiceLogic），不在这里重复存。
 *
 * 音轨跨集不能只记轨道下标：不同集的轨道顺序/数量可能变化，
 * 因此记语言、编码、声道和当时序号，下一集按相似度匹配；
 * 语言对不上时宁可不强选，也不把用户切到完全不同的语言。
 */
data class AudioTrackPreference(
    val language: String? = null,
    val codec: String? = null,
    val channels: Int? = null,
    val ordinal: Int = 0,
)

data class AudioTrackCandidate(
    val language: String? = null,
    val codec: String? = null,
    val channels: Int? = null,
)

object PlaybackPreferenceLogic {
    /** 整部剧记忆键；电影/无剧 ID 时返回 null（沿用全局倍速、不记音轨）。 */
    fun seriesKey(seriesId: String?): String? =
        seriesId?.takeIf { it.isNotBlank() }?.let { "series_$it" }

    fun encodeAudio(preference: AudioTrackPreference): String = listOf(
        clean(preference.language),
        clean(preference.codec),
        preference.channels?.takeIf { it > 0 }?.toString().orEmpty(),
        preference.ordinal.coerceAtLeast(0).toString(),
    ).joinToString("|")

    fun decodeAudio(raw: String?): AudioTrackPreference? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("|")
        if (parts.size < 4) return null
        return AudioTrackPreference(
            language = parts[0].ifBlank { null },
            codec = parts[1].ifBlank { null },
            channels = parts[2].toIntOrNull()?.takeIf { it > 0 },
            ordinal = parts[3].toIntOrNull()?.coerceAtLeast(0) ?: 0,
        )
    }

    fun preferenceOf(candidate: AudioTrackCandidate, ordinal: Int) =
        AudioTrackPreference(
            language = candidate.language?.ifBlank { null },
            codec = candidate.codec?.ifBlank { null },
            channels = candidate.channels?.takeIf { it > 0 },
            ordinal = ordinal.coerceAtLeast(0),
        )

    /**
     * 在新一集音轨中找最接近记忆的一条，返回下标；没有可信匹配返回 -1。
     * 优先级：语言 > 编码 > 声道 > 原序号。记忆带语言而候选语言
     * 全部对不上时不强选；无语言信息时才靠编码/声道/序号兜底。
     */
    fun pickAudioIndex(preference: AudioTrackPreference,
                       candidates: List<AudioTrackCandidate>): Int {
        if (candidates.isEmpty()) return -1
        val wantedLanguage = canonicalLanguage(preference.language)
        val wantedCodec = canonicalCodec(preference.codec)
        var bestIndex = -1
        var bestScore = Int.MIN_VALUE
        candidates.forEachIndexed { index, candidate ->
            var score = 0
            val language = canonicalLanguage(candidate.language)
            when {
                wantedLanguage != null && language == wantedLanguage -> score += 100
                wantedLanguage != null && language != null -> score -= 1_000
                wantedLanguage != null -> score -= 40
            }
            val codec = canonicalCodec(candidate.codec)
            when {
                wantedCodec != null && codec == wantedCodec -> score += 35
                wantedCodec != null && codec != null -> score -= 12
            }
            when {
                preference.channels != null &&
                    candidate.channels == preference.channels -> score += 20
                preference.channels != null && candidate.channels != null ->
                    score -= 6
            }
            score += (12 - kotlin.math.abs(index - preference.ordinal) * 4)
                .coerceAtLeast(0)
            if (score > bestScore) {
                bestScore = score
                bestIndex = index
            }
        }
        // 有语言记忆时至少要语言命中；完全无元数据时同序号可信。
        val threshold = when {
            wantedLanguage != null -> 60
            wantedCodec != null || preference.channels != null -> 10
            else -> 12
        }
        return if (bestScore >= threshold) bestIndex else -1
    }

    /** 常见语言代码归一（Emby/Jellyfin/mpv/Media3 给法不完全一致）。 */
    fun canonicalLanguage(raw: String?): String? {
        val value = raw?.trim()?.lowercase()?.replace('_', '-') ?: return null
        if (value.isBlank() || value == "und") return null
        val primary = value.substringBefore('-')
        return when (primary) {
            "zh", "chi", "zho", "cmn", "yue", "chs", "cht" -> "zh"
            "en", "eng" -> "en"
            "ja", "jpn" -> "ja"
            "ko", "kor" -> "ko"
            "fr", "fra", "fre" -> "fr"
            "de", "deu", "ger" -> "de"
            "es", "spa" -> "es"
            "ru", "rus" -> "ru"
            else -> primary
        }
    }

    /** 音频编码归一（容器/引擎命名差异不影响跨集匹配）。 */
    fun canonicalCodec(raw: String?): String? {
        val value = raw?.trim()?.lowercase()
            ?.replace(Regex("[^a-z0-9]"), "") ?: return null
        if (value.isBlank()) return null
        return when {
            value in setOf("eac3", "ec3", "ddp", "dolbydigitalplus") -> "eac3"
            value in setOf("ac3", "dd", "dolbydigital") -> "ac3"
            value in setOf("truehd", "mlp", "dolbytruehd") -> "truehd"
            value.startsWith("dts") -> "dts"
            value in setOf("mp4a", "aac") -> "aac"
            else -> value
        }
    }

    private fun clean(raw: String?): String =
        raw.orEmpty().replace("|", " ").trim()
}
