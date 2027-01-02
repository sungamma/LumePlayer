package app.lumeplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass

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
/** 界面风格三档（设置→外观与动画→界面风格，显眼入口）：
 *  原始=纯色界面无半透明无高光描边；轻量=半透明玻璃质感；
 *  真玻璃=Haze 实时背景模糊（降级条件见 GlassLogic）。 */
enum class InterfaceStyle(val label: String, val desc: String) {
    Original("原始界面", "纯色界面，无半透明、无高光描边，恢复玻璃特效前的样子"),
    LightGlass("轻量玻璃", "半透明染色+高光描边+渐变高光，全设备流畅"),
    TrueGlass("真玻璃", "实时模糊背景，海报墙透导航、弹窗透背景；" +
        "低性能/Android 11 以下/动画增强关自动降级轻量玻璃"),
    LiquidGlass("液态玻璃", "实验折射+模糊+光照，边缘折射背景；" +
        "高性能设备开启，低性能/盒子/Android 11 以下/" +
        "动画增强关自动降级真玻璃或轻量玻璃");

    companion object {
        fun fromStorage(raw: String?): InterfaceStyle =
            entries.firstOrNull { it.name == raw } ?: TrueGlass
    }
}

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
     * 实时模糊是否生效：只有「真玻璃」档才模糊；动画增强关、
     * API<31、低性能设备一律降级轻量玻璃（保盒子流畅）。
     */
    fun resolveBlurEnabled(style: InterfaceStyle,
                           animationEnhanced: Boolean,
                           sdkInt: Int, totalRamMb: Long,
                           cores: Int): Boolean {
        if (style != InterfaceStyle.TrueGlass &&
            style != InterfaceStyle.LiquidGlass) return false
        if (!animationEnhanced) return false
        if (sdkInt < MIN_BLUR_SDK) return false
        if (isLowPerformance(totalRamMb, cores)) return false
        return true
    }

    /** 液态玻璃折射是否生效：液态档 + 与真玻璃相同降级条件
     *  （低性能/盒子/API<31/动画增强关降级，不开折射）。 */
    fun resolveLiquidEnabled(style: InterfaceStyle,
                             animationEnhanced: Boolean,
                             sdkInt: Int, totalRamMb: Long,
                             cores: Int): Boolean =
        style == InterfaceStyle.LiquidGlass &&
            resolveBlurEnabled(style, animationEnhanced, sdkInt,
                totalRamMb, cores)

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

/** 当前界面风格（原始/轻量/真玻璃），全 App 共用。 */
val LocalInterfaceStyle = compositionLocalOf { InterfaceStyle.TrueGlass }

/** 实时模糊生效值（真/液态玻璃档+降级判定后），全 App 共用。 */
val LocalGlassBlurEnabled = compositionLocalOf { false }

/** 液态玻璃折射生效值（液态档+降级判定后）。 */
val LocalGlassLiquidEnabled = compositionLocalOf { false }

/** Haze 背景捕获状态（壳层内容区 hazeSource，导航/弹窗
 *  hazeEffect 采样）；模糊未生效时为 null，走轻量玻璃。 */
val LocalGlassHazeState = compositionLocalOf<HazeState?> { null }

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
                          forceDark: Boolean = false,
                          originalSolid: Boolean = true): Modifier {
    if (LocalInterfaceStyle.current == InterfaceStyle.Original) {
        // 原始界面：纯色无半透明无描边高光无阴影（播放控制层
        // 传 originalSolid=false 恢复 v0.7.2 的半透明黑按钮）
        // 不 clip 内容防圆角裁字，背景本身按 shape 绘制
        return this.background(
            tint.copy(alpha = if (originalSolid) 1f else alpha), shape)
    }
    val highlight = glassHighlight(forceDark = forceDark)
    val topSheen = if (forceDark ||
        GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.45f)
    }
    // 圆形小按钮不加阴影：阴影被圆形裁剪后会在按钮内透出
    // 八边形色块（wei 真机反馈收藏等图标里有色块）
    return this
        .shadow(if (shape == CircleShape) 0.dp else shadowDp, shape)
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
                      forceDark: Boolean = false,
                      originalSolid: Boolean = true): Modifier {
    if (LocalInterfaceStyle.current == InterfaceStyle.Original) {
        return this.background(
            (if (originalSolid) Surface1 else tint)
                .copy(alpha = if (originalSolid) 1f else alpha))
    }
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
    if (LocalInterfaceStyle.current == InterfaceStyle.Original) {
        return this.background(Surface1)
    }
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
    val blurEnabled = LocalGlassBlurEnabled.current
    val hazeState = LocalGlassHazeState.current
    val original = LocalInterfaceStyle.current ==
        InterfaceStyle.Original
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        // 弹窗内容统一：标题 20sp 半粗、正文 15sp，颜色走色板
        title = title?.let { t ->
            { CompositionLocalProvider(
                LocalContentColor provides TextMain,
                LocalTextStyle provides TextStyle(
                    color = TextMain, fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold)) { t() } }
        },
        text = text?.let { t ->
            { CompositionLocalProvider(
                LocalContentColor provides TextMain,
                LocalTextStyle provides TextStyle(
                    color = TextMain, fontSize = 15.sp,
                    lineHeight = 22.sp)) { t() } }
        },
        modifier = modifier
            .then(if (original) Modifier
                else Modifier.shadow(16.dp, shape))
            // 不 clip 弹窗内容，28dp 大圆角易裁标题/正文首字
            .then(if (blurEnabled && hazeState != null) {
                // 实时模糊透背景：染色跟随动态取色，半径固定不动画
                Modifier.glassEffectLayer(hazeState, shape)
            } else Modifier)
            .then(if (original) Modifier
                else Modifier.border(1.dp, glassHighlight(0.40f), shape)),
        shape = shape,
        containerColor = when {
            original -> Surface1
            blurEnabled && hazeState != null -> Color.Transparent
            else -> glassTint().copy(alpha = GlassLogic.DIALOG_ALPHA)
        },
        titleContentColor = TextMain,
        textContentColor = TextMain,
        tonalElevation = 0.dp,
    )
}

