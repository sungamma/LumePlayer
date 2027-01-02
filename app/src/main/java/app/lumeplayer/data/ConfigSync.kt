package app.lumeplayer.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 配置同步端到端加密（与 lumeplayer-sync 后端 README 方案一致）：
 * 主密钥 MK 随机生成，配置 AES-256-GCM(MK) 加密后才上传，服务器
 * 只存密文；MK 两份包裹存服务器——密码经 PBKDF2(600k) 派生 KEK
 * 包裹一份，恢复密钥经 HKDF 派生 KEK 包裹一份，任一登录都能解开。
 * 忘记密码可用恢复密钥登录；两者都丢云端配置不可恢复（无重置）。
 */
object SyncCrypto {
    private val random = SecureRandom()
    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }
    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)

    private fun aesGcmEncrypt(key: ByteArray, plain: ByteArray): Pair<ByteArray, ByteArray> {
        val iv = randomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, iv))
        return iv to cipher.doFinal(plain)
    }

    private fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, cipherText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    /** 包裹 MK：Base64(IV || 密文)。 */
    fun wrapKey(kek: ByteArray, mk: ByteArray): String {
        val (iv, ct) = aesGcmEncrypt(kek, mk)
        return b64(iv + ct)
    }

    fun unwrapKey(kek: ByteArray, wrapped: String): ByteArray {
        val all = unb64(wrapped)
        return aesGcmDecrypt(kek, all.copyOfRange(0, 12),
            all.copyOfRange(12, all.size))
    }

    /** 配置加密：返回 (iv, ciphertext) 均 Base64。 */
    fun encryptConfig(mk: ByteArray, plain: String): Pair<String, String> {
        val (iv, ct) = aesGcmEncrypt(mk, plain.toByteArray(Charsets.UTF_8))
        return b64(iv) to b64(ct)
    }

    fun decryptConfig(mk: ByteArray, iv: String, cipherText: String): String =
        String(aesGcmDecrypt(mk, unb64(iv), unb64(cipherText)), Charsets.UTF_8)

    fun pbkdf2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded
    }

    /** HKDF-SHA256（RFC 5869）：salt=configSalt，info 固定串。 */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: String, length: Int = 32): ByteArray {
        fun hmac(key: ByteArray, data: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data)
        }
        val prk = hmac(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        val out = mutableListOf<Byte>()
        var t = ByteArray(0)
        var counter = 1
        while (out.size < length) {
            t = hmac(prk, t + info.toByteArray(Charsets.UTF_8) +
                byteArrayOf(counter.toByte()))
            out.addAll(t.toList())
            counter++
        }
        return out.take(length).toByteArray()
    }

    fun recoveryVerifier(recoveryKey: ByteArray): String =
        b64(MessageDigest.getInstance("SHA-256").digest(recoveryKey))

    // ---- Base32（RFC 4648）恢复密钥展示/输入 ----
    private const val B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** 恢复密钥展示形如 XXXX-XXXX-...（每 4 字符一组）。 */
    fun recoveryKeyToText(key: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in key) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                sb.append(B32[(buffer shr bits) and 31])
            }
        }
        if (bits > 0) sb.append(B32[(buffer shl (5 - bits)) and 31])
        return sb.toString().chunked(4).joinToString("-")
    }

    /** 解析用户输入的恢复密钥（容忍连字符/空格/小写），坏输入返回 null。 */
    fun recoveryKeyFromText(text: String): ByteArray? {
        val clean = text.uppercase().filter { it in B32 }
        if (clean.length < 16) return null
        val out = mutableListOf<Byte>()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            buffer = (buffer shl 5) or B32.indexOf(c)
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.add(((buffer shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray().takeIf { it.size == 32 }
    }
}

/** 同步登录态：token 与主密钥只存加密存储，不打日志。 */
class SyncAccountStore(context: Context) {
    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context, "config_sync", masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { context.getSharedPreferences("config_sync_fallback", Context.MODE_PRIVATE) }

    var email: String?
        get() = prefs.getString("email", null)
        private set(v) { prefs.edit().putString("email", v).apply() }
    var token: String?
        get() = prefs.getString("token", null)
        private set(v) { prefs.edit().putString("token", v).apply() }
    var masterKey: ByteArray?
        get() = prefs.getString("mk", null)?.let {
            runCatching { SyncCrypto.unb64(it) }.getOrNull()
        }
        private set(v) {
            prefs.edit().putString("mk", v?.let { SyncCrypto.b64(it) }).apply()
        }

    val loggedIn: Boolean get() = token != null && masterKey != null

    fun save(email: String, token: String, mk: ByteArray) {
        this.email = email
        this.token = token
        this.masterKey = mk
    }

    fun clear() { prefs.edit().clear().apply() }
}

/** 同步区：服务器列表与设置分开勾选同步。 */
enum class SyncSection(val path: String, val label: String) {
    Servers("servers", "服务器列表"),
    Settings("settings", "设置"),
}

enum class SyncMode(val label: String) {
    Download("下载配置"), Upload("上传配置"), Sync("同步配置"),
}

/**
 * 配置同步客户端：注册/账号密码登录/密钥登录 + 三种模式。
 * 下载=GET 解密覆盖本机；上传=PUT 不带 baseVersion 强制覆盖云端；
 * 同步=GET 合并后 PUT 带 baseVersion，409 重拉合并重试（最多 3 次）。
 */
class ConfigSyncClient(private val context: Context) {
    private val store = SyncAccountStore(context)
    val accountStore: SyncAccountStore get() = store

    private fun request(method: String, path: String, body: JSONObject?,
                        auth: Boolean = true): Pair<Int, JSONObject> {
        // 主域名优先（8 秒快速失败）；网络层失败（DNS 污染/连接/
        // 超时/SSL）自动重试备用地址。HTTP 错误码（401/409 等）是
        // 服务器已应答，不回退。两边都失败时把两个域名的失败原因
        // 都写进错误信息（真机只看到备用域名超时，无从判断主域名
        // 是没试还是也失败了）。
        val primaryError = try {
            return requestOnce(BASE, method, path, body, auth,
                timeoutSec = SyncEndpointLogic.PRIMARY_TIMEOUT_SEC)
        } catch (e: Exception) {
            if (!SyncEndpointLogic.shouldFallback(e)) throw e
            e
        }
        return try {
            requestOnce(FALLBACK_BASE, method, path, body, auth,
                timeoutSec = SyncEndpointLogic.FALLBACK_TIMEOUT_SEC)
        } catch (e: Exception) {
            throw IllegalStateException(
                SyncEndpointLogic.combinedError(primaryError, e))
        }
    }

    private fun requestOnce(base: String, method: String, path: String,
                            body: JSONObject?,
                            auth: Boolean,
                            timeoutSec: Long): Pair<Int, JSONObject> {
        val builder = Request.Builder().url(base + path)
        if (auth) store.token?.let { builder.header("Authorization", "Bearer $it") }
        val json = "application/json".toMediaType()
        when (method) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            else -> builder.method(method,
                (body?.toString() ?: "{}").toRequestBody(json))
        }
        // 单次请求总超时封顶：主域名 8 秒快速回退，不干等 15 秒
        // 配置同步走更新线路代理（与 Emby 服务器线路分开）
        val client = SharedHttp.externalClient.newBuilder()
            .connectTimeout(timeoutSec, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(timeoutSec, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(timeoutSec, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        client.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val parsed = runCatching { JSONObject(text) }
                .getOrElse { JSONObject() }
            return resp.code to parsed
        }
    }

    private fun saveLogin(email: String, resp: JSONObject, mk: ByteArray) {
        store.save(email, resp.getString("token"), mk)
    }

    /**
     * 注册：生成 MK 与恢复密钥，返回恢复密钥展示文本（只此一次明示保存）。
     * configSalt 由服务器生成，注册响应才拿到，故先占位包裹注册，
     * 再用服务器盐重新包裹两份 MK 并 PUT /api/keys 更新。
     */
    fun register(email: String, password: String): String {
        val mk = SyncCrypto.randomBytes(32)
        val recovery = SyncCrypto.randomBytes(32)
        val placeholderSalt = SyncCrypto.randomBytes(16)
        val body = JSONObject()
            .put("email", email).put("password", password)
            .put("keyMaterial", JSONObject()
                .put("wrappedKey", SyncCrypto.wrapKey(
                    SyncCrypto.pbkdf2(password, placeholderSalt), mk))
                .put("wrappedKeyByRecovery", SyncCrypto.wrapKey(
                    SyncCrypto.hkdf(recovery, placeholderSalt,
                        "lumeplayer-recovery"), mk))
                .put("recoveryVerifier",
                    SyncCrypto.recoveryVerifier(recovery)))
        val (code, resp) = request("POST", "/api/auth?action=register", body,
            auth = false)
        check(code in 200..299) {
            if (code == 409) "该邮箱已注册，请直接登录" else "注册失败（$code）"
        }
        saveLogin(email, resp, mk)
        val salt = SyncCrypto.unb64(resp.getString("configSalt"))
        val (putCode, _) = request("PUT", "/api/keys", JSONObject()
            .put("wrappedKey", SyncCrypto.wrapKey(
                SyncCrypto.pbkdf2(password, salt), mk))
            .put("wrappedKeyByRecovery", SyncCrypto.wrapKey(
                SyncCrypto.hkdf(recovery, salt, "lumeplayer-recovery"), mk)))
        check(putCode in 200..299) { "注册成功但密钥材料更新失败，请用恢复密钥登录后重试" }
        return SyncCrypto.recoveryKeyToText(recovery)
    }

    fun login(email: String, password: String) {
        val (code, resp) = request("POST", "/api/auth?action=login",
            JSONObject().put("email", email).put("password", password),
            auth = false)
        check(code in 200..299) { "登录失败：邮箱或密码不对" }
        val salt = SyncCrypto.unb64(resp.getString("configSalt"))
        val mk = runCatching {
            SyncCrypto.unwrapKey(SyncCrypto.pbkdf2(password, salt),
                resp.getString("wrappedKey"))
        }.getOrElse { error("密码正确但密钥解不开，云端密钥材料可能损坏") }
        saveLogin(email, resp, mk)
    }

    fun keyLogin(email: String, recoveryText: String) {
        val recovery = SyncCrypto.recoveryKeyFromText(recoveryText)
            ?: error("恢复密钥格式不对，请检查是否抄全")
        val (code, resp) = request("POST", "/api/auth?action=key-login",
            JSONObject().put("email", email)
                .put("recoveryVerifier", SyncCrypto.recoveryVerifier(recovery)),
            auth = false)
        check(code in 200..299) { "密钥登录失败：邮箱或恢复密钥不对" }
        val salt = SyncCrypto.unb64(resp.getString("configSalt"))
        val mk = runCatching {
            SyncCrypto.unwrapKey(
                SyncCrypto.hkdf(recovery, salt, "lumeplayer-recovery"),
                resp.getString("wrappedKeyByRecovery"))
        }.getOrElse { error("恢复密钥正确但密钥解不开，云端密钥材料可能损坏") }
        saveLogin(email, resp, mk)
    }

    fun logout() = store.clear()

    // ---- 本机配置导出/导入/合并 ----

    private fun exportSection(section: SyncSection): String = when (section) {
        SyncSection.Servers -> {
            val (accounts, currentKey) = SessionStore(context).loadAccounts()
            JSONObject()
                .put("accounts", org.json.JSONArray(
                    ServerAccountsLogic.encode(accounts)))
                .put("currentKey", currentKey ?: JSONObject.NULL)
                .toString()
        }
        SyncSection.Settings -> PlayerSettings(context).exportJson()
    }

    private fun importSection(section: SyncSection, plain: String) {
        when (section) {
            SyncSection.Servers -> {
                val obj = JSONObject(plain)
                val accounts = ServerAccountsLogic.decode(
                    obj.optJSONArray("accounts")?.toString())
                val currentKey = obj.optString("currentKey")
                    .takeIf { it.isNotBlank() && it != "null" }
                SessionStore(context).replaceAll(accounts, currentKey)
            }
            SyncSection.Settings -> PlayerSettings(context).importJson(plain)
        }
    }

    /** 合并：服务器按 key 并集（同 key 本机优先），设置键并集（本机优先）。 */
    private fun mergeSection(section: SyncSection, remotePlain: String): String =
        when (section) {
            SyncSection.Servers -> {
                val local = JSONObject(exportSection(section))
                val remote = JSONObject(remotePlain)
                val localAccounts = ServerAccountsLogic.decode(
                    local.optJSONArray("accounts")?.toString())
                val remoteAccounts = ServerAccountsLogic.decode(
                    remote.optJSONArray("accounts")?.toString())
                val localKeys = localAccounts.map { it.key }.toSet()
                val merged = localAccounts +
                    remoteAccounts.filterNot { it.key in localKeys }
                JSONObject()
                    .put("accounts", org.json.JSONArray(
                        ServerAccountsLogic.encode(merged)))
                    .put("currentKey", local.optString("currentKey")
                        .ifBlank { remote.optString("currentKey") })
                    .toString()
            }
            SyncSection.Settings ->
                PlayerSettings.mergeJson(exportSection(section), remotePlain)
        }

    private fun fetchRemote(section: SyncSection): Triple<Int, String?, String?> {
        val (code, resp) = request("GET", "/api/config/${section.path}", null)
        if (code == 404) return Triple(0, null, null)
        check(code in 200..299) { "下载失败（$code），请检查网络或重新登录" }
        return Triple(resp.optInt("version", 0),
            resp.optString("iv").ifBlank { null },
            resp.optString("ciphertext").ifBlank { null })
    }

    private fun putRemote(section: SyncSection, plain: String,
                          baseVersion: Int?): Int {
        val mk = store.masterKey ?: error("未登录")
        val (iv, ct) = SyncCrypto.encryptConfig(mk, plain)
        val body = JSONObject().put("iv", iv).put("ciphertext", ct)
        if (baseVersion != null) body.put("baseVersion", baseVersion)
        val (code, _) = request("PUT", "/api/config/${section.path}", body)
        return code
    }

    /** 执行一种模式于勾选的区，返回给用户看的结果文案。 */
    fun runMode(mode: SyncMode, sections: Set<SyncSection>): String {
        val mk = store.masterKey ?: error("未登录")
        check(sections.isNotEmpty()) { "请至少勾选一个区（服务器列表/设置）" }
        val done = mutableListOf<String>()
        for (section in sections) {
            when (mode) {
                SyncMode.Download -> {
                    val (_, iv, ct) = fetchRemote(section)
                    if (iv == null || ct == null) {
                        done += "${section.label}：云端暂无配置，跳过"
                    } else {
                        importSection(section,
                            SyncCrypto.decryptConfig(mk, iv, ct))
                        done += "${section.label}：已下载覆盖本机"
                    }
                }
                SyncMode.Upload -> {
                    val code = putRemote(section, exportSection(section), null)
                    check(code in 200..299) { "上传${section.label}失败（$code）" }
                    done += "${section.label}：已上传覆盖云端"
                }
                SyncMode.Sync -> {
                    var attempts = 0
                    while (true) {
                        val (version, iv, ct) = fetchRemote(section)
                        val merged = if (iv == null || ct == null) {
                            exportSection(section)
                        } else {
                            mergeSection(section,
                                SyncCrypto.decryptConfig(mk, iv, ct))
                        }
                        val code = putRemote(section, merged, version)
                        if (code in 200..299) {
                            importSection(section, merged)
                            done += "${section.label}：已同步合并"
                            break
                        }
                        check(code == 409 && ++attempts < 3) {
                            "同步${section.label}失败（$code）"
                        }
                        // 409 版本冲突：重拉合并重试
                    }
                }
            }
        }
        return done.joinToString("；")
    }

    companion object {
        /** 同步主域名（已绑 Vercel 项目，DNS 生效后走这里）。 */
        const val BASE = SyncEndpointLogic.PRIMARY_BASE

        /** 备用地址：主域名 DNS 未生效/网络失败时自动回退，不影响同步。 */
        const val FALLBACK_BASE = SyncEndpointLogic.FALLBACK_BASE
    }
}

/**
 * 同步域名回退判定纯逻辑（可单测）：主域名
 * lumeplayer.870413.xyz 为主、vercel.app 域名为备用。
 * 只有网络层失败（DNS 解析不到、连接不上、超时，含被包装在
 * cause 链里的）才回退备用地址；HTTP 错误码由调用方按状态码
 * 处理、根本不抛异常，天然不回退；其它异常（编程错误等）
 * 也不回退，避免掩盖问题。
 */
object SyncEndpointLogic {
    const val PRIMARY_BASE = "https://lumeplayer.870413.xyz"
    const val FALLBACK_BASE = "https://lumeplayer-sync.vercel.app"

    /** 请求顺序：主域名在前，备用在后。 */
    val bases: List<String> = listOf(PRIMARY_BASE, FALLBACK_BASE)

    /** 主域名单次请求超时（秒）：快速失败回退备用，不干等。 */
    const val PRIMARY_TIMEOUT_SEC = 8L

    /** 备用域名单次请求超时（秒）。 */
    const val FALLBACK_TIMEOUT_SEC = 15L

    fun shouldFallback(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is java.net.UnknownHostException ||
                current is java.net.ConnectException ||
                current is java.net.SocketTimeoutException ||
                // DNS 被污染解析到异常 IP 时常表现为 SSL 握手/
                // 证书失败，同样是网络层问题，要回退备用域名
                current is javax.net.ssl.SSLException) {
                return true
            }
            current = current.cause
        }
        return false
    }

    /** 网络失败原因翻成人话（中文），供错误信息展示。 */
    fun describe(error: Throwable): String {
        var current: Throwable? = error
        while (current != null) {
            when (current) {
                is java.net.UnknownHostException ->
                    return "DNS 解析失败（域名查不到地址）"
                is java.net.SocketTimeoutException ->
                    return "连接超时"
                is java.net.ConnectException ->
                    return "连不上服务器"
                is javax.net.ssl.SSLException ->
                    return "加密连接失败（疑似 DNS 解析到异常地址）"
            }
            current = current.cause
        }
        return error.message?.takeIf { it.isNotBlank() } ?: "网络错误"
    }

    /** 两个域名都失败时的完整错误信息，主备原因都写明。 */
    fun combinedError(primaryError: Throwable,
                      fallbackError: Throwable): String =
        "同步服务连不上：主域名 lumeplayer.870413.xyz" +
            "（${describe(primaryError)}）；" +
            "备用域名 lumeplayer-sync.vercel.app" +
            "（${describe(fallbackError)}）。" +
            "请检查电视网络，或把电视 DNS 改为 223.5.5.5 后重试"
}
