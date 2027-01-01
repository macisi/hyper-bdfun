# CODING_STANDARDS.md — 代码与体验契约

> 聚焦自动化门禁之外的 HyperOS 4 UI、平台、播放器与测试契约（供开发自检与 `/code-review` Standards 轴使用）。
> 模块依赖方向、尺寸红线（400/80/12）、四条防复发铁律与棘轮门禁以 [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) 为唯一真相。

---

## 1. HyperOS 4 / Miuix 原生 UI 契约

- **唯一主题入口**：生产页面统一使用 `BdFunTheme`（固定 `ThemeMode.Hyper`、`TeakUiStyle.style = 2`）。
- **原生弹窗、抽屉与加载**：
  - 对话框使用 `HyperAlertDialog`；
  - 底部抽屉使用 `MiuixBottomSheet`，**横屏弹出时必须限制最大高度**（参考 `CastDialog` / `rememberVideoSheetMaxHeight`）防止按钮被裁切；
  - 加载指示器使用 Miuix `InfiniteProgressIndicator`。
- **文本输入**：标准表单、设置与弹窗输入统一使用 Miuix `TextField`；仅富文本表情/光绘 Span 或顶栏无边框内联搜索栏使用 `BasicTextField`。
- **图标来源**：界面图标统一使用 `MiuixIcons.Symbol.*`（类型为 `VariableSymbol`，经 `AppGlyph` 渲染，勿按 `ImageVector` 传参）与 `teakIcons.drawables.*`；首页顶栏消息入口保留 `MiuixIcons.Symbol.Messages` 及原配色尺寸。
- **玻璃形变菜单高度探测**：`TeakMorphMenuHost` / `GlassPopupColumn` 仅探测前 `8` 个直接子节点计算固有高度；超过 `8` 个直接子节点（含元信息条与分隔线）时须用单个 `Column(Modifier.fillMaxWidth())` 包裹内容，避免出现多余滚动条。
- **悬浮顶栏保护与大字号对齐**：`FloatingStatusBarChrome` 渐隐保护层须覆盖状态栏加整行顶栏高度，防止滚动内容在浮岛间隙硬切穿帮；双/多列网格标题设 `minLines = 2` 对齐底线，文字行高按 `fontScale` 动态保底以适配 `120%` 字号，操作按钮热区 ≥ `28–32dp`。
- **顶栏与操作行居中对齐**：自定义顶栏/操作行 `Row` 槽位（`navigationIcon`、`leading`、`actions`）显式声明 `verticalAlignment = Alignment.CenterVertically`，保持图标、头像与文字垂直中线一致。
- **平板竖屏导航边界**：`isWideFoldTopBar()` 覆盖 `16:10` 平板竖屏；底部导航左右拆分须走 `usesSplitWideNavigation`（横屏或宽度 ≥ `840dp`），`600–840dp` 平板竖屏保持居中收拢浮岛。
- **HyperOS 4 四层色阶与弹层规约**：遵循浅色 `Canvas #F3F3F3 / Card #FFFFFF / Sheet #F3F3F3→#FFFFFF`、深色 `Canvas #000000 / Card & Sheet #242424 / Sheet 二级容器 #363636–#434343` 的色阶递进；分组卡片与气泡菜单项间不画硬分割线；平底顶栏用无框图标，BottomSheet 顶栏对称且右侧操作 ≤ `2` 枚（完整 6 款系统 App 实测规范见 `.agents/skills/hyperos4-design-spec/SKILL.md`）。
- **刷新反馈与冗余控件克制**：下拉刷新后的提示横幅须等待刷新指示器完全回弹至 `Idle` 后再展示，避免与“刷新成功”文案重叠；分段/筛选条在仅剩 1 组时直接隐藏，不渲染无效控制行。
- **BottomSheet 排版阶梯与局部主题透传**：在 `HyperActionSheet` / `HyperWindowBottomSheet` 等紧凑弹层内使用 Miuix `BasicComponent`、`SwitchPreference`、`SmallTitle` 或 `MiuixTheme.textStyles.button` 时，不得直接沿用默认 `17sp`/`14sp` 排版（几乎与 `18sp` 弹层标题同大）；须通过局部 `MiuixTheme(colors = MiuixTheme.colorScheme, textStyles = ...)` 保留 `title4 = 18sp` 并将内部字号收紧至 `headline1 = 15sp` / `subtitle = 13sp` / `body2 = 12.5sp` / `button = 15sp`（整页设置用 `hyperSettingsTextStyles`），且**必须显式透传 `colors = MiuixTheme.colorScheme`** 防止深色配色丢失；弹层内二级卡片统一调用 `hyperSheetCardColor()`。

---

## 2. Compose、异步状态与 Android 17 契约

