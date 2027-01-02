package app.lumeplayer.data

import android.content.Context
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * 一条线路的代理配置（更新线路与服务器线路各一份，分开设置）：
 * enabled 关=直连；type=HTTP/SOCKS；host 不带协议头，port 1-65535。
 */
data class ProxyConfig(
    val enabled: Boolean = false,
    val type: String = "HTTP",
    val host: String = "",
    val port: Int = 0,
)

/** 代理纯逻辑（可单测）：归一、校验、转 java.net.Proxy、mpv 地址。 */
object ProxyLogic {
    /** 主机名归一：去掉误粘的协议头/路径/端口尾巴与空白。 */
    fun normalizeHost(raw: String): String {
        var host = raw.trim()
        for (scheme in listOf("http://", "https://", "socks5://",
            "socks://")) {
            if (host.startsWith(scheme, ignoreCase = true)) {
                host = host.substring(scheme.length)
                break
            }
        }
        host = host.substringBefore('/').substringBefore('?').trim()
        // 误把 host:port 一起粘进主机框时只取主机（IPv6 带 [] 不动）
        if (!host.startsWith("[") && host.count { it == ':' } == 1) {
            host = host.substringBefore(':')
        }
        return host.removeSurrounding("[", "]")
    }

    fun normalize(config: ProxyConfig): ProxyConfig = config.copy(
        type = if (config.type.equals("SOCKS", ignoreCase = true))
            "SOCKS" else "HTTP",
        host = normalizeHost(config.host),
        port = config.port,
    )

    /** 校验：关代理永远合法；开代理要主机非空、端口 1-65535。 */
    fun validate(config: ProxyConfig): String? {
        if (!config.enabled) return null
        val c = normalize(config)
        if (c.host.isBlank()) return "请填写代理主机（IP 或域名）"
        if (c.host.any { it.isWhitespace() }) return "代理主机不能带空格"
        if (c.port !in 1..65535) return "代理端口要在 1-65535 之间"
        return null
    }

    fun isUsable(config: ProxyConfig): Boolean =
        config.enabled && validate(config) == null

    fun toJavaProxy(config: ProxyConfig): Proxy {
        if (!isUsable(config)) return Proxy.NO_PROXY
        val c = normalize(config)
        val type = if (c.type == "SOCKS") Proxy.Type.SOCKS
            else Proxy.Type.HTTP
        return Proxy(type, InetSocketAddress(c.host, c.port))
    }

    /**
     * mpv 的 http-proxy 只支持 HTTP 代理；SOCKS 时返回 null
     * （mpv 内核直连，DV/音乐/API 仍走 SOCKS），界面要明示。
     */
    fun mpvProxyUrl(config: ProxyConfig): String? {
        if (!isUsable(config)) return null
        val c = normalize(config)
        if (c.type != "HTTP") return null
        val host = if (c.host.contains(':')) "[${c.host}]" else c.host
        return "http://$host:${c.port}"
    }

    fun describe(config: ProxyConfig): String {
        if (!config.enabled) return "直连（不走代理）"
        val error = validate(config)
        if (error != null) return "代理配置不完整：$error"
        val c = normalize(config)
        return "${c.type} 代理 ${c.host}:${c.port}"
    }
}

/**
 * 动态代理选择器：每次建连时读当前配置，设置里改代理
 * 立即生效，不用重建 OkHttpClient/连接池、不用重启 App。
 */
private class DynamicProxySelector(
    private val config: () -> ProxyConfig,
) : ProxySelector() {
    override fun select(uri: URI?): List<Proxy> =
        listOf(ProxyLogic.toJavaProxy(config()))

    override fun connectFailed(uri: URI?, sa: SocketAddress?,
                               ioe: IOException?) = Unit
}

/**
 * 全局共享 OkHttpClient，两条线路分开走代理（wei 要求）：
 * - serverClient：Emby/Jellyfin API、DV/音乐播放流、离线下载、
 *   海报图片——走「服务器连接代理」；
 * - externalClient：检查/下载更新、配置同步、在线字幕——
 *   走「更新代理」。典型用法：更新走代理、Emby 直连。
 * 两条线路各有连接池；同线路内 API 与播放共用连接池，
 * 起播复用已建连接。代理配置由 PlayerSettings 持久化，
 * init/refresh 后动态选择器立即按新配置建连。
 * 注：系统 VPN 是整机级的，App 内无法按线路分开；
 * 这里分开的是 HTTP/SOCKS 代理。
 */
object SharedHttp {
    @Volatile var serverProxy: ProxyConfig = ProxyConfig()
        private set
    @Volatile var externalProxy: ProxyConfig = ProxyConfig()
        private set

    val serverClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .proxySelector(DynamicProxySelector { serverProxy })
        .build()

    val externalClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .proxySelector(DynamicProxySelector { externalProxy })
        .build()

    /** 旧名兼容：默认指服务器线路。 */
    val client: OkHttpClient get() = serverClient

    fun init(context: Context) = refresh(context)

    /** 从设置重读两条线路代理（启动与设置保存后调用）。 */
    fun refresh(context: Context) {
        val settings = PlayerSettings(context)
        serverProxy = ProxyLogic.normalize(settings.serverProxy)
        externalProxy = ProxyLogic.normalize(settings.updateProxy)
    }
}
