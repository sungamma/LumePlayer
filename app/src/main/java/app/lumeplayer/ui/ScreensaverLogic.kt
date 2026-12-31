package app.lumeplayer.ui

import kotlin.random.Random

/**
 * 待机海报墙屏保（A11）的纯逻辑（无 Android 依赖，可单测）：
 * - 闲置触发判定：设置可调/可关；从未选过时 TV 默认 5 分钟开、
 *   手机默认关（手机有系统锁屏，保守不抢）；手动选过以手动为准，
 *   选择随配置同步（在手机上改了会同步到电视，反之亦然）；
 * - 播放中（视频播放页/投屏页/音乐播放中）不触发，判定方把这些
 *   汇成 blocked 传入；屏保显示期间、App 在后台同样不重复触发；
 * - 海报选取：随机/收藏池去重后洗牌铺满海报墙，池子不够时
 *   循环补位且相邻格不重复同一张；轮播时换掉少数格子，
 *   新海报优先选墙上还没有的；
 * - 低性能降级：跟随「动画增强」（低性能设备默认关）——关时
 *   不漂移、轮播间隔更长、换格直接切换不淡入（静态轮播）。
 */

/** 屏保里的一张海报（已拼好图片地址，界面层直接加载）。 */
data class ScreensaverPoster(
    /** 去重键：serverKey|条目id，聚合多服务器不撞。 */
    val key: String,
    val title: String,
    /** 竖版海报地址（海报墙格子用）。 */
    val posterUrl: String,
    /** 横版背景图地址（精选大背景用），没有时回退竖海报裁切。 */
    val backdropUrl: String? = null,
    /** BlurHash 占位串（服务器给了才有）。 */
    val blurHash: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
)

/** 屏保显示时一次按键的处置（MainActivity 拦截层按此执行）。 */
enum class ScreensaverKeyAction {
    /** 不拦截，正常分发（同时重置闲置计时）。 */
    Pass,

    /** 退出屏保并吞掉这次按键：确认键不能顺手点开原界面海报，
     *  返回键不能顺手退一页。 */
    ConsumeAndExit,

    /** 只吞掉不退出：退出那次按键的抬起事件，避免抬起时
     *  触发原界面控件的点击。 */
    ConsumeOnly,

    /** 退出屏保但不拦截：音量键仍要能调音量。 */
    PassAndExit,
}

object ScreensaverLogic {

    /** 设置可选档位（分钟），0=关闭。 */
    val OPTIONS_MINUTES = listOf(0, 2, 5, 10, 15, 30)

    /** 从未选过时的默认值：TV 开（5 分钟），手机关。 */
    const val DEFAULT_TV_MINUTES = 5
    const val DEFAULT_PHONE_MINUTES = 0

    /** 海报池上限：再多也用不上，省内存与请求。 */
    const val MAX_POOL = 60

    /** 轮播间隔：动画增强开 12 秒换一批格子；静态降级 20 秒。 */
    const val ROTATE_INTERVAL_MS = 12_000L
    const val ROTATE_INTERVAL_STATIC_MS = 20_000L

    /** 海报池保鲜时长：超过后下次进入屏保重新拉一批随机海报。 */
    const val POOL_FRESH_MS = 15 * 60_000L

    /** 档位文案。 */
    fun label(minutes: Int): String =
        if (minutes <= 0) "关闭" else "$minutes 分钟"

    /** 存储值归一：不在可选档位里的（旧版本/同步来的坏值）视为没选过。 */
    fun normalizeChoice(stored: Int?): Int? =
        stored?.takeIf { it in OPTIONS_MINUTES }

    /** 生效档位：手动选择优先；没选过 TV 默认开、手机默认关。 */
    fun resolveMinutes(stored: Int?, isTv: Boolean): Int =
        normalizeChoice(stored)
            ?: if (isTv) DEFAULT_TV_MINUTES else DEFAULT_PHONE_MINUTES

