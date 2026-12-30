package app.lumeplayer.data

import android.content.Context

/**
 * 搜索历史本地持久化（非敏感信息，普通 SharedPreferences 即可）：
 * 只存搜索词本身，不存服务器地址/账号；增删去重上限走
 * [SearchHistoryLogic] 纯逻辑，这里只负责读写。
 */
class SearchHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): List<String> = SearchHistoryLogic.decode(prefs.getString(KEY_TERMS, null))

    /** 记录一次搜索，返回更新后的历史（最新在前）。 */
    fun add(term: String): List<String> {
        val updated = SearchHistoryLogic.add(load(), term)
        save(updated)
        return updated
    }

    /** 删除一条历史，返回更新后的历史。 */
    fun remove(term: String): List<String> {
        val updated = SearchHistoryLogic.remove(load(), term)
        save(updated)
        return updated
    }

    fun clear() {
        prefs.edit().remove(KEY_TERMS).apply()
    }

    private fun save(history: List<String>) {
        prefs.edit().putString(KEY_TERMS, SearchHistoryLogic.encode(history)).apply()
    }

    private companion object {
        const val PREFS = "search_history"
        const val KEY_TERMS = "terms"
    }
}
