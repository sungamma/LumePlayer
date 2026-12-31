package app.lumeplayer.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

/**
 * 海报占位纯逻辑（A10，参照 Litefin 等客户端的 BlurHash 占位思路
 * 自行实现，不引入第三方库）：
 * - 服务器（Jellyfin 的 ImageBlurHashes，Emby 若返回同字段也认）
 *   给每张图一串 BlurHash，本地按公开算法解码成一小块模糊图，
 *   海报没载入时先垫这块与原图同色调的模糊图，快速滚动不闪白块；
 * - 服务器没给 BlurHash 时，按条目种子生成确定性的主色渐变占位
 *   （同一种子永远同色，滚动回收不跳色），同样不闪白；
 * - 解码只算 24x24 小图、结果在界面层缓存，低端盒子开销可忽略。
 */
object BlurHashLogic {

    /** 占位小图边长：模糊图拉满海报框即可，算大纯浪费。 */
    const val DECODE_SIZE = 24

    private const val BASE83 =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz" +
            "#\$%*+,-.:;=?@[]^_{|}~"

    /** BlurHash 是否结构合法（长度与分量数对得上、字符都在表内）。 */
    fun isValid(hash: String?): Boolean {
        if (hash.isNullOrBlank() || hash.length < 6) return false
        if (hash.any { it !in BASE83 }) return false
        val sizeFlag = decode83(hash[0])
        val numX = sizeFlag % 9 + 1
        val numY = sizeFlag / 9 + 1
        return hash.length == 4 + 2 * numX * numY
    }

    /**
     * 解码为 width*height 个 ARGB 像素（行优先）；非法串返回 null，
     * 调用方回退渐变占位。punch 为对比度系数，服务器图用默认 1。
     */
    fun decode(hash: String?, width: Int = DECODE_SIZE,
               height: Int = DECODE_SIZE, punch: Float = 1f): IntArray? {
        if (!isValid(hash) || width <= 0 || height <= 0) return null
        val text = hash!!
        val sizeFlag = decode83(text[0])
        val numX = sizeFlag % 9 + 1
        val numY = sizeFlag / 9 + 1
        val maxAc = (decode83(text[1]) + 1) / 166f * punch
        // 分量表：[0] 是直流（平均色），其余是交流（色块变化）
        val components = Array(numX * numY) { FloatArray(3) }
        val dcValue = decode83(text.substring(2, 6))
        components[0][0] = srgbToLinear(dcValue shr 16)
        components[0][1] = srgbToLinear(dcValue shr 8 and 255)
        components[0][2] = srgbToLinear(dcValue and 255)
        for (i in 1 until components.size) {
            val value = decode83(text.substring(4 + i * 2, 6 + i * 2))
            components[i][0] = signPow((value / (19 * 19) - 9) / 9f) * maxAc
            components[i][1] = signPow((value / 19 % 19 - 9) / 9f) * maxAc
            components[i][2] = signPow((value % 19 - 9) / 9f) * maxAc
        }
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0f; var g = 0f; var b = 0f
                for (j in 0 until numY) {
                    val basisY = cos(PI * y * j / height)
                    for (i in 0 until numX) {
                        val basis = (cos(PI * x * i / width) * basisY)
                            .toFloat()
                        val component = components[j * numX + i]
                        r += component[0] * basis
                        g += component[1] * basis
                        b += component[2] * basis
                    }
                }
                pixels[y * width + x] = (0xFF shl 24) or
                    (linearToSrgb(r) shl 16) or
                    (linearToSrgb(g) shl 8) or linearToSrgb(b)
            }
        }
        return pixels
    }

    /**
     * 无 BlurHash 时的渐变占位两色（ARGB）：种子哈希定色相，
     * 饱和/明度压在暗色界面不刺眼的范围；同一种子永远同色。
     */
    fun placeholderColors(seed: String): Pair<Int, Int> {
        var hash = -375076303 // FNV-1a 偏移基（32 位）
        for (ch in seed) {
            hash = hash xor ch.code
            hash *= 16777619
        }
        val hue = ((hash ushr 8) % 360).toFloat()
        return hslToArgb(hue, 0.32f, 0.30f) to
            hslToArgb((hue + 36f) % 360f, 0.38f, 0.17f)
    }

    private fun decode83(text: String): Int =
        text.fold(0) { acc, ch -> acc * 83 + decode83(ch) }

    private fun decode83(ch: Char): Int = BASE83.indexOf(ch)

    private fun signPow(value: Float): Float =
        if (value < 0) -((-value).pow(2f)) else value.pow(2f)

    private fun srgbToLinear(value: Int): Float {
        val v = value / 255f
        return if (v <= 0.04045f) v / 12.92f
        else ((v + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun linearToSrgb(value: Float): Int {
        val v = value.coerceIn(0f, 1f)
        val srgb = if (v <= 0.0031308f) v * 12.92f
        else 1.055f * v.pow(1f / 2.4f) - 0.055f
        return (srgb * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    private fun hslToArgb(hue: Float, saturation: Float,
                          lightness: Float): Int {
        val c = (1f - kotlin.math.abs(2f * lightness - 1f)) * saturation
        val x = c * (1f - kotlin.math.abs((hue / 60f) % 2f - 1f))
        val m = lightness - c / 2f
        val (r, g, b) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return (0xFF shl 24) or
            (((r + m) * 255f).toInt() shl 16) or
            (((g + m) * 255f).toInt() shl 8) or
            ((b + m) * 255f).toInt()
    }
}
