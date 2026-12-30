package app.lumeplayer.data

import android.content.Context

/**
 * 播放偏好（非敏感信息，普通 SharedPreferences 即可）：
 * 自动连播默认开，一集播完弹「下一集」卡片倒计时切集（跨季）；
 * 关闭后播完直接返回（播完即停）。
 */
class PlayerSettings(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var autoPlayNext: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, value).apply() }

    private companion object {
        const val PREFS = "player_settings"
        const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
    }
}
