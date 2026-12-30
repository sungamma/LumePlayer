package app.lumeplayer.ui

/**
 * 画中画桥：播放页把「能否自动进 PiP / 进 PiP / PiP 状态变化」
 * 注册到这里，MainActivity 的 onUserLeaveHint 与
 * onPictureInPictureModeChanged 回调经此转发。
 * 同一时刻只有一个播放页，单例足够；退出播放页时注销。
 */
object PipBridge {
    /** 播放中按 Home 是否自动进 PiP（播放页动态更新）。 */
    @Volatile var shouldAutoEnter: () -> Boolean = { false }

    /** 实际进入 PiP（播放页提供，带宽高比与远程操作按钮）。 */
    @Volatile var enterPip: () -> Unit = {}

    /** PiP 模式变化通知（播放页据此隐藏控制栏/手势）。 */
    @Volatile var onPipModeChanged: (Boolean) -> Unit = {}

    fun reset() {
        shouldAutoEnter = { false }
        enterPip = {}
        onPipModeChanged = {}
    }
}
