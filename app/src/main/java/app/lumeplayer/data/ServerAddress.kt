package app.lumeplayer.data

/**
 * 添加服务器地址解析（纯逻辑，可单测）：
 * - 地址可写全（https://域名:5443/emby），自动拆出协议/端口填回表单；
 * - 中文冒号「：」按英文冒号解析（TV 输入法常打出中文冒号）；
 * - 协议没选（自动）：域名优先 https，本地/IP 优先 http；
 *   手选 https/http 时先试选的，不通再自动试另一个；
 * - 端口留空：http 默认 8096，本地 https 默认 8920，
 *   域名 https 走标准 443（不写端口）；
 * - 登录成功后实际连通的完整地址落盘保存（ServerSession.serverUrl）。
 */
object ServerAddressLogic {
    const val CHOICE_AUTO = "auto"
    const val CHOICE_HTTPS = "https"
    const val CHOICE_HTTP = "http"
    const val DEFAULT_HTTP_PORT = 8096
    const val DEFAULT_LOCAL_HTTPS_PORT = 8920

    data class Parsed(
        val scheme: String?,
        val host: String,
        val port: Int?,
        val path: String,
    )

    fun parse(raw: String): Parsed {
        var text = raw.trim().replace('：', ':')
            .replace("／", "/")
        var scheme: String? = null
        val lower = text.lowercase()
        when {
            lower.startsWith("https://") -> {
                scheme = "https"; text = text.substring(8) }
            lower.startsWith("http://") -> {
                scheme = "http"; text = text.substring(7) }
        }
        text = text.trim().trimEnd('/')
        val slash = text.indexOf('/')
        val hostPort = if (slash >= 0) text.substring(0, slash) else text
        val path = if (slash >= 0) text.substring(slash).trimEnd('/')
            else ""
        var host = hostPort
        var port: Int? = null
        if (hostPort.startsWith("[")) {
            val close = hostPort.indexOf(']')
            if (close > 0) {
                host = hostPort.substring(0, close + 1)
                val rest = hostPort.substring(close + 1)
                if (rest.startsWith(":")) {
                    port = rest.substring(1).toIntOrNull()
                        ?.takeIf { it in 1..65535 }
                }
            }
        } else {
            val colon = hostPort.lastIndexOf(':')
            if (colon > 0) {
                val p = hostPort.substring(colon + 1).toIntOrNull()
                if (p != null && p in 1..65535) {
                    host = hostPort.substring(0, colon)
                    port = p
                }
            }
        }
        return Parsed(scheme, host.trim(), port, path)
    }

    /** 本地/IP 地址：私网/回环 IP、localhost、.local、无点主机名。 */
    fun isLocalHost(host: String): Boolean {
        val h = host.trim().trim('[', ']').lowercase()
        if (h.isBlank()) return false
        if (h == "localhost" || h.endsWith(".local") ||
            h.endsWith(".lan") || h.endsWith(".home")) return true
        if (h.contains(':')) return true // IPv6 字面量按本地处理
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() != null }) {
            val a = parts[0].toInt(); val b = parts[1].toInt()
            return a == 10 || a == 127 || a == 0 ||
                (a == 192 && b == 168) ||
                (a == 172 && b in 16..31) ||
                (a == 169 && b == 254) ||
                (a == 100 && b in 64..127)
        }
        return !h.contains('.')
    }

    /**
     * 登录候选地址（按尝试顺序）。choice=auto/https/http；
     * portText 为端口框内容（空=默认端口）。地址里写全了协议时
     * 尊重所写协议（自动模式下不回退到另一协议）。
     */
    fun candidates(raw: String, choice: String = CHOICE_AUTO,
                   portText: String = ""): List<String> {
        val parsed = parse(raw)
        if (parsed.host.isBlank()) return emptyList()
        val explicitPort = portText.trim().replace('：', ':')
            .toIntOrNull()?.takeIf { it in 1..65535 } ?: parsed.port
        val local = isLocalHost(parsed.host)
        val schemes = when {
            parsed.scheme != null && choice == CHOICE_AUTO ->
                listOf(parsed.scheme)
            choice == CHOICE_HTTPS -> listOf("https", "http")
            choice == CHOICE_HTTP -> listOf("http", "https")
            local -> listOf("http", "https")
            else -> listOf("https", "http")
        }
        return schemes.map { scheme ->
            val port = explicitPort ?: when {
                scheme == "http" -> DEFAULT_HTTP_PORT
                local -> DEFAULT_LOCAL_HTTPS_PORT
                else -> null // 域名 https 标准 443，不写端口
            }
            buildString {
                append(scheme).append("://").append(parsed.host)
                if (port != null) append(':').append(port)
                append(parsed.path)
            }
        }.distinct()
    }
}
