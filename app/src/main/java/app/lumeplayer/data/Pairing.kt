package app.lumeplayer.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * TV 扫码配置：电视显示二维码 + 6 位码，手机扫码填服务器/改设置。
 * 内容在手机浏览器端加密（ECDH P-256 + HKDF 混入 6 位码派生
 * AES-256-GCM 密钥），同步后端只存密文、永不接触服务器密码
 * 明文；电视本机解密后经用户确认才登录添加（只存 token）
 * 或应用设置白名单。配对 5 分钟过期、一次性、6 位码错 5 次作废
 * （后端强制）。复用用户自设的配置同步后端（/api/pair），
 * 地址只存本机，App 不内置任何个人域名。
 */

/** 手机发来的配对内容（解密并校验后）。 */
sealed interface PairPayload {
    data class Server(
        val serverUrl: String,
        val userName: String,
        val password: String,
        val displayName: String?,
    ) : PairPayload

    /** 设置白名单：键 -> 值（String/Boolean），未知键已剔除。 */
    data class Settings(val values: Map<String, Any>) : PairPayload
}

object PairingLogic {
    /** 二维码内容：手机扫码打开填写页（pairId + TV 公钥）。 */
    fun qrContent(baseUrl: String, pairId: String,
                  tvPublicKeyB64Url: String): String =
        "$baseUrl/pair?pair=$pairId&pk=$tvPublicKeyB64Url"

    fun isValidCode(code: String): Boolean =
        code.length == 6 && code.all { it.isDigit() }

    /** 设置白名单：只接受这些键与合法取值，其余一律剔除。 */
    val SETTING_ENUMS: Map<String, Set<String>> = mapOf(
        "interfaceStyle" to setOf(
            "Original", "LightGlass", "TrueGlass", "LiquidGlass"),
        "themeMode" to setOf("System", "Light", "Dark"),
        "endBehavior" to setOf("Countdown", "Direct", "Stop"),
    )
    val SETTING_BOOLS: Set<String> = setOf(
        "autoPlayNext", "subtitleAutoAlign", "gesturesEnabled",
        "skipIntroOutro", "highContrast", "preferHardwareDecode",
        "externalPlayerFallback", "cleartextWarning",
    )
    val SETTING_INTS: Map<String, IntRange> = mapOf(
        "qualityWifiMbps" to 0..80,
        "qualityMobileMbps" to 0..80,
        "subtitleAlignThreshold" to 50..100,
        "bufferTier" to 0..2,
        "progressRetryCount" to 0..3,
    )

    fun sanitizeSettings(obj: JSONObject): Map<String, Any> {
        val out = mutableMapOf<String, Any>()
        for ((key, allowed) in SETTING_ENUMS) {
            val value = obj.optString(key)
            if (value in allowed) out[key] = value
        }
        for (key in SETTING_BOOLS) {
            if (obj.has(key) && obj.opt(key) is Boolean) {
                out[key] = obj.optBoolean(key)
            }
        }
        for ((key, range) in SETTING_INTS) {
            if (obj.has(key)) {
                val value = obj.optInt(key, Int.MIN_VALUE)
                if (value in range) out[key] = value
            }
        }
        return out
    }

    /** 解析解密后的配对 JSON；不合法返回 null（不应用任何东西）。 */
    fun parsePayload(plain: String): PairPayload? {
        val obj = runCatching { JSONObject(plain) }.getOrNull()
            ?: return null
        return when (obj.optString("type")) {
            "server" -> {
                val serverUrl = EmbyApi.normalizeServerUrl(
                    obj.optString("serverUrl"))
                val userName = obj.optString("userName").trim()
                if (obj.optString("serverUrl").isBlank() ||
                    userName.isBlank()) return null
                PairPayload.Server(
                    serverUrl = serverUrl,
                    userName = userName,
                    password = obj.optString("password"),
                    displayName = obj.optString("displayName")
                        .trim().ifBlank { null },
                )
            }
            "settings" -> {
                val settingsObj = obj.optJSONObject("settings")
                    ?: return null
                val values = sanitizeSettings(settingsObj)
                if (values.isEmpty()) null
                else PairPayload.Settings(values)
            }
            else -> null
        }
    }

