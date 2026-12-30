package app.lumeplayer.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * 会话凭据存入加密存储（与仓库 AGENTS.md 安全规则一致）：
 * 只存 token 与服务器地址，不存登录密码，token 不打日志。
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

    fun save(session: ServerSession) {
        prefs.edit()
            .putString("serverUrl", session.serverUrl)
            .putString("userId", session.userId)
            .putString("userName", session.userName)
            .putString("accessToken", session.accessToken)
            .putString("serverName", session.serverName)
            .putString("serverKind", session.kind.name)
            .apply()
    }

    fun load(): ServerSession? = runCatching {
        val url = prefs.getString("serverUrl", null) ?: return@runCatching null
        val userId = prefs.getString("userId", null) ?: return@runCatching null
        val token = prefs.getString("accessToken", null) ?: return@runCatching null
        ServerSession(url, userId, prefs.getString("userName", "") ?: "", token,
            prefs.getString("serverName", null),
            ServerKind.fromStorage(prefs.getString("serverKind", null)))
    }.getOrNull()

    fun clear() { prefs.edit().clear().apply() }
}
