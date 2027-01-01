package app.lumeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 玻璃特效（wei 批准轻量+实时模糊一起做）：
 * - 轻量版（全设备）：半透明染色 + 1dp 高光描边 + 柔和阴影 +
 *   顶部渐变高光模拟玻璃，不做实时模糊，滚动/焦点零额外开销；
 * - 玻璃版（v0.7.4 起，Haze 实时背景模糊）：只给导航/弹窗这类
 *   每屏 1-2 层的大面积浮层，绝不给列表项/整屏模糊、不动画
 *   模糊半径；低性能/API<31/动画增强关自动降级回轻量版。
 * 染色跟随当前色板（动态取色/自选种子色生成的 Surface/Accent），
 * 文字仍用 TextMain/TextDim，容器不透明度保证对比度；
 * TV 强焦点（4dp 粗边框+放大+阴影，见 Theme.kt）叠在玻璃之上，
 * 不被玻璃描边盖住。
 */
object GlassLogic {

    /** 实时模糊最低 API（Android 12，RenderEffect 硬件模糊）。 */
    const val MIN_BLUR_SDK = 31

    /** 导航/弹窗玻璃容器不透明度：透背景但文字对比度足够。 */
    const val BAR_ALPHA = 0.82f
    const val DIALOG_ALPHA = 0.88f
    /** 播放控制层压在画面上：更透，画面透出来但白字可读。 */
    const val PLAYER_BAR_ALPHA = 0.42f
    const val PLAYER_BUTTON_ALPHA = 0.45f
    /** 详情图标行未选中按钮。 */
    const val ICON_BUTTON_ALPHA = 0.72f
    /** 实时模糊开启时染色更淡，靠模糊本身保可读性。 */
    const val BLUR_TINT_ALPHA = 0.55f
    const val BLUR_RADIUS_DP = 24

    /** 低性能判定与「动画增强」共用同一启发式（≤3GB 或
     *  ≤4GB 且少核，见 AnimationLogic）。 */
    fun isLowPerformance(totalRamMb: Long, cores: Int): Boolean =
        !AnimationLogic.defaultEnabled(totalRamMb, cores)

    /**
     * 实时模糊是否生效：开关默认跟随动画增强（没选过时动画增强
     * 开就开）；但动画增强关、API<31、低性能设备一律降级轻量版，
     * 手动开也不能越过（保盒子流畅，wei 要求）。
     */
    fun resolveBlurEnabled(choice: Boolean?, animationEnhanced: Boolean,
                           sdkInt: Int, totalRamMb: Long,
                           cores: Int): Boolean {
        if (choice == false) return false
        if (!animationEnhanced) return false
        if (sdkInt < MIN_BLUR_SDK) return false
        if (isLowPerformance(totalRamMb, cores)) return false
        return true
    }

    /** 两个 ARGB 按比例混合（ratio=0 全 base，1 全 over），
     *  玻璃染色把强调色掺进表面色，跟随动态取色/氛围色。 */
    fun mixArgb(base: Int, over: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        fun ch(shift: Int): Int {
            val b = (base shr shift) and 0xFF
            val o = (over shr shift) and 0xFF
            return (b + (o - b) * r).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or
            (ch(8) shl 8) or ch(0)
    }

    /** 背景是否暗色（决定高光描边用白还是黑）。 */
    fun isDarkArgb(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000 < 128
    }
}

/** 实时模糊生效值（设置开关+降级判定后），全 App 共用。 */
val LocalGlassBlurEnabled = compositionLocalOf { false }

/**
 * 底部玻璃导航叠在内容之上时，滚动列表底部要留的内边距
 * （手机=导航/迷你条高度，TV 侧栏不占底部=0），
 * 保证最后一项能滚到导航上方不被遮住、点得到。
 */
val LocalGlassBottomInset = compositionLocalOf { 0.dp }

/** 玻璃染色：表面色掺 12% 强调色，跟随动态取色/种子色。 */
@Composable
fun glassTint(): Color {
    val mixed = GlassLogic.mixArgb(
        colorToArgb(Surface1), colorToArgb(Accent), 0.12f)
    return Color(mixed)
}

private fun colorToArgb(c: Color): Int =
    (0xFF shl 24) or ((c.red * 255).toInt() shl 16) or
        ((c.green * 255).toInt() shl 8) or (c.blue * 255).toInt()

/** 高光描边色：暗色主题白高光，亮色主题黑细边。 */
@Composable
fun glassHighlight(alpha: Float = 0.35f,
                   forceDark: Boolean = false): Color =
    if (forceDark || GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = alpha)
    } else {
        Color.Black.copy(alpha = alpha * 0.45f)
    }