- **宿主 Activity**：在 `@Composable` 中统一通过 `LocalActivity.current` 获取（避免触发 Lint `ContextCastToActivity`）。
- **浮层玻璃防自采样**：绘制在播放器或 `LayerBackdrop` 录制层之上的全屏浮层，内部须设置 `LocalTeakBackdrop provides null` 或挂载在录制层之外，防止 `RenderNode` 自引用栈溢出。
- **纯血 API 37 基线**：直接面向 `minSdk 37` / `targetSdk 37` / `compileSdk 37.2`，不保留低版本兼容分支。
- **状态、异步写与 Effect**：
  - 新代码采用不可变 `UiState` + `StateFlow`（`mutableStateOf` 仅限 StateHolder 内部）与 `Outcome<T, AppError>`；网络 I/O 仅在 `infra:bili` 内切 `Dispatchers.IO`。
  - 跨协程/线程/`delay`/Binder 的落盘、回写与延迟动作须具备单队列串行、`generation` 校验或触发前捕获不可变快照。
  - `LaunchedEffect` / `DisposableEffect` 补齐真实依赖 key，可变回调统一经 `rememberUpdatedState` 读取。
- **列表分页四态**：列表/信息流验收覆盖首屏空、首屏错、多页按主键去重且按 `layoutInfo.totalItemsCount` 触底、非空翻页失败展示可点击重试且不死循环自动重试。
- **显式依赖注入**：新页与已迁移页通过 `Route` / Intent / StateHolder 显式传参，不回查 `AppGraph.*` 或新增全局传参槽。

---

## 3. 播放器、HDR 与系统媒体契约

- **零拷贝 `SurfaceView` 与 HDR 直通**：
  - `PlaybackVideoOutputMode.Hdr`（HDR10 / HLG）与 `DolbyVision` 同等禁用 API 37 `SurfaceView.setBlurRegions`，避免 SurfaceFlinger 退回 GPU 模糊合成破坏 HWC HDR 直通；
  - `desiredHdrHeadroom` 在 HDR / DV 期间保持系统默认 `0f`，交由系统 HBM/DVS 激发峰值亮度；
  - 视频槽直接驱动宿主布局尺寸与偏移，不对 `SurfaceView` 套 `rememberGraphicsLayer` 录制或无效 `BlendMode` 滤镜。
- **动态范围真值合并**：在线与本地播放器均联合画质 ID 与解码器实时 `telemetry.dynamicRange` / `onVideoInputFormatChanged` 判定 HDR。
- **共享 Window VRR / HDR 租约**：单窗口刷新率（`smartRefresh` / 在线与本地播放器 / `Surface`）与重叠 `COLOR_MODE_HDR` / `RGBA_1010102` 租约统一由 `WindowDisplayCoordinator` 仲裁与单次精确调度，仅 `WindowDisplayAdapters` 写窗口/Surface 硬件，避免旧页销毁误清当前页 HDR。
- **统一媒体控制与双通道封面**：统一走 Media3 `PlaybackMediaNotificationCoordinator`；更新元数据时在 `Dispatchers.IO` 编码封面，并同时填充通知 `LargeIcon`（超级岛）与 `SessionPlayerAdapter` `MediaMetadata.artworkData`（控制中心 / 蓝牙 AVRCP）。
- **四路径联动验收**：修改播放器生命周期或呈现逻辑时，同步核验 **旋转、画中画（PiP）、后台播放、退出续播** 四条路径。

---

## 4. 代码、日志与测试习惯

- **简洁习惯**：注释用中文且解释“为什么”；模块内优先 `internal`；简体中文文案直接写在 Kotlin（暂不迁 `strings.xml`）；引入第三方依赖前先向用户说明收益与体积影响。
- **日志边界**：调试日志统一走 `LogCollector`（仅 debug 生效，不开启 release 写盘或 `FreezeWatchdog`）；输出前脱敏 URL/token/Cookie。
- **默认可注入**：新建或重构 `StateHolder` / `Repository` / `Store` 时，对时钟（`clock: () -> Long`）、调度器（`dispatcher: CoroutineDispatcher`）、执行器（`executor: Executor`）与 `SharedPreferences` 提供带默认值的可注入参数或 `internal` 构造，支持毫秒级纯 JVM 单测。
- **复用共享夹具**：纯 JVM 工具（`FakeClock`、`ManualExecutor`）统一来自 `testFixtures(project(":core:common"))`，`MemorySharedPreferences` 来自 `testImplementation(project(":infra:testing"))`；仅在强依赖 `Window` / `MediaSession` / `NotificationManager` 的边界测试使用 Robolectric。
- **测试要求**：`core:domain` 与纯逻辑变更附纯 JVM 单测；B 站接口与 Mapper 变更附基于真实返回样本的 JSON 单测；不为了变绿修改原本正确的断言。
