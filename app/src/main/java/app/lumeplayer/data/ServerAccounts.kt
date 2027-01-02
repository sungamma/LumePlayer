package app.lumeplayer.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一个已保存的服务器账号（P1-8 多服务器/多账号）：同一台服务器可存多个
 * 账号，不同服务器（Emby/Jellyfin 混合）也可并存，各自保留登录 token。
 * displayName 是用户给这个连接起的备注名，为空时用服务器名/地址显示。
 * 只存 token 不存密码，与单会话时代的安全规则一致。
 */
data class SavedServer(
    val session: ServerSession,
    val displayName: String? = null,
    /** 是否参与聚合：聚合模式只汇总勾选的服务器（可只选其中两三个）。 */
    val includeInAggregate: Boolean = true,
) {
    /** 唯一键：服务器地址（归一化）+ 用户 id；同服同账号重复登录视为同一个。 */
    val key: String get() = ServerAccountsLogic.keyFor(session)

    /** 列表主标题：备注名优先，其次服务器名，最后地址主机部分。 */
    val title: String
        get() = displayName?.takeIf { it.isNotBlank() }
            ?: session.serverName?.takeIf {
                it.isNotBlank() && !it.matches(Regex("[0-9a-fA-F-]{32,}"))
            }
            ?: ServerAccountsLogic.hostLabel(session.serverUrl)

    /** 列表副标题：类型 · 账号 · 地址，一眼分清 Emby/Jellyfin 与账号。 */
    val subtitle: String
        get() = listOf(session.kind.label, session.userName, session.serverUrl,
            if (ServerAccountsLogic.isPending(session)) "未登录（待连接）" else "")
            .filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * 多账号纯逻辑（可单测）：增删改、当前选择、旧单会话迁移、JSON 编解码。
 * 存储层（SessionStore）只负责把 encode 的结果放进加密存储。
 */
object ServerAccountsLogic {

    fun keyFor(session: ServerSession): String =
        session.serverUrl.trim().trimEnd('/').lowercase() + "|" + session.userId

    /** 地址主机部分作兜底标题：去掉协议与路径，保留 host:port。 */
    fun hostLabel(serverUrl: String): String =
        serverUrl.trim().removePrefix("http://").removePrefix("https://")
            .trimEnd('/').substringBefore('/').ifBlank { serverUrl }

    /**
     * 加入或更新一个账号：同键已存在时原地更新 token/服务器信息
     * （备注名保留，除非新登录带了备注名），顺序不变；新账号追加到末尾。
     */
    /** 待连接占位：扫码添加时暂时连不上先保存（无 userId/token）。 */
    fun isPending(session: ServerSession): Boolean =
        session.userId.isBlank() || session.accessToken.isBlank()

    private fun sameUrl(a: String, b: String): Boolean =
        a.trim().trimEnd('/').equals(b.trim().trimEnd('/'), ignoreCase = true)

    fun upsert(accountsIn: List<SavedServer>, session: ServerSession,
               displayName: String? = null): List<SavedServer> {
        // 待连接占位不覆盖同地址已登录账号（只更新备注名）；
        // 登录成功则清掉同地址的待连接占位，避免同一台服务器出现两条。
        if (isPending(session)) {
            val logged = accountsIn.indexOfFirst {
                !isPending(it.session) && sameUrl(it.session.serverUrl, session.serverUrl) }
            if (logged >= 0) {
                if (displayName.isNullOrBlank()) return accountsIn
                return accountsIn.mapIndexed { i, old ->
                    if (i == logged) old.copy(displayName = displayName) else old }
            }
        }
        val accounts = if (isPending(session)) accountsIn else
            accountsIn.filterNot {
                isPending(it.session) && sameUrl(it.session.serverUrl, session.serverUrl) }
        val key = keyFor(session)
        val index = accounts.indexOfFirst { it.key == key }
        return if (index >= 0) {
            accounts.mapIndexed { i, old ->
                if (i == index) SavedServer(session,
                    displayName?.takeIf { it.isNotBlank() } ?: old.displayName,
                    old.includeInAggregate)
                else old
            }
        } else {
            accounts + SavedServer(session,
                displayName?.takeIf { it.isNotBlank() })
        }
    }

    fun remove(accounts: List<SavedServer>, key: String): List<SavedServer> =
        accounts.filterNot { it.key == key }

    /** 聚合模式实际汇总的账号：只含勾选参与聚合的。 */
    fun aggregateAccounts(accounts: List<SavedServer>): List<SavedServer> =
        accounts.filter { it.includeInAggregate }

    /**
     * 勾选/取消某账号参与聚合。至少保留一个参与聚合：
     * 取消最后一个勾选时不生效（原样返回），避免聚合模式一片空白。
     */
    fun setIncludeInAggregate(accounts: List<SavedServer>, key: String,
                              include: Boolean): List<SavedServer> {
        if (!include && aggregateAccounts(accounts)
                .let { it.size == 1 && it.first().key == key }) {
            return accounts
        }
        return accounts.map {
            if (it.key == key) it.copy(includeInAggregate = include) else it
        }
    }

    /** 改备注名（编辑服务器）：空白备注名视为清除备注，回退服务器名显示。 */
    fun rename(accounts: List<SavedServer>, key: String,
               displayName: String?): List<SavedServer> =
        accounts.map {
            if (it.key == key) it.copy(
                displayName = displayName?.trim()?.ifBlank { null })
            else it
        }

    /**
     * 当前账号：优先 currentKey 指向的；指向的已被删/不存在时回退列表第一个；
     * 列表为空返回 null（回登录页）。
     */
    fun pickCurrent(accounts: List<SavedServer>,
                    currentKey: String?): SavedServer? =
        accounts.firstOrNull { it.key == currentKey } ?: accounts.firstOrNull()

    /**
     * 旧版单会话迁移：多账号列表为空且有旧会话时，把旧会话变成列表里
     * 唯一账号并设为当前，登录态不丢；已有列表时旧会话不再重复加入。
     * 返回 (列表, 当前键)。
     */
    fun migrateLegacy(accounts: List<SavedServer>, currentKey: String?,
                      legacy: ServerSession?): Pair<List<SavedServer>, String?> {
        if (accounts.isNotEmpty()) {
            return accounts to (pickCurrent(accounts, currentKey)?.key)
        }
        if (legacy == null) return emptyList<SavedServer>() to null
        val migrated = listOf(SavedServer(legacy))
        return migrated to migrated.first().key
    }

    fun encode(accounts: List<SavedServer>): String {
        val array = JSONArray()
        for (account in accounts) {
            val s = account.session
            array.put(JSONObject()
                .put("serverUrl", s.serverUrl)
                .put("userId", s.userId)
                .put("userName", s.userName)
                .put("accessToken", s.accessToken)
                .put("serverName", s.serverName ?: JSONObject.NULL)
                .put("serverKind", s.kind.name)
                .put("displayName", account.displayName ?: JSONObject.NULL)
                .put("includeInAggregate", account.includeInAggregate))
        }
        return array.toString()
    }

    /** 解码容错：坏数据/缺字段条目跳过，不让一份坏存储拖垮全部账号。 */
    fun decode(raw: String?): List<SavedServer> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull()
            ?: return emptyList()
        val result = mutableListOf<SavedServer>()
        val seen = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val url = obj.optString("serverUrl").takeIf { it.isNotBlank() }
                ?: continue
            // 待连接占位（扫码时连不上先保存）userId/token 为空，也要保留
            val userId = obj.optString("userId")
            val token = obj.optString("accessToken")
            val session = ServerSession(
                serverUrl = url,
                userId = userId,
                userName = obj.optString("userName"),
                accessToken = token,
                serverName = obj.optString("serverName")
                    .takeIf { it.isNotBlank() && it != "null" },
                kind = ServerKind.fromStorage(obj.optString("serverKind")),
            )
            val account = SavedServer(session,
                obj.optString("displayName")
                    .takeIf { it.isNotBlank() && it != "null" },
                // 旧版存储没有这个字段，默认参与聚合（兼容现有体验）
                obj.optBoolean("includeInAggregate", true))
            if (seen.add(account.key)) result += account
        }
        return result
    }
}

