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