    /**
     * 是否该进入屏保：档位开（>0）、未被阻断（播放中/已在屏保/
     * 后台）、且距上次操作已满档位时长。时钟回拨（now 早于
     * 上次操作）不触发，等计时重新走满。
     */
    fun shouldTrigger(nowMs: Long, lastInteractionMs: Long,
                      timeoutMinutes: Int, blocked: Boolean): Boolean {
        if (timeoutMinutes <= 0 || blocked) return false
        val idleMs = nowMs - lastInteractionMs
        return idleMs >= timeoutMinutes * 60_000L
    }

    /** 距触发还剩多久（毫秒）：关/被阻断返回 -1，已到期返回 0。 */
    fun remainingMs(nowMs: Long, lastInteractionMs: Long,
                    timeoutMinutes: Int, blocked: Boolean): Long {
        if (timeoutMinutes <= 0 || blocked) return -1L
        val left = timeoutMinutes * 60_000L - (nowMs - lastInteractionMs)
        return left.coerceAtLeast(0L)
    }

    /**
     * 按键处置：
     * - 屏保未显示：一切放行（调用方顺带重置闲置计时）；
     * - 屏保显示中按下任意键：退出并吞掉，唯独音量键放行
     *   （调音量的同时退出）；长按重复按下同样吞掉；
     * - 退出那次按键的抬起：吞掉，防止抬起触发原界面点击；
     *   其它抬起放行。
     * @param keyDown true=按下（含长按重复），false=抬起。
     * @param swallowKeyUpPending 上次退出按键的抬起还没来。
     * @param heldExitKeyRepeat 退出屏保后同一按键还按着没松，
     *   长按重复事件继续吞掉，免得方向键连发把原界面焦点挪走。
     */
    fun keyAction(showing: Boolean, keyDown: Boolean,
                  isVolumeKey: Boolean,
                  swallowKeyUpPending: Boolean,
                  heldExitKeyRepeat: Boolean = false):
            ScreensaverKeyAction = when {
        showing && keyDown && isVolumeKey ->
            ScreensaverKeyAction.PassAndExit
        showing && keyDown -> ScreensaverKeyAction.ConsumeAndExit
        keyDown && heldExitKeyRepeat ->
            ScreensaverKeyAction.ConsumeOnly
        !keyDown && swallowKeyUpPending ->
            ScreensaverKeyAction.ConsumeOnly
        else -> ScreensaverKeyAction.Pass
    }

    /**
     * 海报池整理：丢掉没图地址的、按 key 去重（先到先得）、
     * 截到上限。随机池与收藏池合并后过一遍这里。
     */
    fun preparePool(posters: List<ScreensaverPoster>): List<ScreensaverPoster> =
        posters.filter { it.posterUrl.isNotBlank() }
            .distinctBy { it.key }
            .take(MAX_POOL)

    /**
     * 铺满海报墙：池子洗牌后取 cellCount 张；池子比格子少时
     * 一轮轮重新洗牌补位，补位轮的第一张避开上一格同图
     * （池子只有 1 张时无可避，只能重复）。池子为空返回空，
     * 界面降级为纯时钟屏保。
     */
    fun pickWall(pool: List<ScreensaverPoster>, cellCount: Int,
                 random: Random = Random.Default): List<ScreensaverPoster> {
        val clean = preparePool(pool)
        if (clean.isEmpty() || cellCount <= 0) return emptyList()
        val wall = mutableListOf<ScreensaverPoster>()
        while (wall.size < cellCount) {
            val round = clean.shuffled(random).toMutableList()
            // 补位轮首张与墙尾同图时和轮内另一张交换，相邻不重复
            if (wall.isNotEmpty() && round.size > 1 &&
                round.first().key == wall.last().key) {
                val swapWith = round.indexOfFirst {
                    it.key != wall.last().key }
                if (swapWith > 0) {
                    val tmp = round[0]
                    round[0] = round[swapWith]
                    round[swapWith] = tmp
                }
            }
            wall += round
        }
        return wall.take(cellCount)
    }

