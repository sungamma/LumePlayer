package app.lumeplayer.data

import android.content.Context
import org.json.JSONObject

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

    /** 主题模式：System=跟随系统，Light=亮色，Dark=暗色。
     *  旧值 Dynamic/Brand 由 ThemeMode.fromStorage 迁移。 */
    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, "System") ?: "System"
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value).apply()
        }

    /** 动态取色开关（Material You，Android 12+ 跟随壁纸色；
     *  关则用品牌色/自选种子色）。 */
    var dynamicColor: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, value).apply()
        }

    /** 自选种子色 ARGB（0=未自选，跟随壁纸动态色或品牌色）。
     *  与其它设置一样经配置同步导出/导入。 */
    var seedColor: Int
        get() = prefs.getInt(KEY_SEED_COLOR, 0)
        set(value) {
            prefs.edit().putInt(KEY_SEED_COLOR, value).apply()
        }

    /** 启动时自动检查更新（默认开）：关后启动不再自动检查/弹窗，
     *  设置页手动检查保留。随配置同步导出/导入。 */
    var autoCheckUpdate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATE, value).apply()
        }

    /** 防剧透（参照 Infuse Hide Spoilers，默认关）：未看单集剧照模糊、
     *  简介隐藏，看过或看到一半的集不受影响。 */
    var hideSpoilers: Boolean
        get() = prefs.getBoolean(KEY_HIDE_SPOILERS, false)
        set(value) { prefs.edit().putBoolean(KEY_HIDE_SPOILERS, value).apply() }

    /** 海报墙紧凑密度（默认关=舒适）：开后网格列更密，一屏看更多。 */
    var posterCompact: Boolean
        get() = prefs.getBoolean(KEY_POSTER_COMPACT, false)
        set(value) { prefs.edit().putBoolean(KEY_POSTER_COMPACT, value).apply() }

    /** 首页板块显隐/排序配置（HomeSectionConfigLogic 编码，随配置同步）。 */
    var homeSectionConfig: String
        get() = prefs.getString(KEY_HOME_SECTIONS, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_HOME_SECTIONS, value).apply()
        }

    /** 详情页背景图取色氛围（默认开）：详情顶部渐变带海报主色调。 */
    var detailAmbience: Boolean
        get() = prefs.getBoolean(KEY_DETAIL_AMBIENCE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DETAIL_AMBIENCE, value).apply()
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

    /**
     * 「首页焦点背景」手动选择：null=从未选过，跟随动画增强
     * （低性能设备动画增强默认关，焦点背景默认也关）；
     * 用户在设置里拨过开关后以手动选择为准。只在 TV 生效。
     */
    var homeFocusBackdropChoice: Boolean?
        get() = if (prefs.contains(KEY_HOME_FOCUS_BACKDROP)) {
            prefs.getBoolean(KEY_HOME_FOCUS_BACKDROP, true)
        } else null
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_HOME_FOCUS_BACKDROP).apply()
            } else {
                prefs.edit().putBoolean(KEY_HOME_FOCUS_BACKDROP, value).apply()
            }
        }

    /**
     * 「玻璃特效」手动选择：null=从未选过，默认跟随动画增强；
     * 低性能/API<31/动画增强关时由 GlassLogic 自动降级轻量玻璃，
     * 手动开也不能越过。用户在设置里拨过开关后以手动为准。
     */
    /**
     * 「界面风格」三档：Original=原始纯色界面（v0.7.2 前样子），
     * LightGlass=轻量玻璃，TrueGlass=真玻璃实时模糊（低性能/
     * API<31/动画增强关自动降级轻量）。null=没选过，默认真玻璃
     * （降级规则兜底）；旧版 glass_effect 开关迁移：关->轻量、
     * 开->真玻璃。随配置同步导出（exportJson 全键导出）。
     */
    var interfaceStyle: String?
        get() = prefs.getString(KEY_INTERFACE_STYLE, null)
            ?: when (glassEffectChoice) {
                false -> "LightGlass"
                true -> "TrueGlass"
                null -> null
            }
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_INTERFACE_STYLE).apply()
            } else {
                prefs.edit().putString(KEY_INTERFACE_STYLE, value).apply()
            }
        }

    var glassEffectChoice: Boolean?
        get() = if (prefs.contains(KEY_GLASS_EFFECT)) {
            prefs.getBoolean(KEY_GLASS_EFFECT, true)
        } else null
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_GLASS_EFFECT).apply()
            } else {
                prefs.edit().putBoolean(KEY_GLASS_EFFECT, value).apply()
            }
        }

    /**
     * 「待机海报墙屏保」闲置档位（分钟，0=关）手动选择：
     * null=从未选过，由 ScreensaverLogic 给默认值（TV 默认
     * 5 分钟开、手机默认关）；用户在设置里选过后以手动为准，
     * 随配置同步导出/导入。
     */
    var screensaverMinutesChoice: Int?
        get() = if (prefs.contains(KEY_SCREENSAVER_MINUTES)) {
            prefs.getInt(KEY_SCREENSAVER_MINUTES, 0)
        } else null
        set(value) {
            if (value == null) {
                prefs.edit().remove(KEY_SCREENSAVER_MINUTES).apply()
            } else {
                prefs.edit().putInt(KEY_SCREENSAVER_MINUTES, value).apply()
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

    /** 字幕延迟（毫秒，正=晚出），记住上次调整（全局默认）。 */
    var subtitleDelayMs: Long
        get() = SubtitleStyleLogic.clampDelayMs(prefs.getLong(KEY_SUB_DELAY, 0))
        set(value) {
            prefs.edit().putLong(KEY_SUB_DELAY,
                SubtitleStyleLogic.clampDelayMs(value)).apply()
        }

    /**
     * 按季记住的手动字幕延迟（剧集按整季、电影按条目，键同
     * 字幕选择记忆）：同季各集字幕源一致时延迟一次调好整季套用；
     * 没记过返回 null，调用方回退全局延迟。
     */
    fun seasonSubtitleDelayMs(memoryKey: String): Long? {
        val key = "sub_delay_$memoryKey"
        return if (prefs.contains(key)) {
            SubtitleStyleLogic.clampDelayMs(prefs.getLong(key, 0))
        } else null
    }

    fun setSeasonSubtitleDelayMs(memoryKey: String, delayMs: Long) {
        prefs.edit().putLong("sub_delay_$memoryKey",
            SubtitleStyleLogic.clampDelayMs(delayMs)).apply()
    }

    /**
     * 字幕自动对齐（默认开）：下载/加载外挂字幕后，用另一条
     * 服务器外挂轨作参考校正偏移与漂移，匹配度达到阈值才套用。
     */
    var subtitleAutoAlign: Boolean
        get() = prefs.getBoolean(KEY_SUB_AUTO_ALIGN, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SUB_AUTO_ALIGN, value).apply()
        }

    /** 自动对齐匹配度阈值（百分比，默认 85，钳制 50-100）。 */
    var subtitleAlignThreshold: Int
        get() = prefs.getInt(KEY_SUB_ALIGN_THRESHOLD,
            SubtitleAlignLogic.DEFAULT_THRESHOLD_PERCENT)
            .coerceIn(50, 100)
        set(value) {
            prefs.edit().putInt(KEY_SUB_ALIGN_THRESHOLD,
                value.coerceIn(50, 100)).apply()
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

    /** TV 画面边距百分比（overscan 安全边距，0-5，默认2，随配置同步）。 */
    var overscanPercent: Int
        get() = DisplayLogic.clampOverscan(
            prefs.getInt(KEY_OVERSCAN, DisplayLogic.DEFAULT_OVERSCAN_PERCENT))
        set(value) {
            prefs.edit().putInt(KEY_OVERSCAN,
                DisplayLogic.clampOverscan(value)).apply()
        }

    /** TV 字号档位 0标准/1大/2特大（随配置同步）。 */
    var tvFontTier: Int
        get() = DisplayLogic.clampFontTier(prefs.getInt(KEY_TV_FONT_TIER, 0))
        set(value) {
            prefs.edit().putInt(KEY_TV_FONT_TIER,
                DisplayLogic.clampFontTier(value)).apply()
        }

    /** 继续观看本机隐藏键（ResumeLogic 编码，随配置同步）。 */
    var hiddenResumeKeys: List<String>
        get() = ResumeLogic.decode(prefs.getString(KEY_HIDDEN_RESUME, ""))
        set(value) {
            prefs.edit().putString(KEY_HIDDEN_RESUME,
                ResumeLogic.encode(value)).apply()
        }

    fun addHiddenResume(key: String) {
        hiddenResumeKeys = ResumeLogic.addHidden(hiddenResumeKeys, key)
    }

    fun clearHiddenResume(key: String) {
        if (key in hiddenResumeKeys) {
            hiddenResumeKeys = ResumeLogic.removeHidden(
                hiddenResumeKeys, key)
        }
    }

    /**
     * 想看清单（B1，WatchlistLogic 编码，随配置同步）：
     * 本地标记与服务器收藏区分；存条目快照，首页板块直接展示。
     */
    var watchlistEntries: List<WatchlistEntry>
        get() = WatchlistLogic.decode(prefs.getString(KEY_WATCHLIST, null))
        set(value) {
            prefs.edit().putString(KEY_WATCHLIST,
                WatchlistLogic.encode(value)).apply()
        }

    fun isInWatchlist(item: MediaItem,
                      fallbackServerKey: String = ""): Boolean =
        WatchlistLogic.contains(watchlistEntries, item, fallbackServerKey)

    /** 切换想看并持久化，返回切换后是否在清单（不符合条件为 false）。 */
    fun toggleWatchlist(item: MediaItem,
                        fallbackServerKey: String = ""): Boolean {
        val (updated, inWatchlist) = WatchlistLogic.toggle(
            watchlistEntries, item, fallbackServerKey,
            System.currentTimeMillis())
        watchlistEntries = updated
        return inWatchlist
    }

    /** 隐藏媒体库键（LibraryVisibilityLogic 编码，随配置同步）。 */
    var hiddenLibraryKeys: List<String>
        get() = LibraryVisibilityLogic.decodeHidden(
            prefs.getString(KEY_HIDDEN_LIBRARIES, ""))
        set(value) {
            prefs.edit().putString(KEY_HIDDEN_LIBRARIES,
                LibraryVisibilityLogic.encodeHidden(value)).apply()
        }

    /**
     * 帧率匹配（A9，默认开）：播放时按片源帧率切显示刷新率
     * （24p 电影切 24Hz 等整数倍），退出恢复；设备不支持/
     * 当前已匹配时不切换。随配置同步导出/导入。
     */
    var matchFrameRate: Boolean
        get() = prefs.getBoolean(KEY_MATCH_FRAME_RATE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_MATCH_FRAME_RATE, value).apply()
        }

    /**
     * 音频直通（A9，默认关）：开后把 AC3/EAC3/DTS/DTS-HD/TrueHD
     * 原码流交给功放/电视解码（双内核）；设备未报告支持的编码
     * 自动本机解码出声。默认关是怕没功放时电视误报支持导致无声，
     * 有功放/回音壁再打开。随配置同步导出/导入。
     */
    var audioPassthrough: Boolean
        get() = prefs.getBoolean(KEY_AUDIO_PASSTHROUGH, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUDIO_PASSTHROUGH, value).apply()
        }

    /** 启动恢复上次位置（默认开）：回上次页签/上次媒体库。 */
    var restoreLastPosition: Boolean
        get() = prefs.getBoolean(KEY_RESTORE_LAST, true)
        set(value) {
            prefs.edit().putBoolean(KEY_RESTORE_LAST, value).apply()
        }

    /** 上次位置（本机状态，不随配置同步到别的设备）。 */
    var lastPosition: String
        get() = prefs.getString(KEY_LAST_POSITION, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_POSITION, value).apply()
        }

    /**
     * 更新代理（检查/下载更新、配置同步、在线字幕走这条）与
     * 服务器代理（Emby/Jellyfin API、播放流、下载、海报）分开
     * 设置：典型用法更新走代理、Emby 直连。代理是本机网络环境，
     * 不随配置同步导出/导入（换设备网络不同，同步过去会连不上）。
     */
    var updateProxy: ProxyConfig
        get() = proxyFromPrefs("update_proxy")
        set(value) { proxyToPrefs("update_proxy", value) }

    var serverProxy: ProxyConfig
        get() = proxyFromPrefs("server_proxy")
        set(value) { proxyToPrefs("server_proxy", value) }

    private fun proxyFromPrefs(prefix: String): ProxyConfig = ProxyConfig(
        enabled = prefs.getBoolean("${prefix}_enabled", false),
        type = prefs.getString("${prefix}_type", "HTTP") ?: "HTTP",
        host = prefs.getString("${prefix}_host", "") ?: "",
        port = prefs.getInt("${prefix}_port", 0),
    )

    private fun proxyToPrefs(prefix: String, value: ProxyConfig) {
        val c = ProxyLogic.normalize(value)
        prefs.edit()
            .putBoolean("${prefix}_enabled", c.enabled)
            .putString("${prefix}_type", c.type)
            .putString("${prefix}_host", c.host)
            .putInt("${prefix}_port", c.port)
            .apply()
    }

    /**
     * 播完行为：Countdown=弹下一集卡倒计时连播（默认，旧
     * autoPlayNext=true），Direct=播完直接切下一集不倒计时，
     * Stop=播完停止返回（旧 autoPlayNext=false）。没选过时
     * 由旧开关迁移；改这里同步旧开关，旧版/同步兼容。
     */
    var endBehavior: String
        get() = prefs.getString(KEY_END_BEHAVIOR, null)
            ?: if (autoPlayNext) "Countdown" else "Stop"
        set(value) {
            val normalized = if (value in setOf(
                    "Countdown", "Direct", "Stop")) value else "Countdown"
            prefs.edit().putString(KEY_END_BEHAVIOR, normalized).apply()
            autoPlayNext = normalized != "Stop"
        }

    /** 下一集卡倒计时秒数（5/10/15，默认 10）。 */
    var countdownSeconds: Int
        get() = prefs.getInt(KEY_COUNTDOWN_SECONDS, 10)
            .let { if (it in setOf(5, 10, 15)) it else 10 }
        set(value) {
            prefs.edit().putInt(KEY_COUNTDOWN_SECONDS,
                if (value in setOf(5, 10, 15)) value else 10).apply()
        }

    /** 默认画质码率上限 Mbps（0=原画）：Wi-Fi 与移动数据分别默认。 */
    var qualityWifiMbps: Int
        get() = QualityLogic.normalizeMbps(
            prefs.getInt(KEY_QUALITY_WIFI, 0))
        set(value) {
            prefs.edit().putInt(KEY_QUALITY_WIFI,
                QualityLogic.normalizeMbps(value)).apply()
        }

    var qualityMobileMbps: Int
        get() = QualityLogic.normalizeMbps(
            prefs.getInt(KEY_QUALITY_MOBILE, 10))
        set(value) {
            prefs.edit().putInt(KEY_QUALITY_MOBILE,
                QualityLogic.normalizeMbps(value)).apply()
        }

    /** 高对比模式（默认关）：黑底白字黄强调，远距离/弱视更清楚。 */
    var highContrast: Boolean
        get() = prefs.getBoolean(KEY_HIGH_CONTRAST, false)
        set(value) { prefs.edit().putBoolean(KEY_HIGH_CONTRAST, value).apply() }

    /** 优先硬解（默认开）：关则 mpv 软件解码（个别片子硬解花屏时用）。 */
    var preferHardwareDecode: Boolean
        get() = prefs.getBoolean(KEY_PREFER_HW_DECODE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PREFER_HW_DECODE, value).apply()
        }

    /** 缓冲/预读大小档：0小 1标准（默认） 2大。 */
    var bufferTier: Int
        get() = prefs.getInt(KEY_BUFFER_TIER, 1).coerceIn(0, 2)
        set(value) {
            prefs.edit().putInt(KEY_BUFFER_TIER,
                value.coerceIn(0, 2)).apply()
        }

    /** 外部播放器兜底（默认开）：播放失败时可选用外部播放器打开。 */
    var externalPlayerFallback: Boolean
        get() = prefs.getBoolean(KEY_EXTERNAL_FALLBACK, true)
        set(value) {
            prefs.edit().putBoolean(KEY_EXTERNAL_FALLBACK, value).apply()
        }

    /** 进度上报失败重试次数（0-3，默认 1；仍失败进离线队列）。 */
    var progressRetryCount: Int
        get() = prefs.getInt(KEY_PROGRESS_RETRY, 1).coerceIn(0, 3)
        set(value) {
            prefs.edit().putInt(KEY_PROGRESS_RETRY,
                value.coerceIn(0, 3)).apply()
        }

    /** 明文（http）连接警告（默认开）：添加 http 服务器时提醒。 */
    var cleartextWarning: Boolean
        get() = prefs.getBoolean(KEY_CLEARTEXT_WARNING, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CLEARTEXT_WARNING, value).apply()
        }

    /** 自定义 User-Agent（空=默认 LumePlayer/版本）。 */
    var customUserAgent: String
        get() = prefs.getString(KEY_CUSTOM_UA, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_UA,
                NetworkIdentityLogic.sanitize(value)).apply()
        }

    /** 自定义设备名（空=默认 Android；服务器会话列表里显示）。 */
    var customDeviceName: String
        get() = prefs.getString(KEY_CUSTOM_DEVICE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_DEVICE,
                NetworkIdentityLogic.sanitize(value)).apply()
        }

    /** 扫码方式记忆：true=局域网内网地址，false=自设域名（均用户自填）。 */
    var pairUseLan: Boolean
        get() = prefs.getBoolean(KEY_PAIR_USE_LAN, true)
        set(value) {
            prefs.edit().putBoolean(KEY_PAIR_USE_LAN, value).apply()
        }

    /** 配置同步：导出全部设置为带类型 JSON（bool/int/long/float/string/set）。 */
    fun exportJson(): String {
        val obj = JSONObject()
        for ((key, value) in prefs.all) {
            // 上次位置是本机状态，同步到别的设备会让它跳页，不导出；
            // 代理是本机网络环境，同步到别的设备可能连不上，不导出
            if (key == KEY_LAST_POSITION) continue
            if (key.startsWith("update_proxy_") ||
                key.startsWith("server_proxy_")) continue
            val entry = JSONObject()
            when (value) {
                is Boolean -> entry.put("t", "b").put("v", value)
                is Int -> entry.put("t", "i").put("v", value)
                is Long -> entry.put("t", "l").put("v", value)
                is Float -> entry.put("t", "f").put("v", value.toDouble())
                is String -> entry.put("t", "s").put("v", value)
                is Set<*> -> entry.put("t", "set")
                    .put("v", org.json.JSONArray(value.map { it.toString() }))
                else -> continue
            }
            obj.put(key, entry)
        }
        return obj.toString()
    }

    /**
     * 配置同步下载：整体替换本机设置（坏条目跳过）。
     * 兼容旧版：旧版导出的 settings 没有想看清单键，下载覆盖
     * 时保留本机清单不冲掉（与上次位置同理）；新版导出带
     * 清单键（哪怕是空清单）则以云端为准，删除能传播。
     */
    fun importJson(plain: String) {
        val obj = runCatching { JSONObject(plain) }.getOrNull() ?: return
        val keepLastPosition = lastPosition
        val keepWatchlist = if (watchlistValue(obj) == null) {
            prefs.getString(KEY_WATCHLIST, null)
        } else null
        // 本机代理不被同步下载冲掉（导出时本就不带代理键）
        val keepUpdateProxy = updateProxy
        val keepServerProxy = serverProxy
        val editor = prefs.edit().clear()
        applyEntries(editor, obj)
        // 本机上次位置不被同步下载冲掉
        if (keepLastPosition.isNotBlank()) {
            editor.putString(KEY_LAST_POSITION, keepLastPosition)
        }
        if (!keepWatchlist.isNullOrBlank()) {
            editor.putString(KEY_WATCHLIST, keepWatchlist)
        }
        editor.apply()
        updateProxy = keepUpdateProxy
        serverProxy = keepServerProxy
    }

    companion object {
        /** 取 settings JSON 里想看清单的字符串值；缺失/格式不对为 null。 */
        private fun watchlistValue(obj: JSONObject): String? {
            val entry = obj.optJSONObject(KEY_WATCHLIST) ?: return null
            if (entry.optString("t") != "s") return null
            return if (entry.has("v") && !entry.isNull("v")) {
                entry.optString("v")
            } else null
        }

        /**
         * 同步合并设置 JSON：键并集，同键本机优先；想看清单
         * 例外走条目并集（两台设备各加的片都保留，同条取新），
         * 不然整键本机优先会把另一台加的想看全冲掉。
         */
        fun mergeJson(local: String, remote: String): String {
            val merged = runCatching { JSONObject(remote) }
                .getOrElse { JSONObject() }
            val localObj = runCatching { JSONObject(local) }
                .getOrElse { JSONObject() }
            for (key in localObj.keys()) merged.put(key, localObj.get(key))
            val localWatchlist = watchlistValue(localObj)
            val remoteWatchlist = watchlistValue(
                runCatching { JSONObject(remote) }
                    .getOrElse { JSONObject() })
            if (localWatchlist != null && remoteWatchlist != null) {
                val union = WatchlistLogic.merge(
                    WatchlistLogic.decode(localWatchlist),
                    WatchlistLogic.decode(remoteWatchlist))
                merged.put(KEY_WATCHLIST, JSONObject()
                    .put("t", "s")
                    .put("v", WatchlistLogic.encode(union)))
            }
            return merged.toString()
        }

        private fun applyEntries(
            editor: android.content.SharedPreferences.Editor, obj: JSONObject) {
            for (key in obj.keys()) {
                val entry = obj.optJSONObject(key) ?: continue
                when (entry.optString("t")) {
                    "b" -> editor.putBoolean(key, entry.optBoolean("v"))
                    "i" -> editor.putInt(key, entry.optInt("v"))
                    "l" -> editor.putLong(key, entry.optLong("v"))
                    "f" -> editor.putFloat(key, entry.optDouble("v").toFloat())
                    "s" -> editor.putString(key, entry.optString("v"))
                    "set" -> {
                        val arr = entry.optJSONArray("v") ?: continue
                        editor.putStringSet(key, (0 until arr.length())
                            .map { arr.optString(it) }.toSet())
                    }
                }
            }
        }


        private const val PREFS = "player_settings"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_GESTURES = "gestures_enabled"
        private const val KEY_ANIMATION_ENHANCED = "animation_enhanced"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_SEED_COLOR = "seed_color"
        private const val KEY_ORIENTATION_MODE = "orientation_mode"
        private const val KEY_AGGREGATE_SERVERS = "aggregate_servers"
        private const val KEY_SPEED = "playback_speed"
        private const val KEY_LONG_PRESS_SPEED = "long_press_speed"
        private const val KEY_SKIP = "skip_intro_outro"
        private const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
        private const val KEY_HIDE_SPOILERS = "hide_spoilers"
        private const val KEY_POSTER_COMPACT = "poster_compact"
        private const val KEY_HOME_SECTIONS = "home_section_config"
        private const val KEY_DETAIL_AMBIENCE = "detail_ambience"
        private const val KEY_HOME_FOCUS_BACKDROP = "home_focus_backdrop"
        private const val KEY_GLASS_EFFECT = "glass_effect"
        private const val KEY_INTERFACE_STYLE = "interface_style"
        private const val KEY_SCREENSAVER_MINUTES = "screensaver_minutes"
        private const val KEY_MANUAL_INTRO = "manual_intro_sec"
        private const val KEY_MANUAL_OUTRO = "manual_outro_sec"
        private const val KEY_SUB_SIZE = "subtitle_size"
        private const val KEY_SUB_COLOR = "subtitle_color"
        private const val KEY_SUB_BG = "subtitle_background"
        private const val KEY_SUB_POS = "subtitle_position"
        private const val KEY_SUB_DELAY = "subtitle_delay_ms"
        private const val KEY_SUB_AUTO_ALIGN = "subtitle_auto_align"
        private const val KEY_SUB_ALIGN_THRESHOLD = "subtitle_align_threshold"
        private const val KEY_HIDDEN_RESUME = "hidden_resume_keys"
        private const val KEY_OVERSCAN = "overscan_percent"
        private const val KEY_TV_FONT_TIER = "tv_font_tier"
        private const val KEY_HIDDEN_LIBRARIES = "hidden_library_keys"
        private const val KEY_WATCHLIST = "watchlist_entries"
        private const val KEY_RESTORE_LAST = "restore_last_position"
        private const val KEY_MATCH_FRAME_RATE = "match_frame_rate"
        private const val KEY_AUDIO_PASSTHROUGH = "audio_passthrough"
        private const val KEY_LAST_POSITION = "last_position"
        private const val KEY_END_BEHAVIOR = "end_behavior"
        private const val KEY_COUNTDOWN_SECONDS = "countdown_seconds"
        private const val KEY_QUALITY_WIFI = "quality_wifi_mbps"
        private const val KEY_QUALITY_MOBILE = "quality_mobile_mbps"
        private const val KEY_HIGH_CONTRAST = "high_contrast"
        private const val KEY_PREFER_HW_DECODE = "prefer_hw_decode"
        private const val KEY_BUFFER_TIER = "buffer_tier"
        private const val KEY_EXTERNAL_FALLBACK = "external_player_fallback"
        private const val KEY_PROGRESS_RETRY = "progress_retry_count"
        private const val KEY_CLEARTEXT_WARNING = "cleartext_warning"
        private const val KEY_CUSTOM_UA = "custom_user_agent"
        private const val KEY_CUSTOM_DEVICE = "custom_device_name"
        private const val KEY_PAIR_USE_LAN = "pair_use_lan"
    }
}
