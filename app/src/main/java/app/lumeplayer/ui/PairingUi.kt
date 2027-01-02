package app.lumeplayer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.PairPayload
import app.lumeplayer.data.PairPollResult
import app.lumeplayer.data.PairSession
import app.lumeplayer.data.PairingClient
import app.lumeplayer.data.PairingLogic
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.ServerSession
import app.lumeplayer.data.SyncAccountStore
import app.lumeplayer.data.SyncEndpointLogic
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 二维码位图（白底黑码，电视远距离可扫）。 */
fun qrBitmap(content: String, sizePx: Int = 640): Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 2,
        EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val matrix = QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bitmap.setPixel(x, y,
                if (matrix[x, y]) android.graphics.Color.BLACK
                else android.graphics.Color.WHITE)
        }
    }
    bitmap
}.getOrNull()

/** 把扫码发来的设置白名单应用到本机（未知键已在解析时剔除）。 */
fun applyPairSettings(context: android.content.Context,
                      values: Map<String, Any>) {
    val settings = PlayerSettings(context)
    for ((key, value) in values) {
        when (key) {
            "interfaceStyle" -> settings.interfaceStyle = value as String
            "themeMode" -> settings.themeMode = value as String
            "endBehavior" -> settings.endBehavior = value as String
            "autoPlayNext" -> settings.autoPlayNext = value as Boolean
            "subtitleAutoAlign" ->
                settings.subtitleAutoAlign = value as Boolean
            "gesturesEnabled" -> settings.gesturesEnabled = value as Boolean
            "skipIntroOutro" -> settings.skipIntroOutro = value as Boolean
            "highContrast" -> settings.highContrast = value as Boolean
            "preferHardwareDecode" ->
                settings.preferHardwareDecode = value as Boolean
            "externalPlayerFallback" ->
                settings.externalPlayerFallback = value as Boolean
            "cleartextWarning" ->
                settings.cleartextWarning = value as Boolean
            "qualityWifiMbps" -> settings.qualityWifiMbps = value as Int
            "qualityMobileMbps" ->
                settings.qualityMobileMbps = value as Int
            "subtitleAlignThreshold" ->
                settings.subtitleAlignThreshold = value as Int
            "bufferTier" -> settings.bufferTier = value as Int
            "progressRetryCount" ->
                settings.progressRetryCount = value as Int
        }
    }
}

/**
 * 扫码配置弹窗：电视显示二维码 + 6 位码，手机扫码填服务器/改设置；
 * 收到密文解密后先在电视上展示内容，用户确认才登录添加/应用设置。
 * 5 分钟过期可重新生成；关闭弹窗取消配对（后端删除）。
 */
