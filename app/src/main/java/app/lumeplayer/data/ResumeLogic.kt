package app.lumeplayer.data

/**
 * 继续观看移除纯逻辑（参照 Plex/Netflix 长按移除思路）：
 * 服务器清进度优先（Emby HideFromResume + 位置清零，Jellyfin
 * 清位置）；服务器不支持/失败时本机隐藏兜底，首页立即消失且
 * 重启不回来。单集按整剧隐藏（否则下一集又顶上「接下来」），
 * 用户之后主动点播该剧/该片时自动解除隐藏。
 */
object ResumeLogic {
    const val MAX_HIDDEN = 200

    /** 隐藏键：单集用剧 id，电影/视频用自身 id，带服务器区分。 */
    fun keyFor(serverKey: String, itemId: String,
               seriesId: String?): String =
        serverKey + "|" + (seriesId?.ifBlank { null } ?: itemId)

    fun keyFor(item: MediaItem): String =
        keyFor(item.serverKey, item.id, item.seriesId)

    /** 存储格式：一行一个键，解析容错去重保序。 */
    fun decode(raw: String?): List<String> =
        raw?.lines()?.map { it.trim() }?.filter { it.isNotBlank() }
            ?.distinct() ?: emptyList()

    fun encode(keys: List<String>): String =
        keys.distinct().takeLast(MAX_HIDDEN).joinToString("\n")

    fun addHidden(keys: List<String>, key: String): List<String> =
        (keys.filter { it != key } + key).takeLast(MAX_HIDDEN)

    fun removeHidden(keys: List<String>, key: String): List<String> =
        keys.filter { it != key }

    /** 过滤继续观看/接下来列表里被隐藏的条目。 */
    fun filterVisible(items: List<MediaItem>,
                      hiddenKeys: List<String>): List<MediaItem> {
        if (hiddenKeys.isEmpty()) return items
        val hidden = hiddenKeys.toSet()
        return items.filter { keyFor(it) !in hidden }
    }

    /** 从首页板块移除某条目（继续观看+接下来同条目一并去掉）。 */
    fun removeFromSections(sections: List<HomeSection>,
                           item: MediaItem): List<HomeSection> =
        sections.map { section ->
            if (section.key == "resume" || section.key == "nextup") {
                section.copy(items = section.items.filterNot {
                    it.serverKey == item.serverKey && it.id == item.id
                })
            } else section
        }.filter { it.items.isNotEmpty() }
}
