package app.lumeplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lumeplayer.R

/**
 * 设置「关于与更新」三卡：应用卡（图标/版本/作者/仓库/检查更新）、
 * 开源信息卡（GPL-3.0 + 第三方组件许可证离线列表 + 完整许可证
 * 全文可滚动）、隐私说明卡（摘要 + 全文）。文案与同步后端
 * （lumeplayer-sync）实际实现一致，不承诺不存在的功能。
 */
object AboutText {
    const val AUTHOR_LINE = "作者：sungamma · 由 Muse 协助开发"
    const val INTRO = "原生安卓双内核媒体播放器，mpv + 杜比视界 DV 内核，" +
        "支持手机与 Android TV，Emby / Jellyfin 客户端。"
    const val GITHUB_URL = "https://github.com/sungamma/LumePlayer"
    const val GITHUB_LABEL = "GitHub：github.com/sungamma/LumePlayer，" +
        "问题反馈与功能建议请到 GitHub Issues"
    const val COPYRIGHT = "© 2026–2027 sungamma · 以 GPL-3.0 开源"

    val PRIVACY_SUMMARY = listOf(
        "媒体库直连你自己的 Emby/Jellyfin 服务器，账号信息只存在本机加密存储。",
        "配置同步端到端加密，云端只存密文，服务器看不到你的服务器列表与设置。",
        "不做广告与行为统计；联网只为连你的服务器、查更新与搜字幕。",
    )

    const val PRIVACY_FULL = """LumePlayer 隐私说明

1. 直连你自己的服务器
本 App 是 Emby / Jellyfin 客户端。服务器地址、账号与密码只发送到你自己填写的服务器，用于登录、浏览媒体库与上报播放进度；登录会话保存在本机加密存储（Android Keystore 加密）中，不上传到开发者处。

2. 配置同步（可选功能）
使用「配置同步」时，同步账号邮箱会发送到同步后端用于注册与登录。账号密码不以明文存储：后端只保存 scrypt 加盐哈希；恢复密钥同样只保存其校验值的 scrypt 哈希，后端无法还原你的密码与恢复密钥。
服务器列表与设置在本地用随机主密钥 AES-256-GCM 加密后才上传，云端只保存密文，开发者与后端都无法解密查看。主密钥由你的密码与恢复密钥分别包裹保护；密码与恢复密钥都丢失时，云端配置不可恢复，后端不提供重置。
同步后端运行在 Vercel 上，密文与账号记录存于其私有 Blob 存储。

3. 检查更新
启动时（或手动）检查更新会向 GitHub 查询最新 Release 版本信息，不发送你的媒体库与账号信息。

4. 在线字幕（可选功能）
使用在线搜索字幕时，影片名称会发送到迅雷字幕公开接口用于匹配字幕；不使用该功能则不发送。

5. 投屏
DLNA 投屏在局域网内发现设备并推送播放地址，不经过外网服务器。

6. 不收集的信息
本 App 不含广告与第三方行为统计 SDK，不收集设备标识、位置与通讯录等信息。播放记录保存在你的服务器上，由你的服务器管理。
"""

    // 与仓库 LICENSES.md 同步维护，离线可看
    const val LICENSES_LIST = """LumePlayer 本身以 GPL-3.0 开源。界面布局与功能思路参考 Jellume（MIT，Copyright (c) 2026 eater-altria），未包含其代码、图标或品牌素材。第三方组件：

• DV 转换代码 com.brouken.player.dovi — DV Player (JustPlayerDV) / Just Player 非官方 fork — Unlicense（公有领域）：P7→8.1 RPU 改写
• DoviRpu.java — dovi_tool 的 dolby_vision crate Java 移植 — MIT，Copyright (c) quietvoid
• Hdr10PlusMetadata.java 等 — hdr10plus_tool 移植 — MIT
• Media3 / ExoPlayer — AndroidX — Apache-2.0：DV 内核播放框架
• NextLib io.github.anilbeesetti:nextlib-media3ext — GPL-3.0（内含 FFmpeg，LGPL-3.0-or-later 构建）：DV 内核 FFmpeg 音频解码兜底
• libmpv AAR io.github.midasvo:libmpv — GPL-3.0-or-later（内含 mpv + 以 GPL 构建的 FFmpeg）：mpv 内核
• Jetpack Compose / AndroidX — Google — Apache-2.0：UI
• Haze dev.chrisbanes.haze:haze / haze-blur / haze-glass — Chris Banes — Apache-2.0：真玻璃实时背景模糊与液态玻璃实验折射
• OkHttp / Coil — Square / Coil contributors — Apache-2.0：网络 / 图片

Dolby、Dolby Vision 为 Dolby Laboratories 商标，本项目与其无关联。
"""
}

