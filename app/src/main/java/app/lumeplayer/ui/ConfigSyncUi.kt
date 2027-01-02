package app.lumeplayer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.ConfigSyncClient
import app.lumeplayer.data.SyncMode
import app.lumeplayer.data.SyncEndpointLogic
import app.lumeplayer.data.SyncSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页「配置同步」卡片：注册/账号密码登录/恢复密钥登录，
 * 服务器列表与设置两区分开勾选，下载/上传/同步三种模式。
 * 配置端到端加密，服务器只存密文；忘密码可用恢复密钥登录，
 * 两者都丢不可恢复（不提供重置密码），注册时明示保存恢复密钥。
 * TV 遥控器可操作全部输入与按钮（密钥可粘贴输入）。
 */
@Composable
fun ConfigSyncCard(onSynced: () -> Unit) {
    val context = LocalContext.current
    val client = remember { ConfigSyncClient(context) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var loggedIn by remember { mutableStateOf(client.accountStore.loggedIn) }
    var email by remember {
        mutableStateOf(client.accountStore.email ?: "")
    }
    var baseUrl by remember {
        mutableStateOf(client.accountStore.baseUrl ?: "")
    }
    var password by remember { mutableStateOf("") }
    var recoveryText by remember { mutableStateOf("") }
    var useKeyLogin by remember { mutableStateOf(false) }
    var syncServers by remember { mutableStateOf(true) }
    var syncSettings by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var newRecoveryKey by remember { mutableStateOf<String?>(null) }
    // TV 焦点链：邮箱→密码/恢复密钥→登录→注册，上下键逐项走；
    // 按钮始终可聚焦（busy 时点击由 run() 拦截），禁用按钮
    // 不可聚焦会让遥控器跳过它、焦点丢失。
    val emailFocus = remember { FocusRequester() }
    val secretFocus = remember { FocusRequester() }
    val loginFocus = remember { FocusRequester() }
    val registerFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun run(action: suspend () -> String, after: () -> Unit = {}) {
        if (busy) return
        busy = true
        status = "处理中…"
        scope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { action() } }
            busy = false
            status = result.getOrElse {
                it.message ?: "操作失败，请检查网络后重试"
            }
            if (result.isSuccess) after()
        }
    }

    StaticCard {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("配置同步", color = TextMain, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("登录后把服务器列表与设置加密同步到云端，换手机/盒子" +
                "登录即可恢复。配置在本地加密后才上传，服务器只存密文。" +
                "同步服务地址由你自己填写（自部署后端），" +
                "只存本机。",
                color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            SettingsEditField(
                "同步服务地址（如 ${SyncEndpointLogic.PLACEHOLDER}）",
                baseUrl, rememberIsTv()) {
                baseUrl = it
                client.accountStore.baseUrl = it.trim()
            }
            Spacer(Modifier.height(12.dp))
            if (!loggedIn) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("账号密码登录", selected = !useKeyLogin) {
                        useKeyLogin = false
                    }
                    Chip("恢复密钥登录", selected = useKeyLogin) {
                        useKeyLogin = true
                    }
                }
                Spacer(Modifier.height(12.dp))
                SettingsEditField("邮箱", email, rememberIsTv(),
                    requester = emailFocus) { email = it }
                Spacer(Modifier.height(10.dp))
                if (useKeyLogin) {
                    SettingsEditField("恢复密钥（可粘贴）", recoveryText,
                        rememberIsTv(), requester = secretFocus) {
                        recoveryText = it
                    }
                } else {
                    SettingsEditField("密码（至少 8 位）", password,
                        rememberIsTv(), isPassword = true,
                        requester = secretFocus) { password = it }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(modifier = Modifier.tvFocusHighlight()
                        .focusRequester(loginFocus)
                        .focusProperties {
                            up = secretFocus
                            down = if (useKeyLogin) loginFocus
                                else registerFocus
                        }, onClick = {
                        run({
                            if (useKeyLogin) {
                                client.keyLogin(email.trim(), recoveryText)
                                "已用恢复密钥登录"
                            } else {
                                client.login(email.trim(), password)
                                "登录成功"
                            }
                        }) { loggedIn = true; password = "" }
                    }) { Text("登录", maxLines = 1, softWrap = false) }
                    if (!useKeyLogin) {
                        TextButton(modifier = Modifier.tvFocusHighlight()
                            .focusRequester(registerFocus)
                            .focusProperties {
                                up = loginFocus; down = registerFocus
                            }, onClick = {
                            run({
                                newRecoveryKey =
                                    client.register(email.trim(), password)
                                "注册成功，请保存恢复密钥"
                            }) { loggedIn = true; password = "" }
                        }) { Text("注册新账号", maxLines = 1, softWrap = false) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PrivacyConsentLine()
                Text("忘记密码可用恢复密钥登录；不提供重置密码，" +
                    "密码与恢复密钥都丢失时云端配置不可恢复。",
                    color = TextDim, fontSize = 12.sp)
            } else {
                Text("已登录：${client.accountStore.email ?: email}",
                    color = TextMain, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(syncServers, { syncServers = it }, modifier = Modifier.tvFocusHighlight(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
                    Text("服务器列表", color = TextMain, fontSize = 14.sp, maxLines = 1, softWrap = false)
                    Checkbox(syncSettings, { syncSettings = it }, modifier = Modifier.tvFocusHighlight(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)))
                    Text("设置", color = TextMain, fontSize = 14.sp, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (mode in SyncMode.entries) {
                        Button(modifier = Modifier.weight(1f)
                            .tvFocusHighlight(),
                            contentPadding = androidx.compose.foundation
                                .layout.PaddingValues(horizontal = 4.dp,
                                    vertical = 8.dp),
                            onClick = {
                            val sections = buildSet {
                                if (syncServers) add(SyncSection.Servers)
                                if (syncSettings) add(SyncSection.Settings)
                            }
                            run({ client.runMode(mode, sections) }) {
                                onSynced()
                            }
                        }) { Text(mode.label, maxLines = 1,
                                softWrap = false) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("下载=云端覆盖本机；上传=本机覆盖云端；" +
                    "同步=两边合并（服务器按条目并集、设置键并集）。",
                    color = TextDim, fontSize = 12.sp)
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                    client.logout()
                    loggedIn = false
                    status = "已退出同步账号（本机配置保留）"
                }) { Text("退出同步账号", color = TextDim) }
            }
            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent, fontSize = 13.sp)
            }
        }
    }

    newRecoveryKey?.let { key ->
        GlassAlertDialog(
            onDismissRequest = { newRecoveryKey = null },
            title = { Text("保存恢复密钥") },
            text = {
                Column {
                    Text("这是你的恢复密钥（同步密钥），只显示这一次。" +
                        "忘记密码时凭它登录；密码与密钥都丢失，" +
                        "云端配置不可恢复。请抄下或复制保存到安全的地方。",
                        color = TextDim, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(key, color = TextMain, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = {
                    val clipboard = context.getSystemService(
                        Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("LumePlayer 恢复密钥", key))
                    status = "恢复密钥已复制"
                    newRecoveryKey = null
                }) { Text("复制密钥") }
            },
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { newRecoveryKey = null }) {
                    Text("我已保存")
                }
            },
        )
    }
}

/**
 * 登录页「账号登录（同步配置）」表单：登录同步账号后自动下载
 * 云端服务器列表并导入，免手动输服务器地址/账号（TV 首次登录
 * 尤其方便）。与「服务器登录」并存：那个是直连一台 Emby/Jellyfin，
 * 这个是登录 LumePlayer 同步账号拉回已同步的全部服务器。
 * 账号密码与恢复密钥两种方式，TV 遥控器焦点链串好。
 */
@Composable
fun SyncAccountLoginForm(onImported: () -> Unit) {
    val context = LocalContext.current
    val client = remember { ConfigSyncClient(context) }
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var email by remember {
        mutableStateOf(client.accountStore.email ?: "")
    }
    var baseUrl by remember {
        mutableStateOf(client.accountStore.baseUrl ?: "")
    }
    var password by remember { mutableStateOf("") }
    var recoveryText by remember { mutableStateOf("") }
    var useKeyLogin by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val emailFocus = remember { FocusRequester() }
    val secretFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun submit() {
        if (busy) return
        when {
            SyncEndpointLogic.normalizeBase(baseUrl) == null -> {
                error = "请先填写同步服务地址（你自己部署的同步后端地址）"
                return
            }
            email.isBlank() -> {
                error = "请填写同步账号邮箱"
                runCatching { emailFocus.requestFocus() }
                return
            }
            !useKeyLogin && password.isBlank() -> {
                error = "请填写同步账号密码"
                runCatching { secretFocus.requestFocus() }
                return
            }
            useKeyLogin && recoveryText.isBlank() -> {
                error = "请填写恢复密钥"
                runCatching { secretFocus.requestFocus() }
                return
            }
        }
        busy = true; error = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    if (useKeyLogin) {
                        client.keyLogin(email.trim(), recoveryText)
                    } else {
                        client.login(email.trim(), password)
                    }
                    client.runMode(SyncMode.Download,
                        setOf(SyncSection.Servers))
                }
            }
            busy = false
            result.onSuccess {
                val imported = app.lumeplayer.data.SessionStore(context)
                    .loadAccounts().first
                if (imported.isEmpty()) {
                    error = "账号登录成功，但云端暂无服务器配置，" +
                        "请先在已登录的设备上到设置里上传配置"
                } else {
                    onImported()
                }
            }.onFailure {
                error = it.message ?: "账号登录失败，请检查邮箱和密码/密钥"
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("账号密码登录", selected = !useKeyLogin) {
                useKeyLogin = false
            }
            Chip("恢复密钥登录", selected = useKeyLogin) {
                useKeyLogin = true
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingsEditField(
            "同步服务地址（如 ${SyncEndpointLogic.PLACEHOLDER}）",
            baseUrl, rememberIsTv()) {
            baseUrl = it
            client.accountStore.baseUrl = it.trim()
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(email, { email = it },
            label = { Text("同步账号邮箱") }, singleLine = true,
            colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = {
                runCatching { secretFocus.requestFocus() }
            }),
            modifier = Modifier.fillMaxWidth()
                .focusRequester(emailFocus)
                .focusProperties { down = secretFocus })
        Spacer(Modifier.height(14.dp))
        if (useKeyLogin) {
            OutlinedTextField(recoveryText, { recoveryText = it },
                label = { Text("恢复密钥（可粘贴）") },
                colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    keyboard?.hide()
                    runCatching { submitFocus.requestFocus() }
                }),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(secretFocus)
                    .focusProperties {
                        up = emailFocus; down = submitFocus
                    })
        } else {
            OutlinedTextField(password, { password = it },
                label = { Text("同步账号密码") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    keyboard?.hide()
                    runCatching { submitFocus.requestFocus() }
                }),
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(secretFocus)
                    .focusProperties {
                        up = emailFocus; down = submitFocus
                    })
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = androidx.compose.ui.graphics.Color(0xFFFF7A7A),
                fontSize = 14.sp)
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = { submit() },
            colors = androidx.compose.material3.ButtonDefaults
                .buttonColors(containerColor = Accent,
                    contentColor = androidx.compose.ui.graphics.Color.White),
            modifier = Modifier.fillMaxWidth().height(54.dp)
                .tvFocusHighlight()
                .focusRequester(submitFocus)
                .focusProperties {
                    up = secretFocus; down = submitFocus
                }) {
            Text(if (busy) "登录并同步中…" else "登录并同步服务器",
                fontSize = 16.sp)
        }
        Spacer(Modifier.height(10.dp))
        PrivacyConsentLine()
        Text("登录同步账号后自动下载已同步的服务器列表，" +
            "不用再手动输服务器地址。还没有同步账号？" +
            "先用服务器登录，进设置「配置同步」注册并上传。",
            color = TextDim, fontSize = 12.sp)
    }
}
