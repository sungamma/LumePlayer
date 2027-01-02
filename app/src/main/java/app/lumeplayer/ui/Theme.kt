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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.lumeplayer.data.PlayerSettings

// 深色视觉层级，不用毛玻璃：纯色 + 圆角卡片 + 焦点高亮。
// Material 3 做深：动态配色取系统主色（Android 12+），背景/表面
// 保持影院深色不被壁纸色带偏；形状与排版走 M3 体系。
/** 主题模式：跟随系统 / 亮色 / 暗色（TV 盒子默认暗色）。 */
enum class ThemeMode(val label: String) {
    System("跟随系统"), Light("亮色"), Dark("暗色");

    companion object {
        fun fromStorage(raw: String?): ThemeMode = when (raw) {
            // 旧版迁移：Dynamic=动态取色深色 -> 跟随系统；Brand -> 暗色
            "Dynamic" -> System
            "Brand" -> Dark
            else -> entries.firstOrNull { it.name == raw } ?: System
        }
    }
}

/**
 * 种子色生成配色（纯逻辑，可单测）：由种子色色相派生整套
 * Material 3 风格色板——强调色取种子色并按亮/暗调整明度保对比，
 * 背景/表面带种子色调的低饱和版本，文字保证可读。
 * 预设色板与自定义选色都走这里，亮/暗模式都适用。
 */
object SeedColorLogic {
    /** 预设种子色（名称 to ARGB）。 */
    val PRESETS: List<Pair<String, Int>> = listOf(
        "品牌蓝" to 0xFF4DA3FF.toInt(),
        "青柠" to 0xFF7AC74F.toInt(),
        "薄荷" to 0xFF2EC4B6.toInt(),
        "紫罗兰" to 0xFF8B5CF6.toInt(),
        "樱粉" to 0xFFF472B6.toInt(),
        "珊瑚" to 0xFFFF6B5E.toInt(),
        "琥珀" to 0xFFF5A623.toInt(),
        "石墨" to 0xFF8A94A6.toInt(),
    )

    /** 色板 ARGB 数组：[bg, surface1, surface2, accent, textMain, textDim]，
     *  纯整数运算可单测（不依赖 Compose Color 类加载）。 */
    fun paletteArgb(seedArgb: Int, dark: Boolean): IntArray {
        val (h, sat, _) = rgbToHsl(seedArgb)
        val accentSat = sat.coerceIn(0.35f, 0.95f)
        return if (dark) intArrayOf(
            hsl(h, 0.25f, 0.06f), hsl(h, 0.22f, 0.10f),
            hsl(h, 0.20f, 0.15f), hsl(h, accentSat, 0.68f),
            hsl(h, 0.15f, 0.95f), hsl(h, 0.12f, 0.68f),
        ) else intArrayOf(
            hsl(h, 0.30f, 0.97f), hsl(h, 0.25f, 1.0f),
            hsl(h, 0.28f, 0.92f), hsl(h, accentSat, 0.42f),
            hsl(h, 0.20f, 0.12f), hsl(h, 0.12f, 0.42f),
        )
    }

    fun palette(seedArgb: Int, dark: Boolean): LumePalette {
        val a = paletteArgb(seedArgb, dark)
        return LumePalette(Color(a[0]), Color(a[1]), Color(a[2]),
            Color(a[3]), Color(a[4]), Color(a[5]))
    }

    /** 色相（0..360）生成种子色 ARGB（自定义选色滑杆用）。 */
    fun seedFromHue(hue: Float): Int =
        hsl(hue.coerceIn(0f, 360f), 0.75f, 0.55f)

    fun hueOf(argb: Int): Float = rgbToHsl(argb).first

    private fun rgbToHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        val l = (max + min) / 2f
        if (max == min) return Triple(0f, 0f, l)
        val d = max - min
        val sat = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        val h = when (max) {
            r -> ((g - b) / d + if (g < b) 6f else 0f) * 60f
            g -> ((b - r) / d + 2f) * 60f
            else -> ((r - g) / d + 4f) * 60f
        }
        return Triple(h, sat, l)
    }

    private fun hsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return (0xFF shl 24) or
            (((r + m) * 255).toInt().coerceIn(0, 255) shl 16) or
            (((g + m) * 255).toInt().coerceIn(0, 255) shl 8) or
            ((b + m) * 255).toInt().coerceIn(0, 255)
    }
}

data class LumePalette(
    val bg: Color, val surface1: Color, val surface2: Color,
    val accent: Color, val textMain: Color, val textDim: Color,
)

