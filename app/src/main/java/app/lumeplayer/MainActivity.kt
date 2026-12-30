package app.lumeplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import app.lumeplayer.ui.LumePlayerApp
import app.lumeplayer.ui.PipBridge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全面屏：内容铺满状态栏/导航栏区域，insets 由 Compose 层处理，
        // 避免顶部状态栏与底部黑边（此前 decorFitsSystemWindows 默认 true 留边）
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { LumePlayerApp() }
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