    /**
     * 轮播换格：挑 count 个不同格子换上新海报，返回
     * (格子下标, 新海报)。新海报优先选墙上还没有的（池子够大
     * 时墙面不出现重复）；池子不够时退而求其次，只要与该格
     * 当前海报不同即可。池子只有 1 张或墙为空时不换。
     */
    fun pickReplacements(wall: List<ScreensaverPoster>,
                         pool: List<ScreensaverPoster>, count: Int,
                         random: Random = Random.Default):
            List<Pair<Int, ScreensaverPoster>> {
        val clean = preparePool(pool)
        if (wall.isEmpty() || clean.size <= 1 || count <= 0) {
            return emptyList()
        }
        val cells = wall.indices.shuffled(random)
            .take(count.coerceAtMost(wall.size))
        // 新海报按「原墙面 + 本轮已选」排除：刚换下的海报
        // 不算新面孔，不会转头又被选进另一格
        val excluded = wall.map { it.key }.toMutableSet()
        val result = mutableListOf<Pair<Int, ScreensaverPoster>>()
        for (cell in cells) {
            val fresh = clean.filter { it.key !in excluded }
            val candidates = fresh.ifEmpty {
                clean.filter { it.key != wall[cell].key &&
                    result.none { r -> r.second.key == it.key } }
            }
            if (candidates.isEmpty()) continue
            val picked = candidates.random(random)
            result += cell to picked
            excluded.add(picked.key)
        }
        return result
    }

    /** 精选下标：随轮播 tick 在墙上依次轮换，墙为空返回 -1。 */
    fun featuredIndex(wallSize: Int, tick: Int): Int =
        if (wallSize <= 0) -1 else ((tick % wallSize) + wallSize) % wallSize

    /**
     * 海报墙列数：按格宽约 160dp 推算，夹在 3..8 列。
     * TV（约 960dp 宽）得 6 列，手机竖屏 3 列、横屏约 5 列。
     */
    fun columnsFor(widthDp: Int): Int =
        (widthDp / 160).coerceIn(3, 8)

    /**
     * 海报墙行数：海报 2:3，行高=格宽*1.5；铺满高度再多一行，
     * 漂移时边缘不露底。高度/宽度异常时至少 2 行。
     */
    fun rowsFor(widthDp: Int, heightDp: Int): Int {
        val columns = columnsFor(widthDp)
        val cellWidth = widthDp.toFloat() / columns
        if (cellWidth <= 0f || heightDp <= 0) return 2
        val rowHeight = cellWidth * 1.5f
        return (heightDp / rowHeight).toInt() + 2
    }

    /** 海报墙总格子数。 */
    fun cellCount(widthDp: Int, heightDp: Int): Int =
        columnsFor(widthDp) * rowsFor(widthDp, heightDp)

    /** 是否缓慢漂移：跟随动画增强，低性能设备静态。 */
    fun driftEnabled(animationEnhanced: Boolean): Boolean =
        animationEnhanced

    /** 轮播间隔：静态降级时更慢，少解码少耗电。 */
    fun rotateIntervalMs(animationEnhanced: Boolean): Long =
        if (animationEnhanced) ROTATE_INTERVAL_MS
        else ROTATE_INTERVAL_STATIC_MS

    /** 每轮换几格：动画增强 3 格错峰淡入，静态 2 格直接换。 */
    fun replacementsPerTick(animationEnhanced: Boolean): Int =
        if (animationEnhanced) 3 else 2

    /** 换格淡入时长：静态降级直接切换（0）。 */
    fun crossfadeMs(animationEnhanced: Boolean): Int =
        if (animationEnhanced) 900 else 0

    /** 时钟文案 HH:mm（24 小时制，越界收敛）。 */
    fun formatClock(hour: Int, minute: Int): String =
        "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    /**
     * 日期文案「M月D日 星期X」。
     * @param isoWeekday 1=周一 … 7=周日（java.time DayOfWeek.value）。
     */
    fun formatDate(month: Int, day: Int, isoWeekday: Int): String {
        val names = listOf("一", "二", "三", "四", "五", "六", "日")
        val weekday = names[(isoWeekday - 1).coerceIn(0, 6)]
        return "${month.coerceIn(1, 12)}月${day.coerceIn(1, 31)}日 星期$weekday"
    }

    /** 精选信息行：年份 · 评分，缺项省略（标题另行显示）。 */
    fun metaLine(poster: ScreensaverPoster): String = listOfNotNull(
        poster.year?.toString(),
        poster.rating?.takeIf { it > 0 }?.let { "★ %.1f".format(it) },
    ).joinToString("  ·  ")
}
