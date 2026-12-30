package app.lumeplayer.ui

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

// 深色视觉层级，不用毛玻璃：纯色 + 圆角卡片 + 焦点高亮
val Bg = Color(0xFF0B0E14)
val Surface1 = Color(0xFF141A26)
val Surface2 = Color(0xFF1C2536)
val Accent = Color(0xFF4DA3FF)
val TextMain = Color(0xFFF2F5FA)
val TextDim = Color(0xFF9AA7BC)

@Composable
fun LumePlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, background = Bg, surface = Surface1,
            onBackground = TextMain, onSurface = TextMain,
            onSurfaceVariant = TextDim, surfaceVariant = Surface2,
        ),
        content = content,
    )
}

@Composable
fun rememberIsTv(): Boolean {
    val context = LocalContext.current
    return remember {
        val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    }
}

/**
 * 手机触摸 + TV 遥控器统一的可聚焦点击：获得焦点时放大并描边，
 * 保证每个交互控件在 TV 上都有可见焦点，确认键能触发。
 * 只靠 clickable 自带的可聚焦性：再叠一层 focusable() 会形成两个
 * 焦点节点，焦点落在外层时确认键到不了 clickable、高亮也对不上。
 */
@Composable
fun Modifier.focusableClickable(onClick: () -> Unit): Modifier {
    var focused by remember { mutableStateOf(false) }
    return this
        .scale(if (focused) 1.06f else 1f)
        .clip(RoundedCornerShape(12.dp))
        .then(if (focused) Modifier.border(2.dp, Accent, RoundedCornerShape(12.dp)) else Modifier)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .clickable(role = Role.Button) { onClick() }
}

@Composable
fun FocusableCard(modifier: Modifier = Modifier, onClick: () -> Unit,
                  content: @Composable () -> Unit) {
    Box(modifier.background(Surface1, RoundedCornerShape(12.dp)).focusableClickable(onClick)) {
        content()
    }
}

/**
 * 纯展示卡片（无点击动作）：不可聚焦，TV 遥控器焦点不会落在
 * 按了没反应的卡片上；卡片内的按钮仍各自可聚焦。
 */
@Composable
fun StaticCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.background(Surface1, RoundedCornerShape(12.dp))) {
        content()
    }
}
