package app.lumeplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import app.lumeplayer.ui.LumePlayerApp
import app.lumeplayer.ui.PipBridge
import app.lumeplayer.ui.ScreensaverBridge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全面屏：内容铺满状态栏/导航栏区域，insets 由 Compose 层处理，
        // 避免顶部状态栏与底部黑边（此前 decorFitsSystemWindows 默认 true 留边）
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { LumePlayerApp() }
    }

    /**
     * 待机海报墙屏保（A11）：全部按键先过桥——重置闲置计时；
     * 屏保显示时任意键退出且退出那一下被吞掉，不误点原界面、
     * 不误退页，焦点原样保留（音量键放行照常调音量）。
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (ScreensaverBridge.handleKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    /** 同上，触摸版：屏保显示时轻触退出，整串手势不穿透。 */
    override fun dispatchTouchEvent(
        event: android.view.MotionEvent): Boolean {
        if (ScreensaverBridge.handleTouchEvent(event)) return true
        return super.dispatchTouchEvent(event)
    }

    /** 播放中按 Home/切应用：自动进画中画小窗继续播。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PipBridge.shouldAutoEnter()) PipBridge.enterPip()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(
            isInPictureInPictureMode, newConfig)
        PipBridge.onPipModeChanged(isInPictureInPictureMode)
    }
}