/**
 * 全 App 色板（快照状态）：界面各处直接读 Bg/Accent 等顶层属性，
 * 主题切换时改这里即可全 App 立即变色并触发重组。
 * 此前动态取色只进了 MaterialTheme 的 colorScheme，而界面用的
 * Accent/背景全是写死常量，所以真机完全感知不到——本次修复根因。
 */
object ThemePalette {
    var current by mutableStateOf(
        LumePalette(
            bg = Color(0xFF0B0E14), surface1 = Color(0xFF141A26),
            surface2 = Color(0xFF1C2536), accent = Color(0xFF4DA3FF),
            textMain = Color(0xFFF2F5FA), textDim = Color(0xFF9AA7BC),
        ))
}

val Bg: Color get() = ThemePalette.current.bg
val Surface1: Color get() = ThemePalette.current.surface1
val Surface2: Color get() = ThemePalette.current.surface2
val Accent: Color get() = ThemePalette.current.accent
val TextMain: Color get() = ThemePalette.current.textMain
val TextDim: Color get() = ThemePalette.current.textDim

/** 品牌蓝深色色板（TV/低版本无动态色时的回退）。 */
/** 高对比色板：纯黑底、白字、黄强调，远距离/弱视更清楚。 */
val HighContrastPalette = LumePalette(
    bg = Color(0xFF000000), surface1 = Color(0xFF101010),
    surface2 = Color(0xFF1E1E1E), accent = Color(0xFFFFD600),
    textMain = Color(0xFFFFFFFF), textDim = Color(0xFFE0E0E0),
)

val BrandPalette = LumePalette(
    bg = Color(0xFF0B0E14), surface1 = Color(0xFF141A26),
    surface2 = Color(0xFF1C2536), accent = Color(0xFF4DA3FF),
    textMain = Color(0xFFF2F5FA), textDim = Color(0xFF9AA7BC),
)

/** 「动画增强」生效值（设置开关 + 低性能默认关），全 App 共用。 */
val LocalAnimationEnhanced = compositionLocalOf { true }

/** 读取动画增强生效值：手动选择优先，否则按内存/核数启发式。 */
fun resolveAnimationEnhanced(context: Context,
                             settings: PlayerSettings): Boolean {
    val (totalRamMb, cores) = deviceRamCores(context)
    return AnimationLogic.resolve(
        settings.animationEnhancedChoice, totalRamMb, cores)
}

