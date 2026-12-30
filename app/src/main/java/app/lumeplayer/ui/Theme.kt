package app.lumeplayer.ui

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.PlayerSettings

// 深色视觉层级，不用毛玻璃：纯色 + 圆角卡片 + 焦点高亮。
// Material 3 做深：动态配色取系统主色（Android 12+），背景/表面
// 保持影院深色不被壁纸色带偏；形状与排版走 M3 体系。
val Bg = Color(0xFF0B0E14)
val Surface1 = Color(0xFF141A26)
val Surface2 = Color(0xFF1C2536)
val Accent = Color(0xFF4DA3FF)
val TextMain = Color(0xFFF2F5FA)
val TextDim = Color(0xFF9AA7BC)

/** 「动画增强」生效值（设置开关 + 低性能默认关），全 App 共用。 */
val LocalAnimationEnhanced = compositionLocalOf { true }

/** 读取动画增强生效值：手动选择优先，否则按内存/核数启发式。 */
fun resolveAnimationEnhanced(context: Context,
                             settings: PlayerSettings): Boolean {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE)
        as? ActivityManager
    val totalRamMb = try {
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        if (info.totalMem > 0) info.totalMem / (1024 * 1024) else 0L
    } catch (e: Exception) {
        0L
    }
    val cores = Runtime.getRuntime().availableProcessors()
    return AnimationLogic.resolve(
        settings.animationEnhancedChoice, totalRamMb, cores)
}

private val LumeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val LumeTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun LumePlayerTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colorScheme = remember {
        // 动态配色：主色跟随系统，背景/表面/文字保持影院深色层级
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else {
            darkColorScheme(primary = Accent)
        }
        base.copy(
            background = Bg, surface = Surface1,
            surfaceVariant = Surface2,
            onBackground = TextMain, onSurface = TextMain,
            onSurfaceVariant = TextDim,
        )
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = LumeShapes,
        typography = LumeTypography,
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
 * 动画增强开时焦点放大平滑过渡，关时瞬时切换保流畅。
 * 只靠 clickable 自带的可聚焦性：再叠一层 focusable() 会形成两个
 * 焦点节点，焦点落在外层时确认键到不了 clickable、高亮也对不上。
 */
@Composable
fun Modifier.focusableClickable(onClick: () -> Unit): Modifier {
    var focused by remember { mutableStateOf(false) }
    val enhanced = LocalAnimationEnhanced.current
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1f,
        animationSpec = tween(if (enhanced) 160 else 0),
        label = "focusScale",
    )
    return this
        .scale(scale)
        .clip(RoundedCornerShape(12.dp))
        .then(if (focused) Modifier.border(2.dp, Accent, RoundedCornerShape(12.dp)) else Modifier)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .clickable(role = Role.Button) { onClick() }
}

@Composable
fun FocusableCard(modifier: Modifier = Modifier, onClick: () -> Unit,
                  content: @Composable () -> Unit) {
    Box(modifier.background(Surface1, RoundedCornerShape(16.dp)).focusableClickable(onClick)) {
        content()
    }
}

/**
 * 纯展示卡片（无点击动作）：不可聚焦，TV 遥控器焦点不会落在
 * 按了没反应的卡片上；卡片内的按钮仍各自可聚焦。
 */
@Composable
fun StaticCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.background(Surface1, RoundedCornerShape(16.dp))) {
        content()
    }
}