/**
 * 多服务器聚合纯逻辑（可单测）：首页/搜索把各服务器结果汇总展示。
 * 合并按服务器轮流交错（不让排在前面的服务器把整行占满），
 * 去重键带 serverKey——不同服务器上同 id 的条目是两部不同的片，都保留。
 */
object AggregateLogic {

    /** 交错合并多份条目列表并去重（serverKey|id），上限 limit。 */
    fun mergeItems(lists: List<List<MediaItem>>,
                   limit: Int = Int.MAX_VALUE): List<MediaItem> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<MediaItem>()
        var index = 0
        while (result.size < limit) {
            var addedThisRound = false
            for (list in lists) {
                val item = list.getOrNull(index) ?: continue
                addedThisRound = true
                if (item.id.isNotBlank() &&
                    seen.add(item.serverKey + "|" + item.id)) {
                    result += item
                    if (result.size >= limit) break
                }
            }
            if (!addedThisRound) break
            index++
        }
        return result
    }

    /** 交错合并多份人物列表并去重（serverKey|id），上限 limit。 */
    fun mergePeople(lists: List<List<Person>>,
                    limit: Int = SearchLogic.PEOPLE_LIMIT): List<Person> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<Person>()
        var index = 0
        while (result.size < limit) {
            var addedThisRound = false
            for (list in lists) {
                val person = list.getOrNull(index) ?: continue
                addedThisRound = true
                if (person.id.isNotBlank() && person.name.isNotBlank() &&
                    seen.add(person.serverKey + "|" + person.id)) {
                    result += person
                    if (result.size >= limit) break
                }
            }
            if (!addedThisRound) break
            index++
        }
        return result
    }

    /**
     * 聚合搜索结果：各服务器条目先交错合并，再按类型分组
     * （电影/电视剧/单集/视频顺序不变），人物交错合并排最后。
     */
    fun mergeSearchResults(perServer: List<SearchResults>): SearchResults {
        val items = mergeItems(perServer.map { group ->
            group.groups.flatMap { it.items }
        })
        val people = mergePeople(perServer.map { it.people })
        return SearchLogic.group(items, people)
    }

    /** 来源标识文案：只有一个服务器时不显示（单服务器体验不退化）。 */
    // accounts 传聚合实际汇总的账号列表（勾选子集），子集只有一台时不显示
    fun sourceLabel(serverKey: String, accounts: List<SavedServer>): String? {
        if (accounts.size <= 1 || serverKey.isBlank()) return null
        return accounts.firstOrNull { it.key == serverKey }?.title
    }

    /** 媒体库按服务器分组标题（聚合媒体库页用）。 */
    fun libraryGroupTitle(account: SavedServer): String =
        "${account.title}（${account.session.kind.label} · ${account.session.userName}）"
}
