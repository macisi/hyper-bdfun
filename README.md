# HyperBili

<p align="center">
  <img src="docs/icon.png" width="380" alt="HyperBili">
</p>

<p align="center">
  <a href="https://github.com/macisi/hyper-bdfun/releases"><img src="https://img.shields.io/github/v/release/macisi/hyper-bdfun?include_prereleases&label=release&color=141414&style=flat-square" alt="release"></a>
  <img src="https://img.shields.io/badge/Xiaomi-HyperOS%204%20Only-E64B3B?style=flat-square" alt="HyperOS 4 Only">
  <img src="https://img.shields.io/badge/Android-17%20(API%2037)%20%7C%20arm64--v8a-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Android 17">
  <img src="https://img.shields.io/github/license/macisi/hyper-bdfun?label=license&color=757575&style=flat-square" alt="license">
  <img src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="kotlin">
  <img src="https://img.shields.io/badge/Compose-Jetpack-4285F4?logo=jetpackcompose&logoColor=white&style=flat-square" alt="compose">
</p>

> **生于澎湃，回归视频** —— 面向小米澎湃 OS 4（HyperOS 4）打造的「系统自带感」第三方 B 站客户端。

**HyperBili**（仓库名 `hyper-bdfun`）是基于优秀第三方哔哩哔哩客户端 [QxTeak/bdFun](https://github.com/QxTeak/bdFun) 维护的 **小米澎湃 OS 专属（HyperOS Only）Fork 版本**，使用 Kotlin + Jetpack Compose 编写，专注于在 **小米澎湃 OS 4（Android 17 / `arm64-v8a`）** 设备上呈现贴近系统原生的极简视觉、流畅材质与硬件直通播放体验。

> ⚠️ **HyperOS Only 声明**：本分支/仓库已剥离老版本 Android 与非澎湃 OS 兼容兜底逻辑，`minSdk` 锁定为 **Android 17（API 37）** 且仅构建 **`arm64-v8a`**，**仅适用于小米 / Redmi 澎湃 OS（HyperOS 4+）真机环境**。如需通用 Android 版本，请使用上游 [QxTeak/bdFun](https://github.com/QxTeak/bdFun)。
>
> 本项目为第三方非官方客户端，与哔哩哔哩（上海宽娱数码科技有限公司）、小米科技有限责任公司及其关联方均无任何隶属、授权或合作关系。项目仅用于学习、研究与技术交流，不提供、不包含、不传播任何破解内容、付费内容绕过机制或会员权益破解功能。

## 界面预览

<p align="center">
  <img src="docs/preview/shot-1.png" height="340" alt="首页推荐（浅色）">
  <img src="docs/preview/shot-2.png" height="340" alt="直播频道">
  <img src="docs/preview/shot-3.png" height="340" alt="番剧频道">
  <img src="docs/preview/shot-4.png" height="340" alt="动态流（深色玻璃）">
</p>
<p align="center">
  <img src="docs/preview/shot-5.png" height="340" alt="系统风格设置">
  <img src="docs/preview/shot-6.png" height="340" alt="外观与显示">
  <img src="docs/preview/shot-7.png" height="340" alt="关于 HyperBili">
  <img src="docs/preview/shot-8.png" height="340" alt="首页推荐（深色 OLED）">
</p>

围绕 **HyperOS 4 / Android 17** 深度定制与重构：

### 相对上游 bdFun 的澎湃 OS 专属特性

#### 一、品牌与澎湃 OS 4 原生视觉
- **澎湃美学**
- **官方降采样玻璃引擎**：切用 Miuix 官方玻璃引擎，统一全场景悬浮顶栏与浮岛视觉，去除冗余横幅模糊，提升滑动帧率与深浅色背景下的文字可读性。

#### 二、澎湃 OS 4 / Android 17 系统级深度适配
- **一镜到底转场**：接入共享视图转场并适配 HyperOS 原生 `makeScaleUpDown` 双层回退，从列表点进视频页流畅衔接。
- **全链路预测性返回**：页面返回跟手可中断，手势动画自然衔接。
- **硬件级模糊**：独立窗口迁移至 `WindowBlur`，播放器上层控件启用 API 37 `SurfaceView.setBlurRegions` 底层视频圆角高斯模糊。
- **超级岛 / 实时更新**：接入 Android 17 Live Updates（`POST_PROMOTED_NOTIFICATIONS`），后台听视频 / 直播状态胶囊上岛展示。
- **线性马达细腻反馈**：适配小米线性马达波形、API 36/37 PWLE 包络触感与列表滚动边界反馈。
- **原生接力（Handoff）**：支持 Android 17 跨设备视频播放接力。
- **超级小爱协同**：接入系统 `AssistContent`，看视频时可提供当前内容上下文。
- **桌面玻璃小组件 & 快捷方式**：提供澎湃风格 `4×2` / `2×2` 响应式毛玻璃小组件（正在直播 / 稍后再看 · 续播 / 特别关注 UP 主，零后台轮询），支持 API 35 选择器动态实时预览；桌面长按快捷方式直达搜索、关注直播、稍后再看、播放历史。
- **系统分享面板快捷动作**：API 34+ 原生 ShareSheet 新增「复制链接」「复制 BV 号」。
- **画中画（PiP）全面升级**：升级至 API 31–33 规范，支持上滑返回桌面无缝自动进入小窗、源矩形过渡以及小窗 ±10 秒快进/快退按钮。
- **小窗自由画布与平板分栏**：自由小窗下精简为沉浸播放覆层；专项适配小尺寸平板（如 REDMI K Pad，16:10 / sw600~719dp），支持三档分栏、一键剧场模式、双方向横屏与黑边字幕下沉。

#### 三、零拷贝播放、音质与网络管线
- **统一零拷贝 `SurfaceView` 直通**：支持 **HDR / Dolby Vision**，接入 API 35 `setDesiredHdrHeadroom` 精确控制 HDR 峰值亮度与视频通道直通。
- **LTPO VRR 与高刷弹幕**：视频帧率自动匹配屏幕刷新率，弹幕支持 120Hz 自适应渲染。
- **发烧级音频链路**：支持 **Dolby Atmos**、**Hi-Res FLAC**、空间音频（Spatializer）协商及后台 **DSP AudioOffload** 硬件解码省电。
- **真·听视频省流模式**：视频与直播均支持真实关断视频轨只播音频，并配 **±15 秒快捷跳转**、双击与连点累加。
- **硬核播放器交互**：3 帧胶片条拖拽预览、`0.05×` 精细倍速、深色环境光（Ambient Mode）、回退自动开字幕、规格徽章、极客统计浮层（Stats for Nerds，已预埋 API 37.2 `SurfaceView` 掉帧遥测）。
- **现代网络与预加载**：升级 **Media3 1.11.2 / OkHttp 5.5.1 / Coil 3.7.0**，接入 `HttpEngine` **HTTP/3** 与有界预加载管理器，切换 `MediaSessionService`。

#### 四、性能、包体与内存打磨
- **极简轻量**：R8 Full Mode 深度裁剪、单 DEX 构建，Release 安装包仅 **~12 MB**，移除启动跳板页，真机冷启动约 **240–260ms**。
- **列表与键盘流畅度**：全站列表补齐 `contentType` 复用池，评论区与聊天输入框接入 `imeNestedScroll` 键盘跟手联动。
- **动态内存预算**：接入 `onTrimMemory` 自适应缓存与空闲连接回收，并预接 API 37.2 `MemoryBudgetManager`。

#### 五、AI 总结、推荐流与日常体验增强
- **视频 AI 总结与导出**：澎湃半屏面板展示 B 站官方 AI 总结与大纲时间点一键跳转；支持将元信息、大纲、章节、全量时间轴字幕、热评勘误与高能弹幕峰值打包为精简口令或 `.md` 文档，一键复制、分享或拖入小窗 AI / 笔记。
- **首页推荐体验重做**：冷启动 3 秒内无感直刷最新推荐（避免每次进 App 都弹「有 10 条新推荐」打扰，滚动或交互后则自动延后防误触）；独立刷新游标 + 重复自动重试；不感兴趣支持原位模糊 5 秒撤销与屏外同类降权。
- **直播间升级**：对照 bdfun 补全观众榜、贡献榜、礼物、更多直播与关注；财富等级 / 粉丝牌行内展示、气泡弹幕、降噪过滤（进场 / 礼物）、上滑未读跳回底部胶囊、长按复制 / 本场临时屏蔽、下播检测遮罩与无缝画中画。
- **高频细节补完**：长评 6 行折叠、空降助手进度条点阵、关注列表实时搜索预览、视频封面保存到相册、关闭自动播放居中播放按钮、历史 / 稍后再看封面观看进度条。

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
python3 tools/setup-miuix.py

# Linux / macOS
bash ./gradlew :app:assembleDebug

# Windows
gradlew.bat :app:assembleDebug
```

公共组件已内化为仓库内的 `ui-kit/{adapter,components,theme-hyper,teakui}`（仅保留 HyperOS 4 路径，`BdFunTheme` 固定 `ThemeMode.Hyper` 与 `TeakUiStyle.style = 2`），宿主 `:TeakUI` 只包含 bdFun 专用设计适配。Miuix 固定快照与定制补丁由 `tools/setup-miuix.py` 与 `tools/miuix-patches/` 维护并准备到 `.local/miuix-*`。

bdFun 专属的播放器图标和材质接线见 [AdaptiveTeakUI 接入约定](docs/ADAPTIVE_TEAK_UI_INTEGRATION.md)。

必须先运行准备脚本；若设置 `MIUIX_SOURCE`，两个构建都会使用由同一版本脚本准备的指定快照。工具链为 AGP 9.5.3、Kotlin 2.5.0、Compose 1.13.0。
Release：

```bash
bash ./gradlew :app:assembleRelease
```

本地校验：

```bash
bash tools/local-check.sh --fast
bash tools/local-check.sh --changed HEAD
bash tools/local-check.sh --ci
```

其中 `--fast` 是快速静态门禁，`--changed [ref]` 只运行受变更影响的模块测试，`--ci` 对齐完整 Android CI。三者都要求 JDK 21。

如果本机没有配置 Android SDK，请在项目根目录创建 `local.properties`：

```properties
sdk.dir=/path/to/Android/Sdk
```

## 项目结构

```text
app/              主应用（applicationId: com.macisi.hyperbdfun，支持与原版 bdFun 共存）
TeakUI/           bdFun 专用设计适配
ui-kit/           内化自 AdaptiveTeakUI 的 HyperOS 公共组件库与静态矢量图标集
danmaku-engine/   基于 BiliPai / bytedance DanmakuRenderEngine 的弹幕渲染模块
```

公共页面骨架、玻璃材质、导航与主题内化自 [AdaptiveTeakUI](https://github.com/AritxOnly/AdaptiveTeakUI) 至 `ui-kit/`；宿主 `TeakUI/` 仅包含 bdFun 专用适配。

`danmaku-engine` 是 4.0 引入的独立弹幕渲染模块，负责弹幕解析、轨道计算和绘制，保留上游 Apache-2.0 版权与许可说明。

更多页面规范见 [页面规范](ui-kit/components/docs/PAGE_CHROME_SPEC.md)，第三方来源清单见 [来源清单](ui-kit/components/docs/PROVENANCE.md)。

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

1. 保留 `LICENSE`、`THIRD_PARTY_NOTICES.md`、[来源清单](ui-kit/components/docs/PROVENANCE.md)；
2. 对外分发修改版时，按 GPL-3.0 提供对应完整源码；
3. 不额外添加与 GPL-3.0 冲突的限制。

第三方依赖与许可说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 免责声明

- 本项目按“现状”提供，不对稳定性、可用性、安全性作任何保证。
- 所有视频、音频、图片、弹幕等内容版权归哔哩哔哩及相应权利人所有，本项目不主张任何内容权利。
- 因官方接口变更、策略调整或不可抗力导致的功能失效或损失，开发者不承担责任。
- 使用本项目即表示你已阅读并同意完整的使用须知；如不同意，请停止使用并删除本项目。