    /** 设置键的中文名（电视确认弹窗逐项展示用）。 */
    fun settingLabel(key: String, value: Any): String {
        val name = when (key) {
            "interfaceStyle" -> "界面风格"
            "themeMode" -> "主题"
            "endBehavior" -> "播完行为"
            "autoPlayNext" -> "自动连播"
            "subtitleAutoAlign" -> "字幕自动对齐"
            "gesturesEnabled" -> "播放手势"
            "skipIntroOutro" -> "跳过片头片尾"
            "highContrast" -> "高对比模式"
            "preferHardwareDecode" -> "优先硬解"
            "externalPlayerFallback" -> "外部播放器兜底"
            "cleartextWarning" -> "明文连接警告"
            "qualityWifiMbps" -> "Wi-Fi 默认画质"
            "qualityMobileMbps" -> "移动数据默认画质"
            "subtitleAlignThreshold" -> "对齐匹配度阈值"
            "bufferTier" -> "缓冲/预读大小"
            "progressRetryCount" -> "进度上报重试"
            else -> key
        }
        val shown = when (value) {
            is Boolean -> if (value) "开" else "关"
            "Original" -> "原始界面"
            "LightGlass" -> "轻量玻璃"
            "TrueGlass" -> "真玻璃"
            "LiquidGlass" -> "液态玻璃"
            "System" -> "跟随系统"
            "Light" -> "亮色"
            "Dark" -> "暗色"
            "Countdown" -> "倒计时连播"
            "Direct" -> "直接连播"
            "Stop" -> "播完停止"
            else -> if (key.startsWith("quality")) {
                if (value == 0) "原画" else "$value Mbps"
            } else value.toString()
        }
        return "$name：$shown"
    }
}

/** 配对加密：与手机填写页 WebCrypto 同参数（见后端 README）。 */
object PairingCrypto {
    fun generateKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        return generator.generateKeyPair()
    }

    /** 公钥原始未压缩点（0x04||X||Y）Base64URL，与 WebCrypto raw 一致。 */
    fun exportPublicKey(keyPair: KeyPair): String {
        val point = (keyPair.public as java.security.interfaces.ECPublicKey).w
        val raw = byteArrayOf(0x04) +
            fixed32(point.affineX) + fixed32(point.affineY)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
    }

    private fun fixed32(value: BigInteger): ByteArray {
        val bytes = value.toByteArray()
        return when {
            bytes.size == 32 -> bytes
            bytes.size > 32 -> bytes.copyOfRange(bytes.size - 32, bytes.size)
            else -> ByteArray(32 - bytes.size) + bytes
        }
    }

    fun importPublicKey(b64Url: String): java.security.PublicKey {
        val raw = Base64.getUrlDecoder().decode(b64Url)
        require(raw.size == 65 && raw[0] == 0x04.toByte()) {
            "公钥格式不对" }
        val x = BigInteger(1, raw.copyOfRange(1, 33))
        val y = BigInteger(1, raw.copyOfRange(33, 65))
        val params = java.security.AlgorithmParameters.getInstance("EC")
        params.init(ECGenParameterSpec("secp256r1"))
        val ecSpec = params.getParameterSpec(
            java.security.spec.ECParameterSpec::class.java)
        return KeyFactory.getInstance("EC").generatePublic(
            ECPublicKeySpec(ECPoint(x, y), ecSpec))
    }

    /**
     * 解密手机提交的密文：ECDH 共享密钥经 HKDF
     * （salt=pairId，info="lumeplayer-pair:"+6位码）派生
     * AES-256-GCM 密钥。6 位码不对/密文被换都会解密失败。
     */
    fun decrypt(keyPair: KeyPair, pairId: String, code: String,
                phonePublicKeyB64Url: String, ivB64Url: String,
                ciphertextB64Url: String): String {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(keyPair.private)
        agreement.doPhase(importPublicKey(phonePublicKeyB64Url), true)
        val shared = agreement.generateSecret()
        val aesKey = SyncCrypto.hkdf(shared,
            pairId.toByteArray(Charsets.UTF_8),
            "lumeplayer-pair:$code", 32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"),
            GCMParameterSpec(128,
                Base64.getUrlDecoder().decode(ivB64Url)))
        val plain = cipher.doFinal(
            Base64.getUrlDecoder().decode(ciphertextB64Url))
        return String(plain, Charsets.UTF_8)
    }

    /** 加密（单测与自检用，参数与手机页一致）。 */
    fun encrypt(keyPair: KeyPair, pairId: String, code: String,
                tvPublicKeyB64Url: String, plain: String):
            Triple<String, String, String> {
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(keyPair.private)
        agreement.doPhase(importPublicKey(tvPublicKeyB64Url), true)
        val shared = agreement.generateSecret()
        val aesKey = SyncCrypto.hkdf(shared,
            pairId.toByteArray(Charsets.UTF_8),
            "lumeplayer-pair:$code", 32)
        val iv = SyncCrypto.randomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"),
            GCMParameterSpec(128, iv))
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return Triple(
            exportPublicKey(keyPair),
            encoder.encodeToString(iv),
            encoder.encodeToString(
                cipher.doFinal(plain.toByteArray(Charsets.UTF_8))),
        )
    }
}