/**
 * 轻量玻璃表面：柔和阴影 + 半透明渐变染色（上亮下暗）+
 * 顶部渐变高光 + 1dp 高光描边。形状跟随控件（圆形按钮
 * 圆形描边），焦点强样式叠加在它之后绘制，不受影响。
 */
@Composable
fun Modifier.glassSurface(shape: Shape, tint: Color = glassTint(),
                          alpha: Float = GlassLogic.BAR_ALPHA,
                          shadowDp: Dp = 8.dp,
                          forceDark: Boolean = false): Modifier {
    val highlight = glassHighlight(forceDark = forceDark)
    val topSheen = if (forceDark ||
        GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.45f)
    }
    return this
        .shadow(shadowDp, shape)
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(
                tint.copy(alpha = (alpha + 0.08f).coerceAtMost(1f)),
                tint.copy(alpha = (alpha - 0.10f).coerceAtLeast(0f)),
            )), shape)
        .background(
            Brush.verticalGradient(listOf(
                topSheen, Color.Transparent)), shape)
        .border(1.dp, highlight, shape)
}

/**
 * 玻璃横条（底部导航/迷你条/播放控制条）：矩形半透明渐变 +
 * 顶部 1dp 高光线 + 柔和阴影，内容在它之上正常绘制。
 */
@Composable
fun Modifier.glassBar(tint: Color = glassTint(),
                      alpha: Float = GlassLogic.BAR_ALPHA,
                      forceDark: Boolean = false): Modifier {
    val highlight = glassHighlight(0.45f, forceDark)
    val topSheen = if (forceDark ||
        GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.40f)
    }
    return this
        .shadow(12.dp)
        .background(Brush.verticalGradient(listOf(
            tint.copy(alpha = (alpha + 0.06f).coerceAtMost(1f)),
            tint.copy(alpha = (alpha - 0.08f).coerceAtLeast(0f)),
        )))
        .background(Brush.verticalGradient(listOf(
            topSheen, Color.Transparent)))
        .drawBehind {
            drawLine(highlight, Offset(0f, 0.5f),
                Offset(size.width, 0.5f), strokeWidth = 1f)
        }
}

/** 玻璃侧栏（TV）：同横条材质，高光线在右侧。 */
@Composable
fun Modifier.glassSideBar(tint: Color = glassTint(),
                          alpha: Float = GlassLogic.BAR_ALPHA): Modifier {
    val highlight = glassHighlight(0.45f)
    val sheen = if (GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.38f)
    }
    return this
        .shadow(12.dp)
        .background(Brush.horizontalGradient(listOf(
            tint.copy(alpha = (alpha + 0.06f).coerceAtMost(1f)),
            tint.copy(alpha = (alpha - 0.08f).coerceAtLeast(0f)),
        )))
        .background(Brush.verticalGradient(listOf(
            sheen, Color.Transparent)))
        .drawBehind {
            drawLine(highlight, Offset(size.width - 0.5f, 0f),
                Offset(size.width - 0.5f, size.height), strokeWidth = 1f)
        }
}

/**
 * 玻璃弹窗：统一替代各处 AlertDialog——半透明玻璃容器
 * （透出压暗的背景）+ 1dp 高光描边 + 大圆角，标题/正文/
 * 按钮配色走当前色板保证对比度；实时模糊开启时由
 * GlassBlurDialog（v0.7.4）接管做背景模糊。
 * 签名与本项目用到的 AlertDialog 子集一致，逐处替换即可。
 */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(28.dp)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        title = title?.let { t ->
            { CompositionLocalProvider(
                LocalContentColor provides TextMain) { t() } }
        },
        text = text?.let { t ->
            { CompositionLocalProvider(
                LocalContentColor provides TextMain) { t() } }
        },
        modifier = modifier
            .shadow(16.dp, shape)
            .border(1.dp, glassHighlight(0.40f), shape),
        shape = shape,
        containerColor = glassTint()
            .copy(alpha = GlassLogic.DIALOG_ALPHA),
        titleContentColor = TextMain,
        textContentColor = TextMain,
        tonalElevation = 0.dp,
    )
}
