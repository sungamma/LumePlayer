package app.lumeplayer.data

/**
 * 码率/转码质量纯逻辑（可单测）：原画直连或按码率上限让
 * 服务器转码。Wi-Fi 与移动数据分别默认（移动数据默认限
 * 10 Mbps 省流量，Wi-Fi 默认原画）；播放中可手动切换，
 * 切换从当前进度重新协商起播。源码率本就低于上限时仍直连，
 * 不无谓转码；源码率未知时按上限协商（服务器决定直连/转码
 * 以 PlaybackInfo 结果为准，这里保守走转码保证不超上限）。
 */
object QualityLogic {
    /** 可选档位 Mbps，0=原画。 */
    val TIERS_MBPS = listOf(0, 80, 40, 20, 10, 5, 2)

    fun normalizeMbps(mbps: Int): Int =
        if (mbps in TIERS_MBPS) mbps else 0

    fun label(mbps: Int): String =
        if (normalizeMbps(mbps) == 0) "原画" else "$mbps Mbps"

    /** 网络类型：Wi-Fi/有线走 Wi-Fi 默认，其余（移动数据等）走移动默认。 */
    enum class NetworkKind { Wifi, Mobile, Unknown }

    fun defaultMbps(kind: NetworkKind, wifiMbps: Int,
                    mobileMbps: Int): Int = when (kind) {
        NetworkKind.Wifi -> normalizeMbps(wifiMbps)
        NetworkKind.Mobile -> normalizeMbps(mobileMbps)
        // 网络类型判不出时保守用移动默认，避免误用原画吃流量
        NetworkKind.Unknown -> normalizeMbps(mobileMbps)
    }

    /**
     * 是否需要服务器转码：原画永不转；源码率已知且不超上限
     * 直连即可；源码率超上限或未知（无法保证不超）走转码。
     */
    fun needsTranscode(mbps: Int, sourceBitrateBps: Int?): Boolean {
        val tier = normalizeMbps(mbps)
        if (tier == 0) return false
        val source = sourceBitrateBps?.takeIf { it > 0 } ?: return true
        return source > tier * 1_000_000
    }

    /** PlaybackInfo 的 MaxStreamingBitrate（bps）；原画给极大值。 */
    fun maxStreamingBitrate(mbps: Int): Int {
        val tier = normalizeMbps(mbps)
        return if (tier == 0) Int.MAX_VALUE else tier * 1_000_000
    }

    /** 下一档（播放页点按循环用）：原画->80->...->2->原画。 */
    fun nextMbps(mbps: Int): Int {
        val index = TIERS_MBPS.indexOf(normalizeMbps(mbps))
        return TIERS_MBPS[(index + 1) % TIERS_MBPS.size]
    }
}

/** 自定义 UA/设备名纯逻辑：清洗控制字符与引号，限长。 */
object NetworkIdentityLogic {
    const val MAX_LENGTH = 80

    fun sanitize(raw: String): String = raw
        .filter { it.code >= 32 && it != '"' && it != '\\' }
        .trim().take(MAX_LENGTH)

    /** 是否明文 http 地址（明文警告判定）。 */
    fun isCleartext(serverUrl: String): Boolean {
        val url = EmbyApi.normalizeServerUrl(serverUrl)
        return url.startsWith("http://", ignoreCase = true)
    }
}

/** 当前网络类型判定（默认画质选择用）：Wi-Fi/有线、移动数据、未知。 */
object NetworkKindDetector {
    fun current(context: android.content.Context): QualityLogic.NetworkKind {
        val manager = context.getSystemService(
            android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
            ?: return QualityLogic.NetworkKind.Unknown
        val network = manager.activeNetwork
            ?: return QualityLogic.NetworkKind.Unknown
        val caps = manager.getNetworkCapabilities(network)
            ?: return QualityLogic.NetworkKind.Unknown
        return when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(
                    android.net.NetworkCapabilities.TRANSPORT_ETHERNET) ->
                QualityLogic.NetworkKind.Wifi
            caps.hasTransport(
                android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ->
                QualityLogic.NetworkKind.Mobile
            else -> QualityLogic.NetworkKind.Unknown
        }
    }

    /** 按当前网络与设置算本次播放默认画质档位。 */
    fun defaultQualityMbps(context: android.content.Context,
                           settings: PlayerSettings): Int =
        QualityLogic.defaultMbps(current(context),
            settings.qualityWifiMbps, settings.qualityMobileMbps)
}
