# LumePlayer

原生安卓双内核媒体播放器：Kotlin + Jetpack Compose，手机与 Android TV 同一 APK，
双播放内核合并在 App 内，播放不跳转。界面不用毛玻璃/液态玻璃（纯色 + 圆角卡片 + 焦点高亮）。

- 包名 `app.lumeplayer`
- 最低 Android 8.0（API 26）；arm64-v8a / armeabi-v7a 分包 + universal 包
  （主流手机与电视盒子装 arm64 包即可）

## 架构

```
app/src/main/java/app/lumeplayer/
  data/    Emby API、模型、杜比判定、ticks 转换、加密会话存储
  player/  PlayerEngine 统一抽象、引擎选择、进度上报、DLNA 投屏
           MpvEngine（libmpv）、DvEngine（Media3 + DV 转换）
  ui/      Compose 界面：登录/首页/媒体库/详情/搜索/设置/播放/投屏
           手机底部导航，TV 左侧导航栏 + 遥控器焦点（放大描边）
app/src/main/java/com/brouken/player/dovi/
           DV Player 的杜比视界 P7→8.1 转换代码（见 LICENSES.md）
```

### 双内核如何合并

上层只面对 `PlayerEngine` 接口（播放/暂停/拖动/倍速/音轨/字幕/状态回调）。
播放前按所选 MediaSource 的元数据判定杜比视界（`VideoRangeType` 含 DOVI/DolbyVision 或
`DvProfile > 0`；直播流与判定不到保守走 mpv）：

- **普通片子 → mpv 内核**（`io.github.midasvo:libmpv`）：内嵌/外挂字幕、
  音轨切换、倍速。
- **杜比视界 → DV 内核**（Media3/ExoPlayer + DV Player 的 Extractor 层
  RPU 改写：丢增强层、P7 改写为 P8.1，MEL 无损、FEL 丢增强层）：
  设备支持 P8 且不支持 P7 时才开启转换，否则普通解码回退 HDR10。

进度上报两引擎一致：开始/每 10 秒/停止上报 Emby，接近片尾标记已看，
无有效位置不清零；续播位置从 Emby 的 PlaybackPositionTicks 进入。

### 投屏（DLNA）

无第三方库的最小实现：SSDP 发现 MediaRenderer → 解析设备描述找
AVTransport 控制地址 → SOAP 推送/播放/暂停/停止/拖动/状态轮询。
投屏传带 `api_key` 的直连 URL（多数电视不支持自定义请求头）；
杜比片子投屏能否点亮取决于接收电视的解码能力。

## 构建

```sh
./gradlew testDebugUnitTest   # 杜比判定 / ticks / 引擎选择单测
./gradlew assembleDebug       # debug APK（分架构 + universal）
```

需要 JDK 17 与 Android SDK 35。


## 说明

- 只做安卓（手机 + TV），无 iOS/Apple TV。
- 无毛玻璃特效；界面为纯色深色主题。
- 播放为 App 内双内核，不跳外部播放器；弹幕暂未接入（接口预留）。
- 本期以 Emby 为准，Jellyfin 仅预留兼容抽象（接口大体一致，未实测）。

## 已知限制（Phase 1）

- 未经真机验证：杜比点亮、mpv 硬解、投屏设备兼容性。
- DV 转换仅单轨 P7（MakeMKV remux 式）、渐进式流（MKV/MP4/TS），
  不支持 HLS/DASH 与加密内容（与 DV Player 一致）。
- DV 内核暂未带 FFmpeg 音频解码扩展：TrueHD/DTS 等音轨在部分设备上
  可能无声或需切换音轨（mpv 内核无此问题）。
- mpv 0.42 的 https 默认走 libcurl 并校验 TLS：Emby 为 https 自签证书时
  mpv 路径可能失败（局域网 http 不受影响），后续补 CA 处理。
- 音轨/字幕选择为基础实现；外挂字幕文件下载与字幕样式未做。
- 媒体库为单页加载（前 100 条），无分页/排序/筛选。
- debug 签名，仅供自用测试；分发需注意 libmpv 的 GPL-3 义务（见 LICENSES.md）。

## Phase 2 清单（暂不用做，保留）

弹幕、在线字幕搜索、AI 字幕翻译、Trakt 同步、画中画、多服务器管理、
DLNA 之外的投屏协议、播放列表/连播、离线下载、设置备份同步。
