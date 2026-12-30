# LumePlayer

原生安卓双内核媒体播放器：mpv + 杜比视界 DV 内核，支持手机与 Android TV，
Emby / Jellyfin 客户端。Kotlin + Jetpack Compose，手机与电视同一 APK，
双播放内核合并在 App 内，播放不跳转外部播放器。

界面为纯色深色主题 + 圆角卡片 + 焦点高亮，不用毛玻璃特效；
TV 端左侧导航栏，支持遥控器焦点导航。

- 最低 Android 8.0（API 26）
- arm64-v8a / armeabi-v7a 分包 + universal 包，主流手机与电视盒子装 arm64 包即可
- 包名 `app.lumeplayer`

## 功能

- Emby 登录、首页、媒体库、详情、搜索、设置
- 媒体库分页/排序/筛选：无限滚动分页加载（每页 60 条，滚到底自动下一页，底部有加载中/已显示全部提示）、标题旁显示条目总数；可按名称、最近添加、年份、评分、首映日期排序，可按全部/未看/已看/收藏及年份（服务器支持时）筛选，切换即重置分页；排序/筛选 Chip 遥控器可聚焦
- 电视剧季/集：详情页季切换、集列表（剧照/简介/已看/进度），继续观看定位到具体集；媒体库一部剧一张卡
- 详情页补齐（电影与剧集）：收藏/已看一键切换（即时反馈、失败回滚提示，整剧标已看后集列表同步刷新）、演职员横行（头像/姓名/角色）、相似推荐横行点进详情；有续播进度时「继续播放 + 从头播放」双入口（剧集对应继续观看集）；资源版本卡片带分辨率/实际尺寸/动态范围/视频编码/音频/容器/文件大小/码率徽章，多版本可聚焦切换、选中展开流明细；详情显示类型与分级
- 自动连播与 NextUp：一集播完弹「下一集」卡片倒计时自动切集（跨季，设置里可关，关后播完返回）；播放中可打开「选集」面板换集（可跨季，遥控器可聚焦）；切集不退出播放页，上一集标已看、新集重新上报，版本沿用同名版本；首页「接下来」行显示每部在追剧的下一集，点集直接播放
- 双内核自动选择（见下），播放进度上报服务器、续播
- 字幕 / 音轨选择（对话框标出当前选中轨道）、倍速；DV 内核字幕经 SubtitleView 叠加渲染，文本与 PGS 位图字幕都出字，默认自动选中文/默认标记轨道
- 播放方向跟随视频：竖屏视频（手机竖拍等）竖屏播放铺满宽度，横屏/方形视频横屏播放，退出恢复原方向；TV 盒子始终横屏不受影响
- TV 遥控器焦点：播放页控制栏隐藏时左右快进退、上下/确认呼出控制栏，显示时方向键在返回/播放/音轨/字幕/倍速按钮间移动、确认触发，无操作自动隐藏；音轨/字幕/版本对话框条目可聚焦，打开时落在当前选中项，关闭后焦点回原按钮；从详情返回首页/媒体库列表焦点回到原海报；设置页纯展示卡片不抢焦点
- DLNA 投屏（SSDP 发现 + AVTransport 推送/控制）
- 自动更新：启动时检查 GitHub Release（24 小时节流）弹窗提示并完整显示更新日志（可滚动），App 内下载对应架构 APK 并拉起系统安装；设置页也可手动检查、查看当前版本更新日志

## 双内核如何工作

上层只面对统一的 `PlayerEngine` 接口（播放/暂停/拖动/倍速/音轨/字幕/状态回调）。
播放前按所选 MediaSource 的元数据判定杜比视界（`VideoRangeType` 含
DOVI/DolbyVision 或 `DvProfile > 0`；直播流与判定不到时保守走 mpv）：

- **普通片子 → mpv 内核**（libmpv）：内嵌/外挂字幕、音轨切换、倍速。
- **杜比视界 → DV 内核**（Media3/ExoPlayer + Extractor 层 RPU 改写：
  丢增强层、Profile 7 改写为 8.1，MEL 无损、FEL 丢增强层）：
  设备支持 P8 且不支持 P7 时才开启转换，否则普通解码回退 HDR10。

进度上报两引擎一致：开始 / 每 10 秒 / 停止上报，接近片尾标记已看，
无有效位置不清零；续播位置从服务器的 PlaybackPositionTicks 进入。

## 代码结构

```
app/src/main/java/app/lumeplayer/
  data/    Emby API、模型、杜比判定、ticks 转换、加密会话存储
  player/  PlayerEngine 统一抽象、引擎选择、进度上报、DLNA 投屏
           MpvEngine（libmpv）、DvEngine（Media3 + DV 转换）
  ui/      Compose 界面：登录/首页/媒体库/详情/搜索/设置/播放/投屏
app/src/main/java/com/brouken/player/dovi/
           杜比视界 P7→8.1 转换代码（第三方，见 LICENSES.md）
```

## 编译

需要 JDK 17 与 Android SDK 35，Gradle 8.14.3。

```sh
./gradlew testDebugUnitTest   # 杜比判定 / ticks / 引擎选择单测
./gradlew assembleDebug       # debug APK（分架构 + universal）
```

> 仓库暂未包含 `gradle-wrapper.jar`（二进制文件）。本地没有 wrapper 时，
> 先装 Gradle 8.14.3 并在仓库根目录执行 `gradle wrapper` 生成，
> 或直接用 `gradle assembleDebug` 编译。

## 已知限制

- DV 转换仅单轨 P7（MakeMKV remux 式）、渐进式流（MKV/MP4/TS），
  不支持 HLS/DASH 与加密内容。
- DV 内核已带 FFmpeg 音频解码（NextLib）：TrueHD/DTS/AC3/EAC3 等音轨
  硬件不支持时自动软件解码输出 PCM；不支持源码直通（bitstream）到功放。
- mpv 的 https 默认校验 TLS：服务器为 https 自签证书时 mpv 路径可能失败
  （局域网 http 不受影响）。
- 外挂字幕文件下载与字幕样式设置未做（内嵌字幕双内核均可显示）。
- 以 Emby 为准开发；Jellyfin 接口大体一致，未充分实测。
- 弹幕暂未接入（接口预留）。

## 版本与发布规则

- **版本号进位**：小版本到 9 进位，如 0.1.9 的下一版是 0.2.0，0.2.9 的下一版是 0.3.0，不出现 0.1.10 式编号（已发布的 0.1.10 保留不改）。`versionCode` 随版本单调递增（0.2.0 为 200），保证能覆盖升级。
- **每版 Release 必须带中文更新日志**：发布前把本版中文日志写入仓库 `docs/release-notes/v<版本号>.md`（如 `docs/release-notes/v0.2.0.md`）随提交推送，Release 页面正文使用同一份中文日志，不留空、不只写英文。

## 开源协议

本项目以 **GPL-3.0** 开源，见 [LICENSE](LICENSE)。
原因是 mpv 内核库 libmpv 为 GPL-3.0-or-later，分发时整个作品须按 GPL-3
提供对应源码。第三方组件的来源与协议见 [LICENSES.md](LICENSES.md)。

Dolby、Dolby Vision 为 Dolby Laboratories 商标，本项目与其无关联。