/** 设备总内存 MB 与核数（动画增强/玻璃模糊低性能判定共用）。 */
fun deviceRamCores(context: Context): Pair<Long, Int> {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE)
        as? ActivityManager
    val totalRamMb = try {
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        if (info.totalMem > 0) info.totalMem / (1024 * 1024) else 0L
    } catch (e: Exception) {
        0L
    }
    return totalRamMb to Runtime.getRuntime().availableProcessors()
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
fun LumePlayerTheme(mode: ThemeMode = ThemeMode.System,
                    dynamicColor: Boolean = true,
                    seedColor: Int = 0,
                    highContrast: Boolean = false,
                    content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    // 亮/暗判定：TV 盒子默认暗色（跟随系统也按暗色，电视场景）；
    // 手机跟随系统深色模式。动态取色：开关开且未自选种子色且
    // Android 12+ 且非 TV 时跟随壁纸；自选种子色生成整套配色；
    // 都没有则品牌蓝。色板进全 App 快照状态，界面各处立即变色
    // （此前动态色只进 MaterialTheme、界面读写死常量，感知不到）。
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val dark = when {
        isTv -> mode != ThemeMode.Light
        mode == ThemeMode.Dark -> true
        mode == ThemeMode.Light -> false
        else -> systemDark
    }
    val dynamicAvailable = dynamicColor && seedColor == 0 && !isTv &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = remember(mode, dynamicColor, seedColor, dark,
        dynamicAvailable, highContrast) {
        when {
            highContrast -> darkColorScheme(
                primary = HighContrastPalette.accent,
                background = HighContrastPalette.bg,
                surface = HighContrastPalette.surface1,
                surfaceVariant = HighContrastPalette.surface2,
                onBackground = HighContrastPalette.textMain,
                onSurface = HighContrastPalette.textMain,
                onSurfaceVariant = HighContrastPalette.textDim,
            )
            dynamicAvailable && dark -> dynamicDarkColorScheme(context)
            dynamicAvailable -> dynamicLightColorScheme(context)
            seedColor != 0 -> {
                val pal = SeedColorLogic.palette(seedColor, dark)
                if (dark) darkColorScheme(
                    primary = pal.accent, background = pal.bg,
                    surface = pal.surface1,
                    surfaceVariant = pal.surface2,
                    onBackground = pal.textMain, onSurface = pal.textMain,
                    onSurfaceVariant = pal.textDim,
                ) else lightColorScheme(
                    primary = pal.accent, background = pal.bg,
                    surface = pal.surface1,
                    surfaceVariant = pal.surface2,
                    onBackground = pal.textMain, onSurface = pal.textMain,
                    onSurfaceVariant = pal.textDim,
                )
            }
            dark -> darkColorScheme(primary = BrandPalette.accent)
            else -> lightColorScheme(primary = BrandPalette.accent)
        }
    }
    androidx.compose.runtime.SideEffect {
        ThemePalette.current = when {
            highContrast -> HighContrastPalette
            seedColor != 0 -> SeedColorLogic.palette(seedColor, dark)
            dynamicAvailable -> LumePalette(
                bg = colorScheme.background,
                surface1 = colorScheme.surfaceContainerLow,
                surface2 = colorScheme.surfaceContainerHigh,
                accent = colorScheme.primary,
                textMain = colorScheme.onBackground,
                textDim = colorScheme.onSurfaceVariant,
            )
            dark -> BrandPalette
            else -> SeedColorLogic.palette(0xFF4DA3FF.toInt(),
                dark = false)
        }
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
fun Modifier.focusableClickable(onLongClick: (() -> Unit)? = null,
                                onFocused: (() -> Unit)? = null,
                                shape: Shape = RoundedCornerShape(16.dp),
                                onClick: () -> Unit): Modifier =
    focusableClickableImpl(onClick, scaleOnFocus = true,
        onLongClick = onLongClick, onFocused = onFocused, shape = shape)

/** 不放大版（首页轮播大图用，放大易闪/跳版），只描边+阴影。 */
@Composable
fun Modifier.focusableClickableNoScale(onLongClick: (() -> Unit)? = null,
                                       onFocused: (() -> Unit)? = null,
                                       shape: Shape = RoundedCornerShape(16.dp),
                                       onClick: () -> Unit): Modifier =
    focusableClickableImpl(onClick, scaleOnFocus = false,
        onLongClick = onLongClick, onFocused = onFocused, shape = shape)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.focusableClickableImpl(onClick: () -> Unit,
                                            scaleOnFocus: Boolean,
                                            onLongClick: (() -> Unit)? = null,
                                            onFocused: (() -> Unit)? = null,
                                            shape: Shape = RoundedCornerShape(16.dp)): Modifier {
    var focused by remember { mutableStateOf(false) }
    val enhanced = LocalAnimationEnhanced.current
    val scale by animateFloatAsState(
        targetValue = if (focused && scaleOnFocus) 1.10f else 1f,
        animationSpec = tween(if (enhanced) 160 else 0),
        label = "focusScale",
    )
    // 焦点全覆盖强样式（wei 真机反馈：选中/未选中几乎没区别、
    // 圆形暂停按钮里套方形色块、设置页焦点移动奇怪）：
    // 形状跟随控件本身（圆按钮圆形描边、海报 16dp 圆角），不再
    // 一律套 12dp 圆角矩形；4dp 主文字色粗边框（与选中态的
    // 强调色填充明确区分）+ 放大 + 阴影 + 强调色底色叠层，
    // 远距离一眼看出焦点在哪，动画增强关时瞬时切换同样醒目。
    // 不 clip 内容：卡片含海报下标题/年份时，16dp 圆角会裁掉
    // 首字（如 2026 显示成 ?026、GitHub 的 G 被裁）。焦点底色/
    // 边框/阴影本身已按 shape 绘制，图片卡另有自己的 clip。
    return this
        .scale(scale)
        .then(if (focused) Modifier.shadow(16.dp, shape) else Modifier)
        .then(if (focused) Modifier
            .background(Accent.copy(alpha = 0.18f), shape)
            .border(4.dp, TextMain, shape) else Modifier)
        .onFocusChanged {
            focused = it.isFocused || it.hasFocus
            if (it.isFocused) onFocused?.invoke()
        }
        .then(if (onLongClick != null) {
            // 长按快捷菜单：手机长按走 combinedClickable；TV 长按确认键
            // 靠按键重复事件判定（repeatCount>=1），触发后吞掉松开事件，
            // 避免长按松手又误触发普通点击。菜单键也可直接打开。
            var longFired by remember { mutableStateOf(false) }
            Modifier.onPreviewKeyEvent { event ->
                val isConfirm = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter || event.key == Key.NumPadEnter
                when {
                    event.key == Key.Menu &&
                        event.type == KeyEventType.KeyDown -> {
                        onLongClick(); true
                    }
                    isConfirm && event.type == KeyEventType.KeyDown &&
                        event.nativeKeyEvent.repeatCount >= 1 -> {
                        if (!longFired) { longFired = true; onLongClick() }
                        true
                    }
                    isConfirm && event.type == KeyEventType.KeyUp &&
                        longFired -> { longFired = false; true }
                    else -> false
                }
            }.combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                // 不用默认涟漪/焦点状态层：它按矩形边界绘制，
                // 圆按钮里会透出方形色块（wei TV 真机反馈复发）；
                // 焦点反馈由上面的形状跟随粗边框+放大+阴影提供
                indication = null,
                role = Role.Button,
                onLongClick = onLongClick) { onClick() }
        } else {
            Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, role = Role.Button) { onClick() }
        })
}

