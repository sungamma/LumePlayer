package app.lumeplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import app.lumeplayer.ui.LumePlayerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全面屏：内容铺满状态栏/导航栏区域，insets 由 Compose 层处理，
        // 避免顶部状态栏与底部黑边（此前 decorFitsSystemWindows 默认 true 留边）
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { LumePlayerApp() }
    }
}
