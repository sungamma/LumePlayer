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

    /**
     * 多服务器模式（P1-8）：true=聚合（首页/搜索/媒体库跨服务器汇总），
     * false=单服务器（只看当前切换到的服务器）。默认聚合；
     * 只有一个服务器时两种模式表现一致。
     */
    var aggregateServers: Boolean
        get() = prefs.getBoolean(KEY_AGGREGATE_SERVERS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AGGREGATE_SERVERS, value).apply()
        }

    /** 播放方向模式（自动/横屏/竖屏），记住上次选择。 */
    var orientationMode: String
        get() = prefs.getString(KEY_ORIENTATION_MODE, "Auto") ?: "Auto"
        set(value) {
            prefs.edit().putString(KEY_ORIENTATION_MODE, value).apply()
        }

    var gesturesEnabled: Boolean
        get() = prefs.getBoolean(KEY_GESTURES, true)
        set(value) { prefs.edit().putBoolean(KEY_GESTURES, value).apply() }

    /**
     * 「动画增强」手动选择：null=从未选过，由 AnimationLogic 按设备
     * 性能给默认值（低性能设备默认关）；用户在设置里拨过开关后
     * 以手动选择为准并持久化。
     */
    var animationEnhancedChoice: Boolean?
        get() = if (prefs.contains(KEY_ANIMATION_ENHANCED)) {
            prefs.getBoolean(KEY_ANIMATION_ENHANCED, true)
        } else null
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_ANIMATION_ENHANCED).apply()
            } else {
                prefs.edit().putBoolean(KEY_ANIMATION_ENHANCED, value).apply()
            }
        }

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

    /** 字幕样式（字号/颜色/背景/位置），双内核共用，播放中改即时生效。 */
    var subtitleStyle: SubtitleStyle
        get() = SubtitleStyleLogic.normalize(SubtitleStyle(
            sizeIndex = prefs.getInt(KEY_SUB_SIZE, 1),
            colorIndex = prefs.getInt(KEY_SUB_COLOR, 0),
            backgroundIndex = prefs.getInt(KEY_SUB_BG, 1),
            positionIndex = prefs.getInt(KEY_SUB_POS, 0),
        ))
        set(value) {
            val s = SubtitleStyleLogic.normalize(value)
            prefs.edit()
                .putInt(KEY_SUB_SIZE, s.sizeIndex)
                .putInt(KEY_SUB_COLOR, s.colorIndex)
                .putInt(KEY_SUB_BG, s.backgroundIndex)
                .putInt(KEY_SUB_POS, s.positionIndex)
                .apply()
        }

    /** 字幕延迟（毫秒，正=晚出），记住上次调整。 */
    var subtitleDelayMs: Long
        get() = SubtitleStyleLogic.clampDelayMs(prefs.getLong(KEY_SUB_DELAY, 0))
        set(value) {
            prefs.edit().putLong(KEY_SUB_DELAY,
                SubtitleStyleLogic.clampDelayMs(value)).apply()
        }

    /** 整季记住的字幕选择（见 SubtitleChoiceLogic.memoryKey）。 */
    fun subtitleChoice(memoryKey: String): SubtitleChoice? =
        SubtitleChoiceLogic.decode(prefs.getString("sub_choice_$memoryKey", null))

    fun setSubtitleChoice(memoryKey: String, choice: SubtitleChoice) {
        prefs.edit().putString("sub_choice_$memoryKey",
            SubtitleChoiceLogic.encode(choice)).apply()
    }

    /** 按整部剧记住的音轨（语言/编码/声道/序号，跨季沿用）。 */
    fun seriesAudioChoice(seriesId: String?): AudioTrackPreference? {
        val key = PlaybackPreferenceLogic.seriesKey(seriesId) ?: return null
        return PlaybackPreferenceLogic.decodeAudio(
            prefs.getString("audio_choice_$key", null))
    }

    fun setSeriesAudioChoice(seriesId: String?,
                             choice: AudioTrackPreference) {
        val key = PlaybackPreferenceLogic.seriesKey(seriesId) ?: return
        prefs.edit().putString("audio_choice_$key",
            PlaybackPreferenceLogic.encodeAudio(choice)).apply()
    }

    /** 按整部剧记住的倍速；没记过返回 null，调用方回退全局倍速。 */
    fun seriesPlaybackSpeed(seriesId: String?): Float? {
        val key = PlaybackPreferenceLogic.seriesKey(seriesId) ?: return null
        val prefKey = "series_speed_$key"
        return if (prefs.contains(prefKey)) prefs.getFloat(prefKey, 1f)
        else null
    }

    fun setSeriesPlaybackSpeed(seriesId: String?, speed: Float) {
        val key = PlaybackPreferenceLogic.seriesKey(seriesId) ?: return
        prefs.edit().putFloat("series_speed_$key", speed).apply()
    }

    private companion object {
        const val PREFS = "player_settings"
        const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        const val KEY_GESTURES = "gestures_enabled"
        const val KEY_ANIMATION_ENHANCED = "animation_enhanced"
        const val KEY_ORIENTATION_MODE = "orientation_mode"
        const val KEY_AGGREGATE_SERVERS = "aggregate_servers"
        const val KEY_SPEED = "playback_speed"
        const val KEY_LONG_PRESS_SPEED = "long_press_speed"
        const val KEY_SKIP = "skip_intro_outro"
        const val KEY_MANUAL_INTRO = "manual_intro_sec"
        const val KEY_MANUAL_OUTRO = "manual_outro_sec"
        const val KEY_SUB_SIZE = "subtitle_size"
        const val KEY_SUB_COLOR = "subtitle_color"
        const val KEY_SUB_BG = "subtitle_background"
        const val KEY_SUB_POS = "subtitle_position"
        const val KEY_SUB_DELAY = "subtitle_delay_ms"
    }
}