@Composable
fun PairingDialog(
    onDismiss: () -> Unit,
    onServerLoggedIn: (ServerSession, String?) -> Unit,
    onSettingsApplied: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var baseUrl by remember {
        mutableStateOf(SyncAccountStore(context).baseUrl ?: "")
    }
    val client = remember(baseUrl) { PairingClient(baseUrl) }
    var session by remember { mutableStateOf<PairSession?>(null) }
    var payload by remember { mutableStateOf<PairPayload?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var doneMessage by remember { mutableStateOf<String?>(null) }
    // 连不上时先保存的待连接服务器：点「完成」时才交给上层落盘，
    // 保证提示先被看到，不再自动生成新二维码循环
    var pendingAdded by remember {
        mutableStateOf<Pair<ServerSession, String?>?>(null) }
    var generation by remember { mutableStateOf(0) }
    var remainingSec by remember { mutableStateOf(0) }
    val confirmFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }

    LaunchedEffect(generation) {
        payload = null; error = null; doneMessage = null; session = null
        val created = withContext(Dispatchers.IO) {
            runCatching { client.create() }
        }
        created.onSuccess { session = it }
            .onFailure { error = it.message ?: "创建扫码配对失败" }
    }
    // 轮询手机提交 + 倒计时；收到内容或过期停轮询
    LaunchedEffect(session, payload) {
        val current = session ?: return@LaunchedEffect
        if (payload != null) return@LaunchedEffect
        while (true) {
            remainingSec = ((current.expiresAtMs -
                System.currentTimeMillis()) / 1000).toInt()
                .coerceAtLeast(0)
            if (remainingSec <= 0) {
                error = "二维码已过期，请重新生成"
                break
            }
            val result = withContext(Dispatchers.IO) { client.poll(current) }
            when (result) {
                is PairPollResult.Pending -> delay(2000)
                is PairPollResult.Submitted -> {
                    payload = result.payload
                    break
                }
                is PairPollResult.Failed -> {
                    // 轮询偶发网络失败不立即作废，过期才停
                    if (result.message.contains("过期")) {
                        error = result.message
                        break
                    }
                    delay(3000)
                }
            }
        }
    }
    LaunchedEffect(payload) {
        if (payload != null) {
            delay(80)
            runCatching { confirmFocus.requestFocus() }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val current = session
            if (current != null && payload == null) {
                scope.launch(Dispatchers.IO) { client.cancel(current) }
            }
        }
    }

    fun confirm() {
        val current = payload ?: return
        if (busy) return
        busy = true; error = null
        scope.launch {
            when (current) {
                is PairPayload.Server -> {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            EmbyApi(null).login(current.serverUrl,
                                current.userName, current.password)
                        }
                    }.onSuccess { loggedIn ->
                        busy = false
                        onServerLoggedIn(loggedIn, current.displayName)
                        onDismiss()
                    }.onFailure { failure ->
                        // wei 要求：即使连不上也先添加服务器并给出提示，
                        // 不要循环出二维码。先存待连接占位（无 token，
                        // 不存密码），之后连通重新登录会自动替换占位。
                        busy = false
                        pendingAdded = ServerSession(
                            serverUrl = current.serverUrl,
                            userId = "",
                            userName = current.userName,
                            accessToken = "",
                        ) to current.displayName
                        payload = null
                        doneMessage = "已添加服务器，但暂时连不上"
                        error = "原因：" +
                            (failure.message?.takeIf { it.isNotBlank() }
                                ?: "连接失败") +
                            "。服务器已先保存（未登录状态），请检查" +
                            "地址、端口和账号密码，网络恢复后在" +
                            "设置→服务器里重新登录，或再次扫码发送。" +
                            "点「完成」关闭，不会再自动出新二维码。"
                    }
                }
                is PairPayload.Settings -> {
                    applyPairSettings(context, current.values)
                    busy = false
                    doneMessage = "设置已应用"
                    onSettingsApplied()
                }
            }
        }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("扫码配置（手机填写）") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()) {
                when {
                    doneMessage != null -> {
                        Text((if (pendingAdded != null) "⚠ " else "✓ ") + doneMessage, color = Accent,
                            fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    payload != null -> {
                        Text("手机发来以下内容，确认后才生效：",
                            color = TextDim, fontSize = 14.sp)
                        Spacer(Modifier.height(12.dp))
                        when (val current = payload) {
                            is PairPayload.Server -> {
                                Text("添加服务器", color = TextMain,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(current.serverUrl, color = TextMain,
                                    fontSize = 16.sp,
                                    textAlign = TextAlign.Center)
                                Text("账号：${current.userName}" +
                                    (current.displayName?.let {
                                        " · 备注：$it" } ?: ""),
                                    color = TextDim, fontSize = 14.sp)
                                if (PlayerSettings(context)
                                        .cleartextWarning &&
                                    app.lumeplayer.data
                                        .NetworkIdentityLogic
                                        .isCleartext(current.serverUrl)) {
                                    Text("⚠ 这是 http 明文连接：局域网可用；" +
                                        "公网建议用 https 或 VPN。",
                                        color = Color(0xFFFFC46B),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center)
                                }
                                Text("密码已加密传输，只用于本次登录，" +
                                    "本机只保存登录状态不保存密码。",
                                    color = TextDim, fontSize = 13.sp,
                                    textAlign = TextAlign.Center)
                            }
                            is PairPayload.Settings -> {
                                Text("修改设置", color = TextMain,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                current.values.forEach { (key, value) ->
                                    Text(PairingLogic.settingLabel(key, value),
                                        color = TextMain, fontSize = 15.sp)
                                }
                            }
                            null -> Unit
                        }
                    }
                    session != null -> {
                        val current = session!!
                        val bitmap = remember(current.qrContent) {
                            qrBitmap(current.qrContent) }
                        if (bitmap != null) {
                            Box(Modifier.clip(RoundedCornerShape(12.dp))
                                .background(Color.White).padding(10.dp)) {
                                Image(bitmap.asImageBitmap(), "扫码配置二维码",
                                    Modifier.size(240.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("用手机扫码填写，并在手机上输入 6 位码：",
                            color = TextDim, fontSize = 14.sp)
                        Text(current.code.chunked(3).joinToString(" "),
                            color = TextMain, fontSize = 36.sp,
                            fontWeight = FontWeight.Bold)
                        Text("等待手机发送…（${remainingSec} 秒后过期）",
                            color = TextDim, fontSize = 13.sp)
                        Text("内容在手机上加密，服务器看不到你的密码；" +
                            "发送后还要在电视上确认。",
                            color = TextDim, fontSize = 12.sp,
                            textAlign = TextAlign.Center)
                    }
                    SyncEndpointLogic.normalizeBase(baseUrl) == null -> {
                        // 两种方式用户自选自填：
                        // 局域网内网地址（服务跑在自己内网机器上）或
                        // 自设域名（自己部署的同步后端）
                        var useLan by remember {
                            mutableStateOf(
                                PlayerSettings(context).pairUseLan) }
                        Text("扫码配置走你自己部署的同步后端，" +
                            "先选方式并填地址（只存本机）：",
                            color = TextDim, fontSize = 14.sp,
                            textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement =
                            Arrangement.spacedBy(10.dp)) {
                            Chip("局域网内网", selected = useLan) {
                                useLan = true
                                PlayerSettings(context).pairUseLan = true
                            }
                            Chip("自设域名", selected = !useLan) {
                                useLan = false
                                PlayerSettings(context).pairUseLan = false
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        SettingsEditField(
                            if (useLan)
                                "局域网地址（如 http://192.168.1.10:3000）"
                            else
                                "自设域名（如 " +
                                    "${SyncEndpointLogic.PLACEHOLDER}）",
                            baseUrl, rememberIsTv()) {
                            baseUrl = it
                            SyncAccountStore(context).baseUrl = it.trim()
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (useLan)
                                "手机与电视需在同一局域网；地址填你内网" +
                                    "机器上同步服务的地址。填好后点" +
                                    "「重新生成二维码」。"
                            else
                                "填你自己部署的同步后端域名（建议 " +
                                    "https）。填好后点「重新生成二维码」。",
                            color = TextDim, fontSize = 13.sp,
                            textAlign = TextAlign.Center)
                    }
                    error == null -> {
                        CircularProgressIndicator(color = Accent)
                        Spacer(Modifier.height(10.dp))
                        Text("正在生成二维码…", color = TextDim,
                            fontSize = 14.sp)
                    }
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = Color(0xFFFF7A7A), fontSize = 14.sp,
                        textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {
            when {
                doneMessage != null -> Button(
                    onClick = {
                        pendingAdded?.let { (pending, name) ->
                            onServerLoggedIn(pending, name) }
                        pendingAdded = null
                        onDismiss()
                    },
                    modifier = Modifier.tvFocusHighlight()
                        .focusRequester(confirmFocus)) { Text("完成") }
                payload != null -> Button(
                    onClick = { confirm() },
                    enabled = !busy,
                    modifier = Modifier.tvFocusHighlight()
                        .focusRequester(confirmFocus)) {
                    Text(if (busy) "处理中…" else "确认")
                }
                error != null -> Button(
                    onClick = { generation++ },
                    modifier = Modifier.tvFocusHighlight()
                        .focusRequester(confirmFocus)) {
                    Text("重新生成二维码")
                }
                else -> TextButton(onClick = onDismiss,
                    modifier = Modifier.tvFocusHighlight()
                        .focusRequester(cancelFocus)) { Text("取消") }
            }
        },
        dismissButton = {
            if (payload != null || doneMessage != null || error != null) {
                TextButton(onClick = onDismiss,
                    modifier = Modifier.tvFocusHighlight()
                        .focusRequester(cancelFocus)) { Text("取消") }
            }
        },
    )
}