/**
 * 玻璃效果层：液态档用 Haze Glass 实验折射（regular 样式 +
 * 染色跟随动态取色 + 形状跟随容器），真玻璃档用 Haze Blur
 * 实时模糊（固定 24dp 半径不动画）。降级判定在壳层完成，
 * 这里只按生效值选效果；每屏只给导航/弹窗各一层。
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.glassEffectLayer(hazeState: HazeState,
                              shape: RoundedCornerShape): Modifier {
    val tint = glassTint()
    return if (LocalGlassLiquidEnabled.current) {
        this.hazeGlass(
            input = HazeInput.Sources(hazeState),
            style = GlassStyle.regular.then {
                shape(shape)
                backgroundColor(tint)
                tint(tint.copy(alpha = GlassLogic.BLUR_TINT_ALPHA))
            },
        )
    } else {
        this.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = HazeBlurStyle {
                backgroundColor(tint)
                colorEffects(listOf(HazeColorEffect.tint(
                    tint.copy(alpha = GlassLogic.BLUR_TINT_ALPHA))))
                blurRadius(GlassLogic.BLUR_RADIUS_DP.dp)
                noiseFactor(0.04f)
                fallbackColorEffect(HazeColorEffect.tint(
                    tint.copy(alpha = GlassLogic.DIALOG_ALPHA)))
            },
        )
    }
}

/**
 * 玻璃横条（模糊版）：实时模糊开启时采样内容区背景模糊
 * （海报墙透导航），否则回退轻量 glassBar。每屏只给底部
 * 叠层这一层，不给列表项模糊。
 */
@Composable
fun Modifier.glassBlurBar(): Modifier {
    val blurEnabled = LocalGlassBlurEnabled.current
    val hazeState = LocalGlassHazeState.current
    if (!blurEnabled || hazeState == null) return glassBar()
    val highlight = glassHighlight(0.45f)
    val topSheen = if (GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.40f)
    }
    return this
        .shadow(12.dp)
        .glassEffectLayer(hazeState, RoundedCornerShape(0.dp))
        .background(Brush.verticalGradient(listOf(
            topSheen, Color.Transparent)))
        .drawBehind {
            drawLine(highlight, Offset(0f, 0.5f),
                Offset(size.width, 0.5f), strokeWidth = 1f)
        }
}

/** 玻璃侧栏（模糊版）：同横条，TV 侧栏一层模糊。 */
@Composable
fun Modifier.glassBlurSideBar(): Modifier {
    val blurEnabled = LocalGlassBlurEnabled.current
    val hazeState = LocalGlassHazeState.current
    if (!blurEnabled || hazeState == null) return glassSideBar()
    val highlight = glassHighlight(0.45f)
    val sheen = if (GlassLogic.isDarkArgb(colorToArgb(Bg))) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.38f)
    }
    return this
        .shadow(12.dp)
        .glassEffectLayer(hazeState, RoundedCornerShape(0.dp))
        .background(Brush.verticalGradient(listOf(
            sheen, Color.Transparent)))
        .drawBehind {
            drawLine(highlight, Offset(size.width - 0.5f, 0f),
                Offset(size.width - 0.5f, size.height), strokeWidth = 1f)
        }
}
