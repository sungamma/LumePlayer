package app.lumeplayer.data

/**
 * 隐藏媒体库 + 启动恢复上次位置纯逻辑（参照 Yamby 思路）：
 * 隐藏的库在首页媒体库行/各库最新行、媒体库页、音乐页都不出现，
 * 在媒体库页底部「已隐藏」区可恢复；启动恢复上次页签或上次媒体库。
 */
object LibraryVisibilityLogic {
    fun keyFor(serverKey: String, libraryId: String): String =
        "$serverKey|$libraryId"

    fun keyFor(library: LibraryView): String =
        keyFor(library.serverKey, library.id)

    fun decodeHidden(raw: String?): List<String> =
        raw?.lines()?.map { it.trim() }?.filter { it.isNotBlank() }
            ?.distinct() ?: emptyList()

    fun encodeHidden(keys: List<String>): String =
        keys.distinct().joinToString("\n")

    fun hide(keys: List<String>, key: String): List<String> =
        (keys.filter { it != key } + key)

    fun unhide(keys: List<String>, key: String): List<String> =
        keys.filter { it != key }

    fun visibleLibraries(libraries: List<LibraryView>,
                         hiddenKeys: List<String>): List<LibraryView> {
        if (hiddenKeys.isEmpty()) return libraries
        val hidden = hiddenKeys.toSet()
        return libraries.filter { keyFor(it) !in hidden }
    }

    fun hiddenLibraries(libraries: List<LibraryView>,
                        hiddenKeys: List<String>): List<LibraryView> {
        val hidden = hiddenKeys.toSet()
        return libraries.filter { keyFor(it) in hidden }
    }

    // ---- 上次位置：页签，或页签+媒体库（足够重建 LibraryView）----
    val TABS = listOf("Home", "Libraries", "Search", "History",
        "Music", "Downloads", "Settings")

    data class LastPosition(val tab: String, val library: LibraryView?)

    private fun escape(raw: String): String = raw
        .replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescape(raw: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    't' -> out.append('\t')
                    'n' -> out.append('\n')
                    '\\' -> out.append('\\')
                    else -> { out.append(raw[i]); out.append(raw[i + 1]) }
                }
                i += 2
            } else {
                out.append(raw[i]); i++
            }
        }
        return out.toString()
    }

    fun encodeLastPosition(tab: String, library: LibraryView?): String {
        val safeTab = if (tab in TABS) tab else "Home"
        if (library == null) return safeTab
        return listOf(safeTab, escape(library.serverKey),
            escape(library.id), escape(library.name),
            escape(library.collectionType ?: "")).joinToString("\t")
    }

    fun decodeLastPosition(raw: String?): LastPosition? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("\t")
        val tab = parts[0].takeIf { it in TABS } ?: return null
        if (parts.size < 5) return LastPosition(tab, null)
        val library = LibraryView(
            id = unescape(parts[2]),
            name = unescape(parts[3]),
            collectionType = unescape(parts[4]).ifBlank { null },
            serverKey = unescape(parts[1]),
        )
        if (library.id.isBlank()) return LastPosition(tab, null)
        return LastPosition(tab, library)
    }
}
