# hyper-bdfun（bdFun Neo）

<p align="center">
  <img src="docs/icon.png" width="260" alt="hyper-bdfun">
</p>

<p align="center">
  <a href="https://github.com/macisi/hyper-bdfun/releases"><img src="https://img.shields.io/github/v/release/macisi/hyper-bdfun?include_prereleases&label=release&color=5B52F0&style=flat-square" alt="release"></a>
  <img src="https://img.shields.io/badge/Xiaomi-HyperOS%204%20Only-FF6900?style=flat-square" alt="HyperOS 4 Only">
  <img src="https://img.shields.io/badge/Android-17%20(API%2037)%20%7C%20arm64--v8a-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Android 17">
  <img src="https://img.shields.io/github/license/macisi/hyper-bdfun?label=license&color=FFA500&style=flat-square" alt="license">
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="kotlin">
  <img src="https://img.shields.io/badge/Compose-Jetpack-4285F4?logo=jetpackcompose&logoColor=white&style=flat-square" alt="compose">
</p>

**hyper-bdfun**（桌面显示名称 **`bdFun Neo`**）是基于优秀第三方哔哩哔哩客户端 [QxTeak/bdFun](https://github.com/QxTeak/bdFun) 维护的 **小米澎湃 OS 专属（HyperOS Only）Fork 版本**，使用 Kotlin + Jetpack Compose 编写，专注于在**小米澎湃 OS（HyperOS 4 / Android 17 / arm64-v8a）**设备上压榨系统级动效、材质、刷新率调度与音视频硬件直通体验。

> ⚠️ **HyperOS Only 声明**：本分支/仓库已剥离老版本 Android 与非澎湃 OS 兼容兜底逻辑，`minSdk` 锁定为 **Android 17（API 37）** 且仅构建 **`arm64-v8a`**，**仅适用于小米 / Redmi 澎湃 OS（HyperOS 4+）真机环境**。如需通用 Android 版本，请使用上游 [QxTeak/bdFun](https://github.com/QxTeak/bdFun)。
>
> 本项目为第三方非官方客户端，与哔哩哔哩（上海宽娱数码科技有限公司）、小米科技有限责任公司及其关联方均无任何隶属、授权或合作关系。项目仅用于学习、研究与技术交流，不提供、不包含、不传播任何破解内容、付费内容绕过机制或会员权益破解功能。

## 界面预览

<p align="center">
  <img src="docs/preview/shot-1.png" height="340" alt="界面预览 1">
  <img src="docs/preview/shot-2.png" height="340" alt="界面预览 2">
  <img src="docs/preview/shot-3.png" height="340" alt="界面预览 3">
  <img src="docs/preview/shot-4.png" height="340" alt="界面预览 4">
</p>
<p align="center">
  <img src="docs/preview/shot-5.png" height="340" alt="界面预览 5">
  <img src="docs/preview/shot-6.png" height="340" alt="界面预览 6">
  <img src="docs/preview/shot-7.png" height="340" alt="界面预览 7">
  <img src="docs/preview/shot-8.png" height="340" alt="界面预览 8">
</p>

围绕 **HyperOS 4 / Android 17** 深度定制与重构：

### 相对上游 bdFun 的澎湃 OS 专属特性

- **视频 AI 总结与超级小爱协同**：
  - 视频详情页「AI 总结」澎湃半屏面板支持 B 站官方 AI 总结与大纲时间点一键跳转；
  - 支持将元信息、大纲、章节、全量时间轴字幕、热评勘误与高能弹幕峰值打包为精简口令或完整 `.md` 文档（可选附当前画面截图），支持一键复制、分享与拖拽至小窗 AI / 笔记，并接入系统 `AssistContent` 超级小爱识屏。
- **极致轻量与冷启动优化**：
  - 采用 **`bdFun Neo`** 独立澎湃蓝紫极光视觉与单色主题图标（Debug 版 `DEV` 徽标独立区分，支持与原版并存）；
  - R8 Full Mode 深度裁剪实现单 DEX 极简包体（Release APK `12 MB`），默认启用首页窄带玻璃采样 `HomeGlassBands` 与懒加载启动管线，真机冷启动 `~430 ms`。
- **HyperOS 4 系统级视觉与交互**：
  - 独立浮层全量迁移澎湃 OS 4 原生 `WindowBlur`，补全全屏/直播/浮层全链路预测返回（`PredictiveBackHandler`）与一镜到底转场（`OneTake`）；
  - 接入 **超级岛（Super Island）** 实时活动胶囊通知、小米线性马达波形震动反馈（点赞/投币/三连/进度边界）、自由小窗适配与 Android 17 原生接力（`Handoff`）。
- **零拷贝播放管线与极速起播优化**：
  - 统一 `SurfaceView` 零拷贝渲染通道，支持 **HDR / Dolby Vision** 直通与硬解隧道播放（Tunneled Playback）；
  - **LTPO VRR** 自适应帧率投票 + 120Hz 高刷弹幕调度；
  - `HttpEngine` HTTP/3 网络栈 + `Media3 DefaultPreloadManager` 同线程 `playbackLooper` 零拷贝移交 + 拖动 `CLOSEST_SYNC` 关键帧快切（松手恢复 `EXACT`）+ `MediaCodec` 异步队列。
- **高解析音频与真·省流后台播放**：
  - 完整解析并支持 **杜比全景声（Dolby Atmos, `30250`）** 与 **Hi-Res FLAC（`30251`）**，提供实时音轨徽标、画质面板编码参数展示与**不断帧原位手动切音轨**；
  - 支持硬件 **DSP AudioOffload** 与 `Spatializer` 空间音频协商；
  - 视频与直播均支持「纯听/后台听」真实关断视频轨、退回首页音频无缝交棒与悬浮唱片入口。
- **对标 YouTube 的播放器拖动与视觉体验**：
  - 支持 **3 帧 Filmstrip 胶片条预览**、**弹幕高能波峰曲线**、章节边界轻磁吸吸附、相对差值胶囊、上滑取消拖动、时长自适应横滑灵敏度；
  - 新增 **`0.05×` 精细倍速滑块**与深色模式**竖屏 Ambient Mode 封面主色光晕**（零额外网络请求、省电模式自动关闭）。

## 安装

- **适用设备**：**仅支持小米 / Redmi 澎湃 OS 设备（Xiaomi HyperOS Only）**
- **系统要求**：**HyperOS 4+ / Android 17（API 37） / `arm64-v8a`**（非小米机型或较低 Android 版本无法安装运行）

## 反馈

本 Fork 的问题反馈与建议请前往 [macisi/hyper-bdfun Issues](https://github.com/macisi/hyper-bdfun/issues)；上游通用问题请勿打扰上游仓库。

## 构建

环境：

- JDK 21
- Android SDK Platform 37.2 / Build Tools 37.0.0
- Gradle Wrapper（仓库自带）

```bash
python3 tools/setup-adaptive-teakui.py
python3 tools/setup-miuix.py

# Linux / macOS
bash ./gradlew :app:assembleDebug

# Windows
gradlew.bat :app:assembleDebug
```

AdaptiveTeakUI 的提交固定在 `gradle/adaptive-teakui/revision`。准备脚本检出固定源码到 `.local/`，可传 `--source /path/to/AdaptiveTeakUI` 从本地 Git 仓库离线准备。组件、双主题、适配器和编译器插件由组件库构建；宿主 `:TeakUI` 只包含 bdFun 专用设计适配。Miuix 固定快照及定制补丁由组件库的准备脚本统一维护，宿主脚本将它准备到固定组件库检出的 `.local/`，两个构建共用同一路径。

bdFun 专属的播放器图标和材质接线见 [AdaptiveTeakUI 接入约定](docs/ADAPTIVE_TEAK_UI_INTEGRATION.md)。

必须先运行准备脚本；若设置 `MIUIX_SOURCE`，两个构建都会使用由同一版本脚本准备的指定快照。工具链为 AGP 9.5.3、Kotlin 2.4.21、Compose 1.13.0。
Release：

```bash
bash ./gradlew :app:assembleRelease
```

如果本机没有配置 Android SDK，请在项目根目录创建 `local.properties`：

```properties
sdk.dir=/path/to/Android/Sdk
```

## 项目结构

```text
app/              主应用（applicationId: com.macisi.hyperbdfun，支持与原版 bdFun 共存）
TeakUI/           bdFun 专用设计适配
danmaku-engine/   基于 BiliPai / bytedance DanmakuRenderEngine 的弹幕渲染模块
```

公共页面骨架、玻璃材质、导航与主题来自 [AdaptiveTeakUI](https://github.com/AritxOnly/AdaptiveTeakUI)；宿主 `TeakUI/` 仅包含 bdFun 专用适配。

`danmaku-engine` 是 4.0 引入的独立弹幕渲染模块，负责弹幕解析、轨道计算和绘制，保留上游 Apache-2.0 版权与许可说明。

更多页面规范见 [页面规范](https://github.com/AritxOnly/AdaptiveTeakUI/blob/main/components/docs/PAGE_CHROME_SPEC.md)，第三方来源清单见 [来源清单](https://github.com/AritxOnly/AdaptiveTeakUI/blob/main/components/docs/PROVENANCE.md)。

## 致谢

`hyper-bdfun` 基于 **[QxTeak/bdFun](https://github.com/QxTeak/bdFun)** 分叉定制，感谢上游 bdFun 团队以及其所使用 / 参考的以下项目作者与社区贡献者：

- [QxTeak/bdFun](https://github.com/QxTeak/bdFun)：上游原版项目，提供了核心客户端架构、Compose 页面体系、弹幕引擎及基础播放能力

- [Hyper-PiliPlus](https://github.com/AritxOnly/Hyper-PiliPlus)（[@AritxOnly](https://github.com/AritxOnly)，fork [@Mutx163](https://github.com/Mutx163)）：玻璃材质、折射、阴影、底栏弹簧、ProgressiveTopBar 等
- [HyperIsland](https://github.com/1812z/HyperIsland)（[@1812z](https://github.com/1812z)）：渐进模糊参数观感参考，关于页背景移植
- [PiliPlus](https://github.com/bggRGjQaUbCoE/PiliPlus)（[@bggRGjQaUbCoE](https://github.com/bggRGjQaUbCoE)）：功能与交互参考，投币界面实现，接口获取
- [Miuix](https://github.com/compose-miuix-ui/miuix)（[@compose-miuix-ui](https://github.com/compose-miuix-ui)）：Compose UI / 玻璃 blur 依赖
- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（[@Kyant0](https://github.com/Kyant0)，Apache-2.0）：柔光玻璃组件使用了其中部分渲染管线能力，包括折射着色器的圆形透镜轮廓与圆角矩形 SDF 思路
- [Shapes](https://github.com/Kyant0/Shapes)（[@Kyant0](https://github.com/Kyant0)，Apache-2.0）：使用 `Capsule()` 胶囊形状，用于玻璃表面、导航栏、Tab 指示器等
- [bilibili-API-collect](https://github.com/SocialSisterYi/bilibili-API-collect)（[@SocialSisterYi](https://github.com/SocialSisterYi)）：哔哩哔哩接口资料
- [BilibiliSponsorBlock](https://github.com/BilibiliSponsorBlock/plugin)：空降助手，赞助/恰饭片段的众包数据来源（`bsb.prts.cc` 公共 API）
- [BiliPai](https://github.com/jay3-yy/BiliPai) / [bytedance DanmakuRenderEngine](https://github.com/bytedance/DanmakuRenderEngine)：弹幕实现移植，视频收起功能移植，功能与交互参考，接口获取
- [FodFluidRipple](https://github.com/Leaf-lsgtky)（[@Leaf-lsgtky](https://github.com/Leaf-lsgtky)）：水波纹动画
- [Guiyuan](https://github.com/CHS-Haple/Guiyuan)（[@CHS-Haple](https://github.com/CHS-Haple)）：开始页移植
- [bilibili-dafeiyu-blocker](https://github.com/ybyz2/bilibili-dafeiyu-blocker)（[@ybyz2](https://github.com/ybyz2)，MIT）：评论区 AI 人格账号「大肥鱼」的识别与屏蔽实现
- [Telegram Android](https://github.com/TelegramMessenger/Telegram-Android)（[@TelegramMessenger](https://github.com/TelegramMessenger)）：图片查看器移植
- HyperOS 4：一镜到底动效
- AndroidX / Jetpack Compose、Media3 / ExoPlayer、OkHttp、Coil、Kotlin / kotlinx.coroutines、ZXing

感谢所有上游项目作者与贡献者。

## 许可证

本项目以 **GNU General Public License v3.0** 发布，完整文本见 [LICENSE](LICENSE)。

Copyright (C) 2026 bdFun contributors

你可以自由使用、修改、再分发，但需要：

1. 保留 `LICENSE`、`THIRD_PARTY_NOTICES.md`、[来源清单](https://github.com/AritxOnly/AdaptiveTeakUI/blob/main/components/docs/PROVENANCE.md)；
2. 对外分发修改版时，按 GPL-3.0 提供对应完整源码；
3. 不额外添加与 GPL-3.0 冲突的限制。

第三方依赖与许可说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 免责声明

- 本项目按“现状”提供，不对稳定性、可用性、安全性作任何保证。
- 所有视频、音频、图片、弹幕等内容版权归哔哩哔哩及相应权利人所有，本项目不主张任何内容权利。
- 因官方接口变更、策略调整或不可抗力导致的功能失效或损失，开发者不承担责任。
- 使用本项目即表示你已阅读并同意完整的使用须知；如不同意，请停止使用并删除本项目。
