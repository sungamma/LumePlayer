package app.lumeplayer.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.data.EmbyApi
import app.lumeplayer.data.MediaItem
import app.lumeplayer.data.OnlineSubtitleClient
import app.lumeplayer.data.OnlineSubtitleLogic
import app.lumeplayer.data.OnlineSubtitleResult
import app.lumeplayer.data.Ticks
import java.io.File
import kotlinx.coroutines.launch

/**
 * 在线搜索字幕对话框（播放页字幕菜单与详情页共用）：
 * 打开自动按片名/剧名+集号搜迅雷字幕，关键词可改重搜；
 * 结果按语言（简体优先）与片长接近程度排序，点选下载转 UTF-8
 * 落盘到 filesDir/subtitles，回调给调用方挂载/记忆。
 * TV 遥控器：输入框、搜索按钮、结果条目都可聚焦操作。
 * 网络失败/无结果友好提示，不阻断播放。
 */
@Composable
fun OnlineSubtitleDialog(item: MediaItem, onDismiss: () -> Unit,
                         onDownloaded: (File, OnlineSubtitleResult) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope { app.lumeplayer.CrashLog.apiExceptionHandler }
    val client = remember { OnlineSubtitleClient() }
    var keyword by remember(item.id) {
        mutableStateOf(OnlineSubtitleLogic.defaultKeyword(item))
    }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<OnlineSubtitleResult>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf<String?>(null) }
    val runtimeMs = item.runTimeTicks?.let { Ticks.ticksToMs(it) }

    fun search() {
        if (searching) return
        searching = true; error = null
        scope.launch {
            when (val outcome = client.search(keyword)) {
                is OnlineSubtitleClient.SearchOutcome.Ok -> {
                    results = OnlineSubtitleLogic.rank(
                        outcome.results, runtimeMs, null)
                    searched = true
                }
                is OnlineSubtitleClient.SearchOutcome.Failed ->
                    error = outcome.message
            }
            searching = false
        }
    }

    LaunchedEffect(item.id) { search() }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("在线搜索字幕") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        keyword, { keyword = it },
                        label = { Text("片名关键词") }, singleLine = true, colors = lumeTextFieldColors(), shape = LumeTextFieldShape,
                        modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Button(modifier = Modifier.tvFocusHighlight(), onClick = { search() }, enabled = !searching) {
                        Text("搜索", maxLines = 1, softWrap = false)
                    }
                }
                Spacer(Modifier.height(10.dp))
                when {
                    searching -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.width(20.dp).height(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("正在搜索字幕…", color = TextDim, fontSize = 14.sp)
                    }
                    error != null -> Text(error!!, color = TextDim, fontSize = 14.sp)
                    searched && results.isEmpty() -> Text(
                        "没搜到字幕，换个关键词试试（比如只留片名）",
                        color = TextDim, fontSize = 14.sp)
                    else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(results) { result ->
                            DialogChoiceRow(
                                if (downloading == result.url)
                                    "下载中… ${result.label()}" else result.label(),
                                selected = false,
                            ) {
                                if (downloading != null) return@DialogChoiceRow
                                downloading = result.url
                                scope.launch {
                                    val file = client.download(
                                        result,
                                        File(context.filesDir, "subtitles"),
                                    ) { bytes ->
                                        EmbyApi(null).decodeSubtitleBytes(bytes)
                                    }
                                    downloading = null
                                    if (file == null) {
                                        error = "字幕下载失败，请检查网络后重试"
                                    } else {
                                        onDownloaded(file, result)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("字幕来源：迅雷字幕（公开接口，无需账号）。" +
                    "选好后整季记住，下一集自动搜最佳匹配。",
                    color = TextDim, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.tvFocusHighlight(), onClick = onDismiss) { Text("关闭") }
        },
    )
}
