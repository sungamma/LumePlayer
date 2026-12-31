package app.lumeplayer.ui

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.lumeplayer.data.MediaItem
import java.util.Calendar
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * 待机海报墙屏保（A11）桥：MainActivity 在 dispatchKeyEvent /
 * dispatchTouchEvent 最外层把全部按键/触摸先过这里——
 * - 任意操作重置闲置计时（滑动中、长按中都不算闲置）；
 * - 屏保显示时任意按键/触摸退出，且退出那一下被吞掉，
 *   不会顺手点开原界面海报、不会顺手退一页，焦点原样保留
 *   （覆盖层本身不抢焦点，底下界面不重组不销毁）；
 * - 音量键退出但放行，照常调音量。
 * 同一时刻只有一个宿主，单例足够（同 PipBridge 模式）。
 */
object ScreensaverBridge {
    /** 屏保当前是否显示（宿主提供）。 */
    @Volatile var isShowing: () -> Boolean = { false }

    /** 任意用户操作（重置闲置计时）。 */
    @Volatile var onInteraction: () -> Unit = {}

    /** 请求退出屏保（宿主关闭覆盖层并重置计时）。 */
    @Volatile var onExitRequest: () -> Unit = {}

    /** 退出按键还没抬起的键码，其抬起/长按重复要吞掉。 */
    private var heldExitKeyCode = KeyEvent.KEYCODE_UNKNOWN

    /** 退出触摸流还没结束（按下已退出，整串手势吞掉）。 */
    private var swallowingTouchStream = false

    fun reset() {
        isShowing = { false }
        onInteraction = {}
        onExitRequest = {}
        heldExitKeyCode = KeyEvent.KEYCODE_UNKNOWN
        swallowingTouchStream = false
    }

    /** 返回 true 表示吞掉这次按键，不再分发给界面。 */
    fun handleKeyEvent(event: KeyEvent): Boolean {
        val keyDown = event.action == KeyEvent.ACTION_DOWN
        val keyUp = event.action == KeyEvent.ACTION_UP
        if (!keyDown && !keyUp) return false
        if (keyDown) onInteraction()
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        val action = ScreensaverLogic.keyAction(
            showing = isShowing(),
            keyDown = keyDown,
            isVolumeKey = isVolumeKey,
            swallowKeyUpPending = keyUp &&
                event.keyCode == heldExitKeyCode,
            heldExitKeyRepeat = keyDown && event.repeatCount > 0 &&
                event.keyCode == heldExitKeyCode,
        )
        return when (action) {
            ScreensaverKeyAction.Pass -> false
            ScreensaverKeyAction.PassAndExit -> {
                onExitRequest()
                false
            }
            ScreensaverKeyAction.ConsumeAndExit -> {
                heldExitKeyCode = event.keyCode
                onExitRequest()
                true
            }
            ScreensaverKeyAction.ConsumeOnly -> {
                if (keyUp) heldExitKeyCode = KeyEvent.KEYCODE_UNKNOWN
                true
            }
        }
    }

    /** 返回 true 表示吞掉这次触摸，不再分发给界面。 */
    fun handleTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                onInteraction()
                if (isShowing()) {
                    swallowingTouchStream = true
                    onExitRequest()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> onInteraction()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (swallowingTouchStream) {
                    swallowingTouchStream = false
                    return true
                }
            }
            else -> if (swallowingTouchStream) return true
        }
        return swallowingTouchStream
    }
}

/** 闲置计时持有者：普通字段不进快照，触摸滑动连发不触发重组。 */
private class IdleTracker {
    @Volatile var lastInteractionMs: Long = SystemClock.elapsedRealtime()
    fun touch() {
        lastInteractionMs = SystemClock.elapsedRealtime()
    }
}