/** 应用卡：图标/名称/版本/作者/介绍/仓库 + 检查更新（原更新卡）。 */
@Composable
fun AboutAppCard(isTv: Boolean) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    StaticCard {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 自适应图标是 adaptive-icon XML，painterResource 不支持
                // 会直接闪退（v0.7.6 真机）；手动把图标 Drawable 画进位图
                val iconBitmap = remember {
                    runCatching {
                        val d = context.getDrawable(R.mipmap.ic_launcher)
                            ?: error("no icon")
                        val bmp = android.graphics.Bitmap.createBitmap(
                            168, 168, android.graphics.Bitmap.Config.ARGB_8888)
                        d.setBounds(0, 0, 168, 168)
                        d.draw(android.graphics.Canvas(bmp))
                        bmp
                    }.getOrNull()
                }
                if (iconBitmap != null) {
                    Image(iconBitmap.asImageBitmap(), "LumePlayer",
                        Modifier.size(56.dp)
                            .clip(RoundedCornerShape(14.dp)))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("LumePlayer", color = TextMain, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold)
                    Text("版本 $version", color = TextDim, fontSize = 13.sp)
                    Text(AboutText.AUTHOR_LINE, color = TextDim,
                        fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(AboutText.INTRO, color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            if (isTv) {
                // TV 只显示地址，不做不可达的跳转
                Text(AboutText.GITHUB_LABEL, color = TextDim,
                    fontSize = 13.sp)
            } else {
                Text(AboutText.GITHUB_LABEL, color = Accent,
                    fontSize = 13.sp,
                    modifier = Modifier.focusableClickable {
                        runCatching {
                            context.startActivity(Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(AboutText.GITHUB_URL)))
                        }
                    }.padding(vertical = 4.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(AboutText.COPYRIGHT, color = TextDim, fontSize = 12.sp)
        }
    }
    Spacer(Modifier.height(14.dp))
    UpdateSettingsCard()
}

/** 开源信息卡：GPL-3.0、第三方许可证列表（离线）、完整许可证全文。 */
@Composable
fun AboutOpenSourceCard() {
    var showLicenses by remember { mutableStateOf(false) }
    var showGpl by remember { mutableStateOf(false) }
    StaticCard {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("开源信息", color = TextMain, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("LumePlayer 以 GPL-3.0 开源，源码与问题反馈见 GitHub " +
                "仓库。第三方组件许可证列表离线可看，与仓库 " +
                "LICENSES.md 一致。",
                color = TextDim, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            // 两按钮等宽横排+单行不换行：窄屏不再挤压竖排
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(modifier = Modifier.weight(1f).tvFocusHighlight(),
                    contentPadding = androidx.compose.foundation.layout
                        .PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    onClick = { showLicenses = true }) {
                    Text("第三方组件许可证", maxLines = 1, softWrap = false)
                }
                Button(modifier = Modifier.weight(1f).tvFocusHighlight(),
                    contentPadding = androidx.compose.foundation.layout
                        .PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    onClick = { showGpl = true }) {
                    Text("查看完整许可证", maxLines = 1, softWrap = false)
                }
            }
        }
    }
    if (showLicenses) {
        ScrollTextDialog("第三方组件许可证", AboutText.LICENSES_LIST) {
            showLicenses = false
        }
    }
    if (showGpl) {
        val context = LocalContext.current
        val gpl = remember {
            runCatching {
                context.assets.open("gpl-3.0.txt")
                    .bufferedReader().readText()
            }.getOrDefault("许可证全文加载失败，请到 GitHub 仓库查看 LICENSE。")
        }
        ScrollTextDialog("GPL-3.0 完整许可证", gpl) { showGpl = false }
    }
}

/** 隐私说明卡：三行摘要 + 全文入口。 */
@Composable
fun AboutPrivacyCard() {
    var showFull by remember { mutableStateOf(false) }
    StaticCard {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("隐私说明", color = TextMain, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            AboutText.PRIVACY_SUMMARY.forEach { line ->
                Text("• $line", color = TextDim, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(6.dp))
            Button(modifier = Modifier.tvFocusHighlight(),
                onClick = { showFull = true }) {
                Text("查看隐私说明全文")
            }
        }
    }
    if (showFull) {
        ScrollTextDialog("隐私说明", AboutText.PRIVACY_FULL) {
            showFull = false
        }
    }
}

/** 可滚动全文弹窗（TV 遥控可翻：滚动区可聚焦，方向键滚动）。 */
@Composable
fun ScrollTextDialog(title: String, body: String,
                     onDismiss: () -> Unit) {
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(body, color = TextDim, fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier.heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .focusableClickable { })
        },
        confirmButton = {
            TextButton(modifier = Modifier.tvFocusHighlight(),
                onClick = onDismiss) { Text("知道了") }
        },
    )
}

/**
 * 账号登录处小字：同意隐私说明 + 查看入口（TV 焦点可达）。
 * 放在配置同步表单与登录页账号登录表单下方。
 */
@Composable
fun PrivacyConsentLine() {
    var showFull by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("登录/注册即表示同意", color = TextDim, fontSize = 12.sp)
        Text("《隐私说明》", color = Accent, fontSize = 12.sp,
            modifier = Modifier.focusableClickable { showFull = true }
                .padding(horizontal = 2.dp, vertical = 4.dp))
    }
    if (showFull) {
        ScrollTextDialog("隐私说明", AboutText.PRIVACY_FULL) {
            showFull = false
        }
    }
}
