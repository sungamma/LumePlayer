package app.lumeplayer.ui

import kotlin.math.abs

/**
 * 播放手势与倍速的纯逻辑（无 Android 依赖，可单测）。
 *
 * 手机手势分工（TV 不启用，遥控器逻辑见 PlayerRemoteLogic）：
 * - 横向滑动：快进/快退，松手才真正 seek，滑动中显示目标时间预览；
 * - 左半屏上下滑：调屏幕亮度；右半屏上下滑：调媒体音量；
 * - 长按左半屏慢放、右半屏快放（倍率可在设置里选），松手恢复原倍速；
 * - 单击显隐控制栏（原有行为不变）。
 */
enum class GestureKind { None, Seek, Brightness, Volume }

object PlayerGestureLogic {

    /** 倍速档位：慢放 0.5 起到 3 倍，控制栏按钮依次循环。 */
    val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

    /** 长按快放可选倍率（设置里循环切换）。 */
    val LONG_PRESS_SPEEDS = listOf(1.5f, 2f, 2.5f, 3f)

    /** 长按左半屏固定慢放倍率。 */
    const val LONG_PRESS_SLOW_SPEED = 0.5f

    /** 判定滑动方向的最小位移（像素，由调用方按密度换算传入）。 */
    fun classify(totalDxPx: Float, totalDyPx: Float, startXPx: Float,
                 widthPx: Float, thresholdPx: Float): GestureKind {
        val adx = abs(totalDxPx)
        val ady = abs(totalDyPx)
        if (adx < thresholdPx && ady < thresholdPx) return GestureKind.None
        // 方向明显占优才定性，避免斜滑误判
        return if (adx >= ady * 1.2f) GestureKind.Seek
        else if (ady >= adx * 1.2f) {
            if (startXPx < widthPx / 2f) GestureKind.Brightness
            else GestureKind.Volume
        } else GestureKind.None
    }

    /**
     * 横滑 seek 目标位置（旧版固定灵敏度，保留兼容）：整屏约 2 分钟。
     */
    fun seekTargetMs(startPositionMs: Long, totalDxPx: Float, widthPx: Float,
                     durationMs: Long): Long {
        if (widthPx <= 0f || durationMs <= 0) return startPositionMs
        val fullSwipeMs = minOf(120_000L, durationMs / 2).coerceAtLeast(10_000L)
        val deltaMs = (totalDxPx / widthPx * fullSwipeMs).toLong()
        return (startPositionMs + deltaMs).coerceIn(0L, durationMs)
    }

    /**
     * 速度感应横滑 seek（增量式）：慢滑精细、快滑大跨度。
     * 基础灵敏度按片长缩放：整屏慢滑对应 片长/30（夹在 20~90 秒），
     * 长片一屏约 90 秒、短片约 20 秒；滑动速度越快增益越大
     * （0.3 屏/秒以下增益 1，2.5 屏/秒以上增益 8，中间平方曲线），
     * 快速一甩可达数分钟，慢拖则秒级精细定位。调用方逐事件累加。
     */
    fun seekDeltaMs(dxPx: Float, widthPx: Float, durationMs: Long,
                    velocityPxPerSec: Float): Long {
        if (widthPx <= 0f || durationMs <= 0 || dxPx == 0f) return 0L
        val baseFullSwipeMs = (durationMs / 30)
            .coerceIn(20_000L, 90_000L)
        val screensPerSec = abs(velocityPxPerSec) / widthPx
        val t = ((screensPerSec - 0.3f) / 2.2f).coerceIn(0f, 1f)
        val gain = 1f + 7f * t * t
        return (dxPx / widthPx * baseFullSwipeMs * gain).toLong()
    }

    /** 上下滑调节量：上滑增大、下滑减小，整屏高度对应满量程。 */
    fun adjustedFraction(startFraction: Float, totalDyPx: Float,
                         heightPx: Float): Float {
        if (heightPx <= 0f) return startFraction.coerceIn(0f, 1f)
        return (startFraction - totalDyPx / heightPx).coerceIn(0f, 1f)
    }

    /** 任意倍速归一到最近档位（读记忆值/设置值时防脏数据）。 */
    fun normalizeSpeed(speed: Float): Float =
        SPEEDS.minByOrNull { abs(it - speed) } ?: 1f

    fun normalizeLongPressSpeed(speed: Float): Float =
        LONG_PRESS_SPEEDS.minByOrNull { abs(it - speed) } ?: 2f

    /** 控制栏倍速按钮：依次循环下一档，末档回 0.5。 */
    fun nextSpeed(current: Float): Float {
        val index = SPEEDS.indexOf(normalizeSpeed(current))
        return SPEEDS[(index + 1) % SPEEDS.size]
    }

    /** 控制栏倍速 - 按钮：上一档，首档停在 0.5 不绕回。 */
    fun prevSpeed(current: Float): Float {
        val index = SPEEDS.indexOf(normalizeSpeed(current))
        return SPEEDS[(index - 1).coerceAtLeast(0)]
    }

    /** 控制栏倍速 + 按钮：下一档，末档停在 3 不绕回。 */
    fun speedUp(current: Float): Float {
        val index = SPEEDS.indexOf(normalizeSpeed(current))
        return SPEEDS[(index + 1).coerceAtMost(SPEEDS.lastIndex)]
    }

    fun nextLongPressSpeed(current: Float): Float {
        val index = LONG_PRESS_SPEEDS.indexOf(normalizeLongPressSpeed(current))
        return LONG_PRESS_SPEEDS[(index + 1) % LONG_PRESS_SPEEDS.size]
    }

    /** 长按倍率：左半屏慢放，右半屏用设置里的快放倍率。 */
    fun longPressSpeed(startXPx: Float, widthPx: Float,
                       configuredFastSpeed: Float): Float =
        if (startXPx < widthPx / 2f) LONG_PRESS_SLOW_SPEED
        else normalizeLongPressSpeed(configuredFastSpeed)

    /** 倍速显示：1x / 1.25x / 0.5x（去掉多余的 0）。 */
    fun formatSpeed(speed: Float): String {
        val text = if (speed == speed.toInt().toFloat()) speed.toInt().toString()
        else speed.toString().trimEnd('0').trimEnd('.')
        return "${text}x"
    }
}
