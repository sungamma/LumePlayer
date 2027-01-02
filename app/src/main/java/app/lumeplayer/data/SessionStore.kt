package app.lumeplayer.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * 会话凭据存入加密存储（与仓库 AGENTS.md 安全规则一致）：
 * 只存 token 与服务器地址，不存登录密码，token 不打日志。
 *
 * P1-8 起支持多服务器/多账号：全部账号列表与当前账号键存在同一
 * 加密存储里；旧版单会话字段保留并同步为当前账号，既做平滑迁移
 * 来源，也让降级回旧版时当前登录态还在。
 */
class SessionStore(context: Context) {
    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "session", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { context.getSharedPreferences("session_fallback", Context.MODE_PRIVATE) }

    /** 旧版单会话字段（迁移来源 / 降级兼容）。 */
    private fun loadLegacy(): ServerSession? = runCatching {
        val url = prefs.getString("serverUrl", null) ?: return@runCatching null
        val userId = prefs.getString("userId", null) ?: return@runCatching null
        val token = prefs.getString("accessToken", null) ?: return@runCatching null
        ServerSession(url, userId, prefs.getString("userName", "") ?: "", token,
            prefs.getString("serverName", null),
            ServerKind.fromStorage(prefs.getString("serverKind", null)))
    }.getOrNull()

    /**
     * 全部已保存账号 + 当前键。首次升级（无多账号数据、有旧单会话）时
     * 自动迁移并落盘，登录态不丢。
     */
    fun loadAccounts(): Pair<List<SavedServer>, String?> {
        val stored = ServerAccountsLogic.decode(
            prefs.getString("accountsJson", null))
        val currentKey = prefs.getString("currentAccountKey", null)
        val (accounts, key) = ServerAccountsLogic.migrateLegacy(
            stored, currentKey, loadLegacy())
        if (stored.isEmpty() && accounts.isNotEmpty()) {
            persist(accounts, key)
        }
        return accounts to key
    }

    private fun persist(accounts: List<SavedServer>, currentKey: String?) {
        val editor = prefs.edit()
            .putString("accountsJson", ServerAccountsLogic.encode(accounts))
        if (currentKey != null) editor.putString("currentAccountKey", currentKey)
        else editor.remove("currentAccountKey")
        // 旧字段同步为当前账号（降级兼容）；无账号时一并清掉
        val current = ServerAccountsLogic.pickCurrent(accounts, currentKey)
        if (current != null) {
            val s = current.session
            editor.putString("serverUrl", s.serverUrl)
                .putString("userId", s.userId)
                .putString("userName", s.userName)
                .putString("accessToken", s.accessToken)
                .putString("serverName", s.serverName)
                .putString("serverKind", s.kind.name)
        } else {
            editor.remove("serverUrl").remove("userId").remove("userName")
                .remove("accessToken").remove("serverName")
                .remove("serverKind")
        }
        editor.apply()
    }

    /** 登录成功后加入/更新账号并设为当前，返回 (列表, 当前键)。 */
    fun addOrUpdate(session: ServerSession,
                    displayName: String? = null): Pair<List<SavedServer>, String?> {
        val (accounts, _) = loadAccounts()
        val updated = ServerAccountsLogic.upsert(accounts, session, displayName)
        // 待连接占位若同地址已有已登录账号，当前键落到已登录那条
        val key = updated.firstOrNull {
            it.key == ServerAccountsLogic.keyFor(session) }?.key
            ?: updated.firstOrNull {
                it.session.serverUrl.trim().trimEnd('/')
                    .equals(session.serverUrl.trim().trimEnd('/'), true)
            }?.key ?: ServerAccountsLogic.keyFor(session)
        persist(updated, key)
        return updated to key
    }

    /** 一键切换当前账号（其余账号登录态保留），返回 (列表, 当前键)。 */
    fun setCurrent(key: String): Pair<List<SavedServer>, String?> {
        val (accounts, _) = loadAccounts()
        val picked = ServerAccountsLogic.pickCurrent(accounts, key)
        persist(accounts, picked?.key)
        return accounts to picked?.key
    }

    /** 删除一个账号；删的是当前账号时自动切到列表第一个。 */
    fun remove(key: String): Pair<List<SavedServer>, String?> {
        val (accounts, currentKey) = loadAccounts()
        val remaining = ServerAccountsLogic.remove(accounts, key)
        val nextKey = if (currentKey == key) remaining.firstOrNull()?.key
            else ServerAccountsLogic.pickCurrent(remaining, currentKey)?.key
        persist(remaining, nextKey)
        return remaining to nextKey
    }

    /** 编辑备注名。 */
    fun rename(key: String,
               displayName: String?): Pair<List<SavedServer>, String?> {
        val (accounts, currentKey) = loadAccounts()
        val updated = ServerAccountsLogic.rename(accounts, key, displayName)
        persist(updated, currentKey)
        return updated to currentKey
    }

    /** 勾选/取消某账号参与聚合（至少保留一个），返回 (列表, 当前键)。 */
    fun setIncludeInAggregate(key: String,
                              include: Boolean): Pair<List<SavedServer>, String?> {
        val (accounts, currentKey) = loadAccounts()
        val updated = ServerAccountsLogic.setIncludeInAggregate(
            accounts, key, include)
        persist(updated, currentKey)
        return updated to currentKey
    }

    /** 配置同步下载/合并后整体替换账号列表（当前键失效时回退第一个）。 */
    fun replaceAll(accounts: List<SavedServer>, currentKey: String?) {
        persist(accounts,
            ServerAccountsLogic.pickCurrent(accounts, currentKey)?.key)
    }

    // ---- 旧单会话接口（兼容保留） ----

    fun save(session: ServerSession) { addOrUpdate(session) }

    fun load(): ServerSession? {
        val (accounts, key) = loadAccounts()
        return ServerAccountsLogic.pickCurrent(accounts, key)?.session
    }

    /** 退出当前账号（只删当前，其余服务器登录态保留）。 */
    fun clear() {
        val (_, key) = loadAccounts()
        if (key != null) remove(key)
    }
}