/** 一次配对会话（电视端持有，tvSecret 只在本机内存）。 */
data class PairSession(
    val pairId: String,
    val code: String,
    val tvSecret: String,
    val expiresAtMs: Long,
    val qrContent: String,
)

sealed interface PairPollResult {
    data object Pending : PairPollResult
    data class Submitted(val payload: PairPayload) : PairPollResult
    data class Failed(val message: String) : PairPollResult
}

/** 配对接口客户端：走用户自设的同步服务地址（同配置同步）。 */
class PairingClient(private val baseUrl: String?) {
    private val keyPair = PairingCrypto.generateKeyPair()

    private fun request(method: String, path: String, body: JSONObject?,
                        secret: String? = null): Pair<Int, JSONObject> {
        var lastError: Exception? = null
        val base = SyncEndpointLogic.normalizeBase(baseUrl)
            ?: error("请先填写同步服务地址（你自己部署的同步后端地址，" +
                "如 ${SyncEndpointLogic.PLACEHOLDER}），再扫码配置")
        try {
            val builder = Request.Builder().url(base + path)
            if (secret != null) builder.header("X-Pair-Secret", secret)
            val json = "application/json".toMediaType()
            when (method) {
                "GET" -> builder.get()
                else -> builder.method(method,
                    (body?.toString() ?: "{}").toRequestBody(json))
            }
            // 后端冷启动/存储偶尔要十几秒，超时给足 30 秒，
            // 避免电视端误判失败反复重建配对
            val client = SharedHttp.externalClient.newBuilder()
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            return client.newCall(builder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                resp.code to (runCatching { JSONObject(text) }
                    .getOrElse { JSONObject() })
            }
        } catch (e: Exception) {
            lastError = e
        }
        throw IllegalStateException(
            "配对服务连不上，请检查网络后重试", lastError)
    }

    /** 创建配对：生成 TV 密钥对并向后端登记，返回二维码内容与 6 位码。 */
    fun create(): PairSession {
        val tvPublicKey = PairingCrypto.exportPublicKey(keyPair)
        val (code, resp) = request("POST", "/api/pair?action=create",
            JSONObject().put("tvPublicKey", tvPublicKey))
        check(code in 200..299) { "创建扫码配对失败（$code），请重试" }
        val pairId = resp.getString("pairId")
        return PairSession(
            pairId = pairId,
            code = resp.getString("code"),
            tvSecret = resp.getString("tvSecret"),
            expiresAtMs = resp.optLong("expiresAt",
                System.currentTimeMillis() + 5 * 60 * 1000),
            qrContent = PairingLogic.qrContent(
                SyncEndpointLogic.normalizeBase(baseUrl)!!,
                pairId, tvPublicKey),
        )
    }

    /** 轮询：手机已提交则解密校验并返回内容（密文后端已删除）。 */
    fun poll(session: PairSession): PairPollResult {
        val (code, resp) = try {
            request("GET",
                "/api/pair?action=poll&pairId=${session.pairId}",
                null, session.tvSecret)
        } catch (e: Exception) {
            return PairPollResult.Failed(e.message ?: "配对服务连不上")
        }
        return when {
            code == 410 -> PairPollResult.Failed(
                "二维码已过期，请重新打开扫码配置")
            code !in 200..299 -> PairPollResult.Failed(
                "配对状态查询失败（$code）")
            resp.optString("status") == "pending" -> PairPollResult.Pending
            else -> {
                val plain = runCatching {
                    PairingCrypto.decrypt(keyPair, session.pairId,
                        session.code, resp.getString("phonePublicKey"),
                        resp.getString("iv"), resp.getString("ciphertext"))
                }.getOrElse {
                    return PairPollResult.Failed(
                        "收到内容但解密失败，请重新扫码发送")
                }
                val payload = PairingLogic.parsePayload(plain)
                    ?: return PairPollResult.Failed(
                        "收到的内容不合法，已忽略，请重新发送")
                PairPollResult.Submitted(payload)
            }
        }
    }

    fun cancel(session: PairSession) {
        runCatching {
            request("POST", "/api/pair?action=cancel",
                JSONObject().put("pairId", session.pairId),
                session.tvSecret)
        }
    }
}
