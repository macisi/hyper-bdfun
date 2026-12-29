# CODING_STANDARDS.md — 代码规范与审查清单

> 供代码审查（`/code-review` Standards 轴）与改动自检使用。与 `tools/check-layering.py` / `checkKotlinSizes` 互补，聚焦自动化检查之外的设计与体验契约。运行时架构不变量、唯一共享原语与机械化棘轮门禁见 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) 与 `tools/check-architecture-invariants.py`。

---

## 1. 分层与尺寸硬线

- **尺寸上限**（由 `:tools:kotlin-audit:checkKotlinSizes` 强制）：单 `.kt` 文件 `<= 400` 行，单函数/方法 `<= 80` 行，参数 `<= 12` 个。改动接近 350 行的文件时，先拆分状态模型或子组件再修改。
- **模块依赖**（由 `tools/check-layering.py` 与 `tools/check-module-graph.py` 强制）：
  - `core/*`（`model` / `domain` / `common` / `application` / `navigation`）零 Android/Compose/OkHttp/JSON 依赖；
  - `application` 仅依赖 `domain` 与 `core:model`，禁止 `@Composable`；
  - `presentation` 仅依赖 `application` 与 `core:ui`（AdaptiveTeakUI + `TeakUI`），禁止直连 `infra` / `data` / `api.*()`；
  - `feature` 之间禁止直接 `import`，跨 feature 通信走 `core:navigation` 路由或 `core:application` 状态；
  - 宿主 `TeakUI/` 仅存放 `com.aritxonly.bdfun.design` 专用适配，通用 UI 组件放 AdaptiveTeakUI。
- **显式依赖注入**：新页面及已迁移页面（`space`、`comment`、`ui/player`、`ui/video` 等）禁止回查 `AppGraph.*` 或新增全局传参槽；入参通过 `Route` / Intent / StateHolder 显式传递。

---

## 2. HyperOS 4 / Miuix 原生 UI 规范

- **唯一主题入口**：生产页面统一使用 `BdFunTheme`（固定 `ThemeMode.Hyper` 与 `TeakUiStyle.style = 2`），禁止直接调用 `TeakUITheme` 或新增 Color / Origin 入口。
- **原生弹窗、底栏与指示器**（禁止新增 `androidx.compose.material3.{AlertDialog,ModalBottomSheet,CircularProgressIndicator}`）：
  - 对话框使用 `HyperAlertDialog`；
  - 底部抽屉使用 `MiuixBottomSheet`；**横屏弹出 `MiuixBottomSheet` 时必须限制最大高度**（参考 `CastDialog` / `rememberVideoSheetMaxHeight`），避免底部内容或按钮被裁切；
  - 加载指示器使用 `top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator`。
- **文本输入**：标准表单、设置与弹窗输入统一使用 Miuix `TextField`；仅需要特殊光绘/表情 Span 或无边框内联搜索栏的深度定制场景（如评论/私信富文本、顶栏嵌入搜索）允许使用 `BasicTextField`。
- **图标来源**：界面图标仅使用 `MiuixIcons.Regular.*`（缺语义时用 Basic / Glass）与 `LucideIcons`（24×24、1.75 描边）；首页顶栏消息入口保留 `MiuixIcons.Messages` 及原有尺寸配色。

---

## 3. Compose 与 Android 17 平台规范

- **获取宿主 Activity**：在 `@Composable` 中使用 `LocalActivity.current`，禁止 `LocalContext.current as? Activity`（会触发 Lint `[ContextCastToActivity]` Error）。
- **浮层玻璃防自采样**：绘制在播放器或 `LayerBackdrop` 录制层之上的全屏浮层（如评论面板、弹幕设置），必须在内部提供 `LocalTeakBackdrop provides null` 或挂载在录制层之外，防止 `RenderNode` 自引用导致栈溢出 SIGSEGV。
- **纯血 HyperOS 4 基线**：`minSdk = 37` / `targetSdk = 37` / `compileSdk = 37.2`；禁止新增低于 API 37 的兼容分支。
- **状态与错误模型**：新代码采用不可变 `UiState` + `StateFlow`（`mutableStateOf` 仅限 StateHolder 内部）与显式 `Result<T, AppError>`；网络请求只在 `infra:bili` 内切 `Dispatchers.IO`，禁止在主线程阻塞或自建裸 `Thread{}`。

---

## 4. 播放器、HDR 与系统媒体契约

- **HDR / 杜比视界直通保护**：
  - `PlaybackVideoOutputMode.Hdr`（HDR10 / HLG）与 `DolbyVision` **同等禁用 API 37 `SurfaceView.setBlurRegions`**，避免控件/胶囊触发 SurfaceFlinger GPU 模糊合成破坏 HWC HDR 直通；
  - 非镜像状态下禁止给视频 `SurfaceView` 外层套 `graphicsLayer`；
  - `desiredHdrHeadroom` 在播放 HDR / DV 期间保持系统默认 `0f`，交由系统 HBM/DVS 激发原生峰值亮度。
- **动态范围真值合并**：无论在线播放还是本地播放器，不能只靠画质 ID（`125`/`126`）或容器轨头判断 HDR，必须同步结合解码器实时 `telemetry.dynamicRange` / `AnalyticsListener.onVideoInputFormatChanged`。
- **多页共享 Window 的 HDR 租约**：复用同一个 `Activity.window`（如相关视频切页、竖屏滑页）时，`COLOR_MODE_HDR` 与 `PixelFormat.RGBA_1010102` 必须使用按 `Window` 引用计数的 `PlayerWindowHdrController`，防止旧页销毁 `restore()` 误清正在播放的新页 HDR。
- **控制中心与超级岛双通道封面**：设置媒体元数据时，除通知 `LargeIcon`（超级岛读取）外，必须同时向 `SessionPlayerAdapter` 填充 `MediaMetadata.artworkData`（控制中心与蓝牙 AVRCP 读取），并在 `Dispatcher.IO` 完成编码缓存。
- **关键链路联动**：修改播放器生命周期或呈现行为时，必须同步核验 **旋转、画中画（PiP）、后台播放、退出续播** 四条路径。

---

## 5. 代码风格、文案、日志与测试

- **风格与文案**：4 空格缩进；`kotlin.code.style=official`；注释用中文且解释“为什么”；模块内优先 `internal`；中文文案直接写在 Kotlin 里（暂不引入 `strings.xml`）；禁止新增未在 PR 中说明理由的第三方依赖。
- **日志边界**：禁止 `println`；调试日志统一使用 `LogCollector`（仅 debug 生效），禁止在 release 中启用 `FreezeWatchdog` 或日志写盘；拉取或展示日志前必须脱敏 URL/token/Cookie。
- **测试要求**：
  - `core:domain` 与纯逻辑修改必须补充纯 JVM 单元测试；
  - B 站接口与 mapper 修改必须附带基于真实返回样本的 JSON 单测，禁止猜测字段含义；
  - 禁止为了测试变绿而修改已有断言（原断言确属错误且说明原因除外）。
