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

    /** 跳过片头片尾按钮开关（默认开）。 */
    var skipIntroOutro: Boolean
        get() = prefs.getBoolean(KEY_SKIP, true)
        set(value) { prefs.edit().putBoolean(KEY_SKIP, value).apply() }

    /** 无服务器标记时的全局手动片头秒数（0=关，仅剧集）。 */
    var manualIntroSec: Int
        get() = prefs.getInt(KEY_MANUAL_INTRO, 0)
        set(value) { prefs.edit().putInt(KEY_MANUAL_INTRO, value).apply() }

    /** 无服务器标记时的全局手动片尾秒数（0=关，仅剧集）。 */
    var manualOutroSec: Int
        get() = prefs.getInt(KEY_MANUAL_OUTRO, 0)
        set(value) { prefs.edit().putInt(KEY_MANUAL_OUTRO, value).apply() }

    /** 按季手动秒数：播放页「记片头/记片尾」按当前进度保存，同季各集共用。 */
    fun seasonIntroSec(seriesId: String?, season: Int?): Int =
        prefs.getInt(seasonKey("intro", seriesId, season), 0)

    fun seasonOutroSec(seriesId: String?, season: Int?): Int =
        prefs.getInt(seasonKey("outro", seriesId, season), 0)

    fun setSeasonIntroSec(seriesId: String?, season: Int?, sec: Int) {
        prefs.edit().putInt(seasonKey("intro", seriesId, season),
            sec.coerceIn(0, 3600)).apply()
    }

    fun setSeasonOutroSec(seriesId: String?, season: Int?, sec: Int) {
        prefs.edit().putInt(seasonKey("outro", seriesId, season),
            sec.coerceIn(0, 3600)).apply()
    }

    private fun seasonKey(kind: String, seriesId: String?, season: Int?): String =
        "skip_${kind}_${seriesId.orEmpty()}_${season ?: -1}"

    private companion object {
        const val PREFS = "player_settings"
        const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        const val KEY_GESTURES = "gestures_enabled"
        const val KEY_SPEED = "playback_speed"
        const val KEY_LONG_PRESS_SPEED = "long_press_speed"
        const val KEY_SKIP = "skip_intro_outro"
        const val KEY_MANUAL_INTRO = "manual_intro_sec"
        const val KEY_MANUAL_OUTRO = "manual_outro_sec"
    }
}
