package app.lumeplayer.data

import android.content.Context

/**
 * 播放偏好（非敏感信息，普通 SharedPreferences 即可）：
 * 自动连播默认开，一集播完弹「下一集」卡片倒计时切集（跨季）；
 * 关闭后播完直接返回（播完即停）。
 * 播放手势（横滑 seek/左右滑亮度音量/长按倍速）默认开，可在设置关；
 * 倍速档位记住上次选择，下次打开播放器沿用；长按快放倍率可调。
 */
class PlayerSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var autoPlayNext: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, value).apply() }

    var gesturesEnabled: Boolean
        get() = prefs.getBoolean(KEY_GESTURES, true)
        set(value) { prefs.edit().putBoolean(KEY_GESTURES, value).apply() }

    /** 记住的倍速档位（原始值，读取方用 PlayerGestureLogic 归一）。 */
    var playbackSpeed: Float
        get() = prefs.getFloat(KEY_SPEED, 1f)
        set(value) { prefs.edit().putFloat(KEY_SPEED, value).apply() }

    /** 长按右半屏快放倍率。 */
    var longPressSpeed: Float
        get() = prefs.getFloat(KEY_LONG_PRESS_SPEED, 2f)
        set(value) { prefs.edit().putFloat(KEY_LONG_PRESS_SPEED, value).apply() }

    private companion object {
        const val PREFS = "player_settings"
        const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        const val KEY_GESTURES = "gestures_enabled"
        const val KEY_SPEED = "playback_speed"
        const val KEY_LONG_PRESS_SPEED = "long_press_speed"
    }
}
