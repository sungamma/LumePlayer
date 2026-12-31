package app.lumeplayer.ui

/**
 * TV 遥控器按键分工的纯逻辑（无 Android 依赖，可单测）。
 *
 * 播放页分工：
 * - 控制栏隐藏时：左右快进/快退并呼出控制栏，上下呼出控制栏，
 *   确认键暂停/播放并呼出控制栏（保持原有习惯）；
 * - 控制栏显示时：方向键与确认键交给按钮区做焦点移动/触发，
 *   根节点不再拦截，遥控器能选到返回/音轨/字幕/倍速等按钮；
 * - 对话框打开时：按键交给对话框条目；
 * - 媒体播放/暂停键任何时候都直接暂停/播放。
 */
enum class RemoteKey { Left, Right, Up, Down, Center, PlayPause, Other }

enum class PlayerKeyAction {
    SeekBack, SeekForward, ShowControls, TogglePlayAndShow, TogglePlay,
    /** 不拦截，交给当前焦点控件（按钮区/对话框）处理 */
    PassToControls,
    Ignore,
}

object PlayerRemoteLogic {
    fun decide(controlsVisible: Boolean, dialogOpen: Boolean,
               key: RemoteKey): PlayerKeyAction = when {
        dialogOpen -> PlayerKeyAction.PassToControls
        key == RemoteKey.PlayPause -> PlayerKeyAction.TogglePlay
        !controlsVisible -> when (key) {
            RemoteKey.Left -> PlayerKeyAction.SeekBack
            RemoteKey.Right -> PlayerKeyAction.SeekForward
            RemoteKey.Up, RemoteKey.Down -> PlayerKeyAction.ShowControls
            RemoteKey.Center -> PlayerKeyAction.TogglePlayAndShow
            else -> PlayerKeyAction.Ignore
        }
        else -> when (key) {
            RemoteKey.Left, RemoteKey.Right, RemoteKey.Up, RemoteKey.Down,
            RemoteKey.Center -> PlayerKeyAction.PassToControls
            else -> PlayerKeyAction.Ignore
        }
    }

    /** 控制栏自动隐藏条件：显示中、正在播放、没开对话框才倒计时隐藏。 */
    fun shouldAutoHide(controlsVisible: Boolean, playing: Boolean,
                       dialogOpen: Boolean): Boolean =
        controlsVisible && playing && !dialogOpen

    /**
     * 焦点恢复目标：原条目还在当前列表里才恢复到它，
     * 已不在（被删/列表变化）时返回 null，焦点交给系统默认落点。
     */
    fun restoreTargetId(restoreId: String?, itemIds: List<String>): String? =
        restoreId?.takeIf { it in itemIds }

    /**
     * 首页焦点恢复键形如 "resume:<条目id>" / "latest:<条目id>"，
     * 取出属于指定板块的条目 id；不属于该板块时返回 null，
     * 避免同一条目在多个板块重复挂同一个 FocusRequester。
     */
    fun restoreIdForSection(restoreKey: String?, section: String): String? {
        val prefix = "$section:"
        return restoreKey?.takeIf { it.startsWith(prefix) }
            ?.removePrefix(prefix)?.takeIf { it.isNotBlank() }
    }
}

/**
 * 遥控快速跳转步长（wei 真机反馈：只能 10 秒 10 秒点）：
 * - 单点 ±10 秒不变；
 * - 连点（1.5 秒内同方向再按）步长递增：10→20→30→60→120 秒，
 *   连点几下就能跳几分钟，预览显示本轮累积增量；
 * - 长按左右键（按键重复事件）按住越久步长越大，同上递增，
 *   控制栏显示时也能长按快进/快退，不必先等控制栏隐藏；
 * - 换方向或停顿超过窗口，步长回到 10 秒重新累积。
 */
object RemoteSeekLogic {
    /** 连点窗口：上次跳转后多久内再按算连点。 */
    const val STREAK_WINDOW_MS = 1500L

    /** 第 streak 次连点（从 1 起）的单步毫秒。 */
    fun streakStepMs(streak: Int): Long = when {
        streak <= 1 -> 10_000L
        streak == 2 -> 20_000L
        streak == 3 -> 30_000L
        streak == 4 -> 60_000L
        else -> 120_000L
    }

    /** 长按重复计数（repeatCount 从 1 起）对应的单步毫秒。 */
    fun longPressStepMs(repeatCount: Int): Long = when {
        repeatCount <= 2 -> 10_000L
        repeatCount <= 5 -> 20_000L
        repeatCount <= 9 -> 30_000L
        repeatCount <= 14 -> 60_000L
        else -> 120_000L
    }

    /** 是否处于连点窗口内（同方向、间隔不超窗）。 */
    fun inStreakWindow(lastSeekAtMs: Long, nowMs: Long,
                       lastDirection: Int, direction: Int): Boolean =
        lastSeekAtMs > 0 && direction == lastDirection &&
            nowMs - lastSeekAtMs in 0..STREAK_WINDOW_MS
}
