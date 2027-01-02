# 第三方组件与许可证

LumePlayer 本身以 GPL-3.0 开源（见 LICENSE）。界面布局与功能思路参考
Jellume（MIT，Copyright (c) 2026 eater-altria），未包含其代码、图标或品牌素材。
下表为本项目包含或依赖的第三方组件：

| 组件 | 来源 | 许可证 | 说明 |
|---|---|---|---|
| DV 转换代码 `com.brouken.player.dovi` | DV Player (JustPlayerDV) https://github.com/imperatore31/JustPlayerDV ，Just Player (Marcel Dopita) 的非官方 fork | Unlicense（公有领域） | P7→8.1 RPU 改写；移植时移除了与 DV 无关的音频处理（扬声器立体声/虚拟环绕） |
| `DoviRpu.java` | dovi_tool 的 dolby_vision crate Java 移植 | MIT，Copyright (c) quietvoid | 文件头 MIT 全文原样保留 |
| `Hdr10PlusMetadata.java` 等 | hdr10plus_tool 移植 | MIT | 文件头声明原样保留 |
| Media3 / ExoPlayer | AndroidX | Apache-2.0 | DV 内核播放框架 |
| NextLib `io.github.anilbeesetti:nextlib-media3ext` | https://github.com/anilbeesetti/nextlib | **GPL-3.0**（内含 FFmpeg，LGPL-3.0-or-later 构建） | DV 内核 FFmpeg 音频解码兜底：TrueHD/DTS/AC3/EAC3 等硬件不支持时软件解码 |
| libmpv AAR `io.github.midasvo:libmpv` | https://github.com/midasvo/libmpv-android | **GPL-3.0-or-later**（内含 mpv + 以 GPL 构建的 FFmpeg） | mpv 内核。分发 APK 时整个作品须按 GPL-3 提供对应源码并展示组件许可证；自用不分发不触发 |
| Jetpack Compose / AndroidX | Google | Apache-2.0 | UI |
| Haze `dev.chrisbanes.haze:haze` / `haze-blur` / `haze-glass` | Chris Banes https://github.com/chrisbanes/haze | Apache-2.0 | 玻璃特效实时背景模糊（真玻璃）与实验折射（液态玻璃，导航/弹窗），低性能/API<31 自动降级 |
| OkHttp / Coil | Square / Coil contributors | Apache-2.0 | 网络 / 图片 |
| ZXing `com.google.zxing:core` | https://github.com/zxing/zxing | Apache-2.0 | TV 扫码配置二维码生成 |

Dolby、Dolby Vision 为 Dolby Laboratories 商标，本项目与其无关联。
