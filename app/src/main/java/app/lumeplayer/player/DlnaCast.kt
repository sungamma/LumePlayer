package app.lumeplayer.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.URL
import java.util.concurrent.TimeUnit

data class DlnaDevice(
    val name: String,
    val location: String,
    val avTransportControlUrl: String,
    val udn: String? = null,
)

data class CastState(
    val transportState: String, // PLAYING / PAUSED_PLAYBACK / STOPPED / TRANSITIONING
    val positionMs: Long,
    val durationMs: Long,
)

/**
 * DLNA 投屏最小实现（无第三方库）：SSDP 发现 MediaRenderer，
 * 解析设备描述 XML 找 AVTransport 控制地址，SOAP 调用
 * SetAVTransportURI / Play / Pause / Stop / Seek / GetPositionInfo。
 * 投屏传带 api_key 的直连 URL（多数电视不支持自定义请求头）。
 * 杜比片子投屏能否点亮取决于接收电视的解码能力。
 */
object DlnaCast {
    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
    private val XML = "text/xml; charset=\"utf-8\"".toMediaType()

    suspend fun discover(timeoutMs: Int = 4000): List<DlnaDevice> = withContext(Dispatchers.IO) {
        val locations = linkedSetOf<String>()
        val socket = MulticastSocket()
        socket.soTimeout = 800
        val search = ("M-SEARCH * HTTP/1.1\r\n" +
            "HOST: 239.255.255.250:1900\r\n" +
            "MAN: \"ssdp:discover\"\r\n" +
            "MX: 3\r\n" +
            "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n").toByteArray()
        val group = InetAddress.getByName("239.255.255.250")
        repeat(2) { socket.send(DatagramPacket(search, search.size, group, 1900)) }
        val buf = ByteArray(4096)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                val packet = DatagramPacket(buf, buf.size)
                socket.receive(packet)
                val text = String(packet.data, 0, packet.length)
                Regex("(?im)^LOCATION:\\s*(.+)$").find(text)?.groupValues?.get(1)
                    ?.trim()?.let { locations += it }
            } catch (_: Exception) { /* 超时继续等 */ }
        }
        socket.close()
        locations.mapNotNull { fetchDevice(it) }
    }

    private fun fetchDevice(location: String): DlnaDevice? = runCatching {
        val xml = http.newCall(Request.Builder().url(location).build()).execute()
            .use { it.body?.string().orEmpty() }
        val name = Regex("<friendlyName>([^<]+)</friendlyName>").find(xml)
            ?.groupValues?.get(1)?.trim() ?: "DLNA 设备"
        val udn = Regex("<UDN>([^<]+)</UDN>").find(xml)?.groupValues?.get(1)
        // 找 AVTransport 服务的 controlURL
        val serviceBlocks = Regex("(?s)<service>(.*?)</service>").findAll(xml)
        var control: String? = null
        for (block in serviceBlocks) {
            val body = block.groupValues[1]
            if (body.contains("AVTransport")) {
                control = Regex("<controlURL>([^<]+)</controlURL>").find(body)
                    ?.groupValues?.get(1)?.trim()
                break
            }
        }
        val controlUrl = control ?: return null
        DlnaDevice(name, location, resolve(location, controlUrl), udn)
    }.getOrNull()

    private fun resolve(base: String, ref: String): String =
        if (ref.startsWith("http")) ref else URL(URL(base), ref).toString()

    private suspend fun soap(device: DlnaDevice, action: String, args: String): String =
        withContext(Dispatchers.IO) {
            val body = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
<s:Body><u:$action xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">$args</u:$action></s:Body></s:Envelope>"""
            val req = Request.Builder().url(device.avTransportControlUrl)
                .header("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
                .post(body.toRequestBody(XML)).build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("投屏设备返回 ${resp.code}")
                text
            }
        }

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")

    suspend fun cast(device: DlnaDevice, url: String, title: String, mimeType: String = "video/x-matroska") {
        val metadata = """&lt;DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"&gt;&lt;item id="0" parentID="-1" restricted="1"&gt;&lt;dc:title&gt;${esc(title)}&lt;/dc:title&gt;&lt;upnp:class&gt;object.item.videoItem&lt;/upnp:class&gt;&lt;res protocolInfo="http-get:*:$mimeType:*"&gt;${esc(url)}&lt;/res&gt;&lt;/item&gt;&lt;/DIDL-Lite&gt;"""
        soap(device, "SetAVTransportURI",
            "<InstanceID>0</InstanceID><CurrentURI>${esc(url)}</CurrentURI>" +
            "<CurrentURIMetaData>$metadata</CurrentURIMetaData>")
        play(device)
    }

    suspend fun play(device: DlnaDevice) =
        soap(device, "Play", "<InstanceID>0</InstanceID><Speed>1</Speed>").let { }

    suspend fun pause(device: DlnaDevice) =
        soap(device, "Pause", "<InstanceID>0</InstanceID>").let { }

    suspend fun stop(device: DlnaDevice) =
        soap(device, "Stop", "<InstanceID>0</InstanceID>").let { }

    suspend fun seek(device: DlnaDevice, positionMs: Long) {
        val s = positionMs / 1000
        val target = "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
        soap(device, "Seek", "<InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>$target</Target>")
    }

    suspend fun state(device: DlnaDevice): CastState {
        val transport = soap(device, "GetTransportInfo", "<InstanceID>0</InstanceID>")
        val position = soap(device, "GetPositionInfo", "<InstanceID>0</InstanceID>")
        fun tag(xml: String, name: String): String =
            Regex("<$name>([^<]*)</$name>").find(xml)?.groupValues?.get(1)?.trim() ?: ""
        fun parseTime(t: String): Long {
            val parts = t.split(":").mapNotNull { it.toDoubleOrNull() }
            if (parts.size != 3) return 0
            return ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000).toLong()
        }
        return CastState(
            transportState = tag(transport, "CurrentTransportState").ifBlank { "UNKNOWN" },
            positionMs = parseTime(tag(position, "RelTime")),
            durationMs = parseTime(tag(position, "TrackDuration")),
        )
    }
}