/**
 * TV 焦点整卡放大：框+图+文字一起 scale 并浮出阴影、置于邻卡
 * 之上（wei 真机反馈：只有图像变大、框子没变大，没有浮出感）。
 * 挂在卡片最外层（包含标题文字的 Column/Box），内层点击改用
 * focusableClickableNoScale 只留粗边框，避免双重放大。
 * 动画增强关时瞬时放大仍保留，不丢焦点可见性。
 */
@Composable
fun Modifier.focusWholeCard(shape: Shape = RoundedCornerShape(16.dp)): Modifier {
    var focused by remember { mutableStateOf(false) }
    val enhanced = LocalAnimationEnhanced.current
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.12f else 1f,
        animationSpec = tween(if (enhanced) 160 else 0),
        label = "focusWholeCardScale",
    )
    return this
        .zIndex(if (focused) 1f else 0f)
        .scale(scale)
        .then(if (focused) Modifier.shadow(24.dp, shape) else Modifier)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
}

@Composable
fun FocusableCard(modifier: Modifier = Modifier, onClick: () -> Unit,
                  onLongClick: (() -> Unit)? = null,
                  onFocused: (() -> Unit)? = null,
                  content: @Composable () -> Unit) {
    Box(modifier.focusWholeCard()
        .background(Surface1, RoundedCornerShape(16.dp))
        .focusableClickableNoScale(onLongClick, onFocused,
            onClick = onClick)) {
        content()
    }
}

/**
 * 给自带聚焦的控件（Button/TextButton 等）加 TV 可见焦点：
 * 聚焦时 4dp 主文字色粗描边 + 放大 + 阴影 + 底色，与选中态
 * 强调色填充区分，远距离也看得清焦点在哪。
 * 只叠描边不叠 focusable()，不产生第二个焦点节点。
 */
@Composable
fun Modifier.tvFocusHighlight(
    shape: Shape = RoundedCornerShape(28.dp),
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val enhanced = LocalAnimationEnhanced.current
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.08f else 1f,
        animationSpec = tween(if (enhanced) 160 else 0),
        label = "tvFocusScale",
    )
    return this
        .scale(scale)
        .then(if (focused) Modifier.shadow(16.dp, shape)
            .background(Accent.copy(alpha = 0.18f), shape)
            .border(4.dp, TextMain, shape) else Modifier)
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
}

/**
 * 表单输入框统一配色：文字/标签/边框全走当前色板，
 * 亮色主题下不用默认浅色文字，对比度足够；聚焦边框强调色加粗感。
 */
/** 全局输入框统一圆角，所有 OutlinedTextField 都用它。 */
val LumeTextFieldShape = RoundedCornerShape(16.dp)

@Composable
fun lumeTextFieldColors(): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = TextMain,
        unfocusedTextColor = TextMain,
        focusedLabelColor = Accent,
        unfocusedLabelColor = TextDim,
        focusedBorderColor = Accent,
        unfocusedBorderColor = TextDim,
        focusedPlaceholderColor = TextDim,
        unfocusedPlaceholderColor = TextDim,
        cursorColor = Accent,
        focusedContainerColor = Surface1.copy(alpha = 0.55f),
        unfocusedContainerColor = Surface1.copy(alpha = 0.55f),
    )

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
