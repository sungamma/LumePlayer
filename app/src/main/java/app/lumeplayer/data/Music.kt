package app.lumeplayer.data

/** 音乐库浏览页签：专辑/艺术家/歌曲/歌单（IncludeItemTypes 对应值）。 */
enum class MusicTab(val label: String, val itemType: String) {
    Albums("专辑", "MusicAlbum"),
    Artists("艺术家", "MusicArtist"),
    Songs("歌曲", "Audio"),
    Playlists("歌单", "Playlist"),
}

/** 循环模式：关（播完停）/ 列表循环 / 单曲循环。 */
enum class RepeatMode(val label: String) {
    Off("循环关"), All("列表循环"), One("单曲循环");

    fun next(): RepeatMode = entries[(ordinal + 1) % entries.size]
}

/** 一行歌词：startTicks 为起始位置（无时间轴的纯文本歌词为 0）。 */
data class LyricLine(val startTicks: Long, val text: String)

/**
 * 音乐纯逻辑（可单测）：曲目排序、播放队列推进（随机/循环）、
 * 时长文案、歌词当前行定位、音乐库识别。
 * 音频内核选型：Media3 ExoPlayer + NextLib FFmpeg 音频解码兜底
 * （与 DV 内核同一套渲染器工厂），FLAC 等无损直连原文件播放，
 * 不占用 mpv/DV 视频内核；切到视频播放时音乐先停（见 MusicPlayer）。
 */
object MusicLogic {
    /**
     * 音乐条目去重（保序）：同一服务器同一 id 只留第一个。
     * 艺术家/歌曲在多个音乐库或聚合多台时服务器可能重复返回，
     * 重复条目进 Lazy 列表会因 key 冲突直接崩溃（真机实测
     * 艺术家/歌曲/歌单页签一点就退），入列前先去重。
     */
    fun dedupeItems(items: List<MediaItem>): List<MediaItem> {
        val seen = mutableSetOf<String>()
        return items.filter { item ->
            // 空 id 条目直接丢弃：点进去拉不到详情、封面地址是
            // /Items//Images、播放地址也拼不出，留着只会闪退/白屏
            item.id.isNotBlank() &&
                seen.add(item.serverKey + "|" + item.id)
        }
    }

    /**
     * Lazy 列表条目 key（纯逻辑，可单测）：下标打头保证同一列表内
     * 唯一（重复条目/同名行也不冲突），再带来源与 id 让条目身份
     * 稳定。艺术家详情里专辑行/歌曲/小节标题此前混用无 key 与
     * 有 key 条目，专辑墙数据到达/切换艺术家时列表身份不稳定，
     * 是闪退嫌疑之一；现在全部条目显式唯一 key + contentType。
     */
    fun lazyKey(kind: String, index: Int, item: MediaItem): String =
        "$kind|$index|${item.serverKey}|${item.id}"

    /** 专辑墙一行（chunked 后）的 key：行号 + 行内首张专辑身份。 */
    fun albumRowKey(rowIndex: Int, row: List<MediaItem>): String =
        "albumRow|$rowIndex|" +
            row.joinToString(",") { it.serverKey + "|" + it.id }

    /** 是否音乐库（CollectionType=music，Emby/Jellyfin 同值）。 */
    fun isMusicLibrary(collectionType: String?): Boolean =
        collectionType?.equals("music", ignoreCase = true) == true

    /**
     * 专辑曲目排序：碟号（ParentIndexNumber）→ 曲号（IndexNumber），
     * 缺号的排后面，同号保服务器顺序。
     */
    fun sortTracks(tracks: List<MediaItem>): List<MediaItem> =
        tracks.sortedWith(compareBy(
            { it.parentIndexNumber ?: Int.MAX_VALUE },
            { it.indexNumber ?: Int.MAX_VALUE },
        ))

    /**
     * 下一首下标：单曲循环回到自己；随机从其余曲目里抽（队列只有一首
     * 时回自己）；顺序播放到末尾时列表循环回开头、关循环返回 null（停）。
     * randomIndex 注入便于单测，入参为 [0, bound) 的随机数。
     */
    fun nextIndex(queueSize: Int, current: Int, shuffle: Boolean,
                  repeat: RepeatMode, randomIndex: (Int) -> Int): Int? {
        if (queueSize <= 0 || current !in 0 until queueSize) return null
        if (repeat == RepeatMode.One) return current
        if (shuffle) {
            if (queueSize == 1) return if (repeat == RepeatMode.All) 0 else null
            var pick = randomIndex(queueSize - 1)
            if (pick >= current) pick++
            return pick
        }
        return when {
            current + 1 < queueSize -> current + 1
            repeat == RepeatMode.All -> 0
            else -> null
        }
    }

    /** 上一首下标：顺序回退，队首时列表循环绕到队尾、否则停在队首。 */
    fun prevIndex(queueSize: Int, current: Int, repeat: RepeatMode): Int? {
        if (queueSize <= 0 || current !in 0 until queueSize) return null
        return when {
            current > 0 -> current - 1
            repeat == RepeatMode.All -> queueSize - 1
            else -> current
        }
    }

    /** 时长文案 m:ss；超过一小时 h:mm:ss；未知时长显示 --:--。 */
    fun formatDuration(ticks: Long?): String {
        if (ticks == null || ticks <= 0) return "--:--"
        val totalSeconds = ticks / 10_000_000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s)
        else "%d:%02d".format(m, s)
    }

    fun formatMs(ms: Long): String =
        if (ms <= 0) "0:00" else formatDuration(ms * 10_000)

    /** 曲目副标题：艺术家 · 专辑（缺哪项省哪项）。 */
    fun trackSubtitle(track: MediaItem): String =
        listOfNotNull(track.artistLabel, track.album?.ifBlank { null })
            .joinToString(" · ")

    /** 专辑/艺术家/歌单副标题：艺术家或曲目数等。 */
    fun collectionSubtitle(item: MediaItem): String = when (item.type) {
        "MusicAlbum" -> listOfNotNull(
            item.artistLabel,
            item.productionYear?.toString(),
            item.childCount?.takeIf { it > 0 }?.let { "$it 首" },
        ).joinToString(" · ")
        "Playlist" -> item.childCount?.takeIf { it > 0 }
            ?.let { "$it 首" } ?: ""
        else -> item.childCount?.takeIf { it > 0 }
            ?.let { "$it 张专辑" } ?: ""
    }

    /**
     * 当前歌词行下标：最后一个起始时间 <= 当前位置的行；
     * 无时间轴（全部 startTicks=0）时返回 -1，界面静态展示不滚动高亮。
     */
    fun currentLyricIndex(lines: List<LyricLine>, positionTicks: Long): Int {
        if (lines.isEmpty() || lines.all { it.startTicks <= 0L }) return -1
        var index = -1
        for ((i, line) in lines.withIndex()) {
            if (line.startTicks <= positionTicks) index = i else break
        }
        return index
    }
}