/**
 * 屏保宿主：闲置计时 + 触发/退出 + 海报池加载 + 覆盖层。
 * 放在导航层最外层（登录后），覆盖当前页面但不销毁它，
 * 退出即回原界面、焦点不丢。
 *
 * @param timeoutMinutes 生效档位（0=关，见 ScreensaverLogic）。
 * @param blocked 播放中（视频/投屏页、音乐播放中）为 true，
 *   期间不触发且计时清零，播完退出播放页重新开始计时，
 *   不会刚退出来就立刻进屏保。
 * @param previewTick 设置页「立即预览」每点一次 +1，强制显示
 *   （档位关闭时也能预览）。
 */
@Composable
fun ScreensaverHost(hub: ServerHub, isTv: Boolean,
                    timeoutMinutes: Int, blocked: Boolean,
                    animationEnhanced: Boolean, previewTick: Int) {
    val context = LocalContext.current
    val tracker = remember { IdleTracker() }
    val showingState = remember { mutableStateOf(false) }
    var showing by showingState
    var foreground by remember { mutableStateOf(true) }
    var pool by remember { mutableStateOf<List<ScreensaverPoster>>(
        emptyList()) }
    var poolLoadedAtMs by remember { mutableStateOf(0L) }

    DisposableEffect(Unit) {
        ScreensaverBridge.isShowing = { showingState.value }
        ScreensaverBridge.onInteraction = { tracker.touch() }
        ScreensaverBridge.onExitRequest = {
            showingState.value = false
            tracker.touch()
        }
        onDispose { ScreensaverBridge.reset() }
    }

    // 切后台退出屏保并停计时；回前台重新计时，不会一回来就触发
    DisposableEffect(context) {
        val activity = context as? ComponentActivity
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    foreground = false
                    showingState.value = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    foreground = true
                    tracker.touch()
                }
                else -> Unit
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    // 屏保显示期间保持屏幕常亮，免得系统息屏/系统屏保抢先
    DisposableEffect(showing, context) {
        val window = (context as? ComponentActivity)?.window
        if (showing) {
            window?.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (showing) {
                window?.clearFlags(
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    LaunchedEffect(previewTick) {
        if (previewTick > 0 && !blocked) showing = true
    }

    // 闲置计时：每秒检查；被阻断/显示中/关闭/后台时持续清零，
    // 阻断解除后从头计时
    LaunchedEffect(timeoutMinutes, blocked, showing, foreground) {
        while (true) {
            delay(1_000)
            val now = SystemClock.elapsedRealtime()
            val hardBlocked = blocked || showing || !foreground
            if (timeoutMinutes <= 0 || hardBlocked) {
                tracker.lastInteractionMs = now
            } else if (ScreensaverLogic.shouldTrigger(
                    now, tracker.lastInteractionMs,
                    timeoutMinutes, blocked = false)) {
                showing = true
            }
        }
    }

    // 进入屏保时拉海报池（随机+收藏，聚合多服务器合并）；
    // 池子还新鲜就复用，拉失败保留旧池，空池降级纯时钟
    LaunchedEffect(showing, hub) {
        if (!showing) return@LaunchedEffect
        val now = SystemClock.elapsedRealtime()
        if (pool.isNotEmpty() &&
            now - poolLoadedAtMs < ScreensaverLogic.POOL_FRESH_MS) {
            return@LaunchedEffect
        }
        val loaded = loadScreensaverPool(hub)
        if (loaded.isNotEmpty()) {
            pool = loaded
            poolLoadedAtMs = SystemClock.elapsedRealtime()
        }
    }

    if (showing) {
        ScreensaverOverlay(pool, isTv, animationEnhanced)
    }
}

/** 海报池：每台可见服务器随机 36 + 收藏 20，空了再退到最新添加。 */
private suspend fun loadScreensaverPool(
    hub: ServerHub): List<ScreensaverPoster> {
    suspend fun fetch(block: suspend (app.lumeplayer.data.EmbyApi) ->
            List<MediaItem>): List<MediaItem> = coroutineScope {
        hub.visibleAccounts.map { account ->
            async {
                runCatching { block(hub.apiFor(account.key)) }
                    .getOrDefault(emptyList())
            }
        }.flatMap { it.await() }
    }
    var items = fetch { it.randomItems(36) } + fetch { it.favoriteItems(20) }
    if (items.isEmpty()) items = fetch { it.latestItems(null, 24) }
    val posters = items.mapNotNull { item ->
        // 没竖海报 tag 就不拼地址，免得发注定 404 的请求
        if (item.primaryImageTag == null) return@mapNotNull null
        val api = hub.apiFor(item)
        val posterUrl = api.imageUrl(item, "Primary", 400)
            ?: return@mapNotNull null
        ScreensaverPoster(
            key = item.serverKey + "|" + item.id,
            title = item.name,
            posterUrl = posterUrl,
            backdropUrl = if (item.backdropImageTag != null) {
                api.imageUrl(item, "Backdrop", 1280)
            } else null,
            blurHash = item.primaryBlurHash,
            year = item.productionYear,
            rating = item.communityRating,
        )
    }
    return ScreensaverLogic.preparePool(posters)
}

/**
 * 屏保覆盖层：精选背景图（动画增强时）+ 海报墙缓慢漂移 +
 * 格子轮播换图 + 精选标题 + 大时钟。覆盖层不放任何可聚焦
 * 控件、不拦截输入（退出由 MainActivity 层吞键处理），
 * 底下界面的焦点原样保留。低性能（动画增强关）降级：
 * 无背景层、无漂移、换格直接切换且间隔更长。
 */
@Composable
private fun ScreensaverOverlay(pool: List<ScreensaverPoster>,
                               isTv: Boolean,
                               animationEnhanced: Boolean) {
    BoxWithConstraints(
        Modifier.fillMaxSize().zIndex(10f).background(Color.Black)) {
        val widthDp = maxWidth.value.toInt()
        val heightDp = maxHeight.value.toInt()
        val columns = ScreensaverLogic.columnsFor(widthDp)
        val cellCount = ScreensaverLogic.cellCount(widthDp, heightDp)

        var wall by remember(pool, cellCount) {
            mutableStateOf(ScreensaverLogic.pickWall(pool, cellCount))
        }
        var tick by remember { mutableIntStateOf(0) }
        LaunchedEffect(pool, animationEnhanced) {
            while (true) {
                delay(ScreensaverLogic.rotateIntervalMs(animationEnhanced))
                tick++
                val replacements = ScreensaverLogic.pickReplacements(
                    wall, pool,
                    ScreensaverLogic.replacementsPerTick(
                        animationEnhanced))
                if (replacements.isNotEmpty()) {
                    wall = wall.toMutableList().also { next ->
                        replacements.forEach { (cell, poster) ->
                            if (cell in next.indices) next[cell] = poster
                        }
                    }
                }
            }
        }
        val featured = wall.getOrNull(
            ScreensaverLogic.featuredIndex(wall.size, tick))

        // 单一共享漂移相位，经 graphicsLayer 在绘制层读，
        // 整墙漂移不触发重组（同骨架屏呼吸的做法）
        val driftPhase = if (ScreensaverLogic.driftEnabled(
                animationEnhanced)) {
            val transition = rememberInfiniteTransition(
                label = "screensaverDrift")
            transition.animateFloat(
                initialValue = 0f, targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(45_000, easing = LinearEasing),
                    RepeatMode.Reverse),
                label = "screensaverDriftPhase")
        } else null

        // 精选背景层（仅动画增强）：当前精选的横版图压暗铺底，
        // 随轮播交叉淡入；静态降级时整层省掉，少解码一张大图
        if (animationEnhanced && featured != null) {
            Crossfade(
                targetState = featured,
                animationSpec = tween(1_200),
                label = "screensaverBackdrop",
                modifier = Modifier.fillMaxSize(),
            ) { poster ->
                Box(Modifier.fillMaxSize()) {
                    SafeAsyncImage(
                        url = poster.backdropUrl ?: poster.posterUrl,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                            .alpha(0.35f)
                            .then(if (driftPhase != null) {
                                Modifier.graphicsLayer {
                                    // 缓慢推近（Ken Burns），相位在绘制层读
                                    val scale = 1.04f +
                                        driftPhase.value * 0.05f
                                    scaleX = scale
                                    scaleY = scale
                                }
                            } else Modifier),
                        crossfade = false,
                        blurHash = poster.blurHash,
                        placeholderSeed = poster.key,
                    )
                    Box(Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)))
                }
            }
        }

        if (wall.isEmpty()) {
            // 空池降级：纯时钟屏保（服务器没海报/拉取失败时）
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("LumePlayer", color = Accent,
                    fontSize = if (isTv) 22.sp else 18.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                ScreensaverClock(isTv, centered = true)
            }
        } else {
            // 海报墙：整墙缓慢对角漂移（放大 6% 藏边缘），
            // 格子按轮播错峰换图
            Column(
                Modifier.fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
                    .then(if (driftPhase != null) {
                        Modifier.graphicsLayer {
                            val phase = driftPhase.value - 0.5f
                            translationX = phase * 28.dp.toPx()
                            translationY = phase * 18.dp.toPx()
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                    } else Modifier),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                wall.chunked(columns).forEach { rowPosters ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(10.dp),
                    ) {
                        rowPosters.forEach { poster ->
                            Box(
                                Modifier.weight(1f)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Surface2)
                                    .alpha(0.94f),
                            ) {
                                Crossfade(
                                    targetState = poster,
                                    animationSpec = tween(
                                        ScreensaverLogic.crossfadeMs(
                                            animationEnhanced)),
                                    label = "screensaverCell",
                                    modifier = Modifier.fillMaxSize(),
                                ) { current ->
                                    SafeAsyncImage(
                                        url = current.posterUrl,
                                        contentDescription = current.title,
                                        modifier = Modifier.fillMaxSize(),
                                        crossfade = false,
                                        blurHash = current.blurHash,
                                        placeholderSeed = current.key,
                                    )
                                }
                            }
                        }
                        // 末行不满时补空位，海报宽度与整行一致
                        repeat(columns - rowPosters.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 底部渐变压暗，标题/时钟可读
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.82f))))
            Row(
                Modifier.fillMaxSize()
                    .padding(horizontal = 36.dp, vertical = 28.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    if (featured != null) {
                        Text("精选推荐", color = Accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(featured.title, color = Color.White,
                            fontSize = if (isTv) 30.sp else 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        val meta = ScreensaverLogic.metaLine(featured)
                        if (meta.isNotEmpty()) {
                            Text(meta,
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(if (isTv) "按任意键返回" else "轻触屏幕返回",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp)
                }
                ScreensaverClock(isTv, centered = false)
            }
        }
    }
}

/** 大时钟：每秒刷新（只重组时钟本身），HH:mm + 日期星期。 */
@Composable
private fun ScreensaverClock(isTv: Boolean, centered: Boolean) {
    var now by remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = Calendar.getInstance()
        }
    }
    // Calendar.DAY_OF_WEEK：1=周日…7=周六，换成 ISO 1=周一…7=周日
    val isoWeekday = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
    Column(
        horizontalAlignment = if (centered) {
            Alignment.CenterHorizontally
        } else Alignment.End,
    ) {
        Text(
            ScreensaverLogic.formatClock(
                now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)),
            color = Color.White,
            fontSize = if (isTv) 64.sp else 44.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            ScreensaverLogic.formatDate(
                now.get(Calendar.MONTH) + 1,
                now.get(Calendar.DAY_OF_MONTH), isoWeekday),
            color = Color.White.copy(alpha = 0.75f),
            fontSize = if (isTv) 17.sp else 14.sp,
        )
    }
}
