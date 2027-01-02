package app.lumeplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.PlayerSettings
import app.lumeplayer.data.UpdateManager
import kotlinx.coroutines.launch

private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Available(val info: UpdateManager.UpdateInfo) : UpdateUiState
    data class Downloading(val info: UpdateManager.UpdateInfo, val percent: Int) : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
}

/**
 * 启动自动检查（24 小时节流）：发现新版弹窗提示，点「立即更新」在 App 内
 * 下载 APK 并拉起系统安装器。只在 App 根部挂一次，不打扰播放。
 */
@Composable
fun AutoUpdateHost() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }

    LaunchedEffect(Unit) {
        // 设置里关了「启动时自动检查更新」则启动不查不弹窗，
        // 手动检查在设置页保留
        if (!PlayerSettings(context).autoCheckUpdate) return@LaunchedEffect
        if (!UpdateManager.shouldAutoCheck(context)) return@LaunchedEffect
        UpdateManager.markChecked(context)
        runCatching { UpdateManager.checkForUpdate(context) }
            .onSuccess { result ->
                if (result is UpdateManager.CheckResult.Available) {
                    state = UpdateUiState.Available(result.info)
                }
            }
        // 自动检查失败静默处理，不打扰用户；手动检查在设置页
    }

    when (val s = state) {
        is UpdateUiState.Available -> GlassAlertDialog(
            onDismissRequest = { state = UpdateUiState.Idle },
            title = { Text("发现新版本 v${s.info.versionName}") },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text("当前版本 v${UpdateManager.currentVersionName(context)}，" +
                        "更新包约 ${formatSize(s.info.sizeBytes)}。")
                    Spacer(Modifier.height(6.dp))
                    Text("更新包下载到：" +
                        UpdateManager.updatePackageLocationLabel(
                            context, s.info.apkName) +
                        "，更新完成后自动删除。",
                        fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("更新日志", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(s.info.notes.ifBlank { "暂无更新日志" }, fontSize = 13.sp)
                }
            },
            confirmButton = {
                Button(modifier = Modifier.tvFocusHighlight(), onClick = {
                    state = UpdateUiState.Downloading(s.info, 0)
                    scope.launch {
                        runCatching {
                            UpdateManager.downloadApk(context, s.info) { percent ->
                                state = UpdateUiState.Downloading(s.info, percent)
                            }
                        }.onSuccess { apk ->
                            state = UpdateUiState.Idle
                            runCatching { UpdateManager.installApk(context, apk) }
                                .onFailure {
                                    state = UpdateUiState.Failed(
                                        "无法拉起安装器，请允许 LumePlayer 安装未知应用后重试")
                                }
                        }.onFailure {
                            state = UpdateUiState.Failed("下载失败，请检查网络后重试")
                        }
                    }
                }) { Text("立即更新") }
            },
            dismissButton = {
                TextButton(modifier = Modifier.tvFocusHighlight(), onClick = { state = UpdateUiState.Idle }) { Text("以后再说") }
            },
        )
        is UpdateUiState.Downloading -> GlassAlertDialog(
            onDismissRequest = {},
            title = { Text("正在下载 v${s.info.versionName}") },
            text = {
                Column {
                    if (s.percent >= 0) {
                        LinearProgressIndicator(
                            progress = { s.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("已下载 ${s.percent}% · 下载到 " +
                            UpdateManager.updatePackageLocationLabel(
                                context, s.info.apkName))
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("下载中…")
                    }
                }
            },
            confirmButton = {},
        )
        is UpdateUiState.Failed -> GlassAlertDialog(
            onDismissRequest = { state = UpdateUiState.Idle },
            title = { Text("更新失败") },
            text = { Text(s.message) },
            confirmButton = {
                Button(modifier = Modifier.tvFocusHighlight(), onClick = { state = UpdateUiState.Idle }) { Text("知道了") }
            },
        )
        else -> Unit
    }
}

/** 设置页「版本与更新」卡片：显示当前版本，手动检查并在线更新。 */
@Composable
fun UpdateSettingsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    var state by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    val currentVersion = remember { UpdateManager.currentVersionName(context) }
    var changelog by remember { mutableStateOf<String?>(null) }
    var changelogLoading by remember { mutableStateOf(false) }

    fun check() {
        state = UpdateUiState.Checking
        scope.launch {
            runCatching { UpdateManager.checkForUpdate(context) }
                .onSuccess { result ->
                    UpdateManager.markChecked(context)
                    state = when (result) {
                        is UpdateManager.CheckResult.UpToDate ->
                            UpdateUiState.UpToDate(result.currentVersion)
                        is UpdateManager.CheckResult.Available ->
                            UpdateUiState.Available(result.info)
                    }
                }
                .onFailure { state = UpdateUiState.Failed("检查失败，请检查网络后重试") }
        }
    }

    fun download(info: UpdateManager.UpdateInfo) {
        state = UpdateUiState.Downloading(info, 0)
        scope.launch {
            runCatching {
                UpdateManager.downloadApk(context, info) { percent ->
                    state = UpdateUiState.Downloading(info, percent)
                }
            }.onSuccess { apk ->
                state = UpdateUiState.Idle
                runCatching { UpdateManager.installApk(context, apk) }
                    .onFailure {
                        state = UpdateUiState.Failed(
                            "无法拉起安装器，请允许 LumePlayer 安装未知应用后重试")
                    }
            }.onFailure {
                state = UpdateUiState.Failed("下载失败，请检查网络后重试")
            }
        }
    }

    if (changelog != null) {
        GlassAlertDialog(
            onDismissRequest = { changelog = null },
            title = { Text("v$currentVersion 更新日志") },
            text = {
                Text(changelog!!.ifBlank { "暂无更新日志（可能还没发布说明，或网络拉取失败）" },
                    fontSize = 13.sp,
                    modifier = Modifier.heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                Button(modifier = Modifier.tvFocusHighlight(), onClick = { changelog = null }) { Text("知道了") }
            },
        )
    }

    // 纯展示卡片不可聚焦；卡片内的检查更新/查看日志按钮仍可聚焦
    StaticCard {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("版本与更新", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("当前版本 v$currentVersion", color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("启动时自动检查更新", color = TextMain,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("关后启动不再自动检查和弹窗，" +
                        "仍可在这里手动检查。",
                        color = TextDim, fontSize = 13.sp)
                }
                Spacer(Modifier.width(16.dp))
                var autoCheck by remember {
                    mutableStateOf(
                        PlayerSettings(context).autoCheckUpdate)
                }
                LumeSwitch(checked = autoCheck, onCheckedChange = {
                    autoCheck = it
                    PlayerSettings(context).autoCheckUpdate = it
                })
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(modifier = Modifier.tvFocusHighlight(),
                    onClick = {
                        changelogLoading = true
                        scope.launch {
                            changelog =
                                UpdateManager.fetchCurrentReleaseNotes(context)
                            changelogLoading = false
                        }
                    },
                    enabled = !changelogLoading,
                ) { Text(if (changelogLoading) "加载中…" else "查看更新日志") }
            }
            Spacer(Modifier.height(10.dp))
            when (val s = state) {
                UpdateUiState.Idle -> Button(modifier = Modifier.tvFocusHighlight(), onClick = ::check) { Text("检查更新") }
                UpdateUiState.Checking -> Text("正在检查更新…", color = TextDim, fontSize = 14.sp)
                is UpdateUiState.UpToDate -> {
                    Text("已是最新版本", color = TextDim, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = ::check) { Text("重新检查") }
                }
                is UpdateUiState.Available -> {
                    Text("发现新版本 v${s.info.versionName}（约 ${formatSize(s.info.sizeBytes)}）",
                        color = Accent, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("更新包下载到：" +
                        UpdateManager.updatePackageLocationLabel(
                            context, s.info.apkName) +
                        "，更新完成后自动删除。",
                        color = TextDim, fontSize = 13.sp)
                    if (s.info.notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(s.info.notes, color = TextDim, fontSize = 13.sp,
                            modifier = Modifier.heightIn(max = 240.dp)
                                .verticalScroll(rememberScrollState()))
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = { download(s.info) }) { Text("立即更新") }
                }
                is UpdateUiState.Downloading -> {
                    if (s.percent >= 0) {
                        LinearProgressIndicator(
                            progress = { s.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("正在下载 v${s.info.versionName}：${s.percent}%",
                            color = TextDim, fontSize = 14.sp)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text("正在下载 v${s.info.versionName}…",
                            color = TextDim, fontSize = 14.sp)
                    }
                }
                is UpdateUiState.Failed -> {
                    Text(s.message, color = TextDim, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = ::check) { Text("重试") }
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "未知大小"
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.0f KB".format(bytes / 1024.0)
}
