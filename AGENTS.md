# AGENTS.md — bdFun 开发与重构指南

> **这份文件是给谁看的**：任何在本仓库工作的 AI 编码助手（Codex / Claude / OpenCode / Cursor 等），以及新加入的人类协作者。
> **它解决什么问题**：AI 每次都是"失忆上岗"——不知道项目现状、不知道哪里不能碰、不知道团队约定的写法。这份文件就是它的**入职手册**。
> **怎么维护**：架构或约定变了，先改这份文件，再改代码。文件末尾有变更记录。

---

## 0. 三条铁律（如果只读一段，读这里）

1. **不许破坏现有体验。** 任何改动必须满足：能编译、能装机、能回滚。不确定就问，不要"顺手优化"。
2. **新代码必须分层；旧代码按当前架构收口原则逐步搬，不在旧代码上继续加深耦合（历史任务卡见 `docs/MIGRATION_TODO.md`）。**
3. **B 站接口的字段含义不许猜。** 拿不准就看真实返回、看 `docs/` 里的对齐文档，或问人。猜错字段名的代价是线上白屏。

### 子代理协作

处理 bdFun 的排查、实现、审查或验证任务时，默认至少启动一个子代理；独立任务可并行委派，并明确范围、避免同时修改同一文件。主代理负责拆解、等待、核对结果并交付。简短问答可直接回复。子代理的模型和推理强度按当前环境实际可用的选项选择。

提交 PR 时，推送后由执行者跟踪该提交对应的 CI 到结论；失败时检查失败日志，修复后重新推送并跟踪新提交。主代理复核最终提交和 CI 结果。

---

## 1. 项目是什么

- **bdFun**：第三方哔哩哔哩 Android 客户端（非官方，仅学习研究）。
- **包名**：应用 ID 为 `com.macisi.hyperbdfun`（debug 构建自动加 `.debug` 后缀，两者可共存）；Kotlin 源码包名与 namespace 仍是 `com.aritxonly.bdfun`，不要跟着改。
- **技术栈**：Kotlin 2.4.21 + Jetpack Compose 1.13.0 + AdaptiveTeakUI（Hyper 使用 Miuix 0.9.5-rc01）+ OkHttp + Media3/ExoPlayer + Coil。
- **主题**：只面向 HyperOS，生产入口统一走 `BdFunTheme`（[BdFunTheme.kt](app/src/main/kotlin/com/aritxonly/bdfun/ui/BdFunTheme.kt)），固定 `ThemeMode.Hyper` 与 `TeakUiStyle.style = 2`。页面不要直接调用 `TeakUITheme`，也不要新增 Color / Origin 主题入口；AdaptiveTeakUI 中的其他系统适配保留给其他项目。
- **系统要求**：`minSdk 37` / `targetSdk 37` / `compileSdk 37.2` / JDK 21。
- **界面语言**：简体中文，文案直接写在 Kotlin 里（**历史现状，暂不引入 `strings.xml`**，见 §4）。

### 构建命令

```bash
# 新检出时准备两个 UI 源码快照
python3 tools/setup-adaptive-teakui.py
python3 tools/setup-miuix.py

# Windows
gradlew.bat :app:assembleDebug
gradlew.bat :app:testDebugUnitTest
gradlew.bat :danmaku-engine:test

# Linux / macOS
./gradlew :app:assembleDebug
```

**构建前必须知道的三件事**：

1. 先运行 `python3 tools/setup-adaptive-teakui.py` 和 `python3 tools/setup-miuix.py`。宿主组合构建组件库根工程，双方共用该固定检出中 `.local/` 下的定制 Miuix 快照；缺失时构建失败。`MIUIX_SOURCE` 可显式指定由相同组件库脚本准备的快照。
2. 每次构建会把时间戳写进 `BuildConfig.BUILD_STAMP` / `BUILD_TIME`；`versionName` 由 `releaseVersion`（默认 `2.6.0`）决定，debug 只加 `-debug` 后缀，不要为了时间戳改版本逻辑。
3. 可以用 `-Ppkg=com.example.app` 覆盖应用 ID 做实验，不加时 debug 应用 ID 是 `com.macisi.hyperbdfun.debug`。

---

## 2. 目录地图（当前）

| 位置 | 内容 | 状态 |
|---|---|---|
| `app/src/main/kotlin/com/aritxonly/bdfun/` | 约 30 个 Activity | 生命周期、旋转、画中画、媒体键、下载服务 |
| `.../bdfun/ui/` | Compose 界面与部分业务逻辑 | 仍含历史耦合，新页面按 feature 分层 |
| `.../bdfun/data/` | 旧入口兼容、模型与缓存 | `BiliApi` 已是 `BiliBackend` 转发壳；设置已拆到 `feature/settings` + `infra/storage` |
| `.../bdfun/AppGraph.kt` | 进程级服务定位器，委托 `AppContainer` | 仍有展示层直接读取；新代码优先显式依赖 |
| `.../bdfun/App.kt` | Application 生命周期与 `BdFunApp` 主壳 | 启动初始化在此收口 |
| `.../bdfun/ui/PlayerUiState.kt` | `VideoPageBus` / `PlayerUiState` / `ReplyTarget` | 全局 Bus，迁移期保留 |
| `.../top/yukonga/miuix/kmp/effect/bg/` | 背景特效（随项目内联的 miuix 片段） | 纯 UI，与业务无关 |
| `TeakUI/` | bdFun 专用设计适配 | 公共组件位于固定版本 AdaptiveTeakUI |
| `danmaku-engine/` | 弹幕解析与渲染引擎 | 已分层，测试覆盖较高，按既有接口扩展 |
| `core/model/` | 纯 Kotlin 业务模型 | 主模型 |
| `core/common/`、`core/domain/` | 格式化、结果类型、仓储接口与纯业务策略 | 不依赖 Android/Compose |
| `core/application/`、`core/navigation/` | 跨屏 Session / Playback / Queue 等控制器与 Route 契约 | 已投入使用，仍在收口 |
| `app/.../di/AppContainer.kt` | 进程依赖创建与初始化 | AppGraph 委托 |
| `infra/bili/` | HTTP/签名/业务分片/mapper/仓储实现 | 已从 app 迁入，原入口转发 |
| `infra/storage/` | 旧设置文件适配、搜索历史 JSON 编码 | 原存储格式兼容 |
| `app/.../feature/settings/` | 五组纯 StateFlow 控制器与逐字段 UI 投影 | 有字段测试与升级比对 |
| `tools/` | 源码/模块依赖检查、Kotlin PSI尺寸审计、固定 Miuix 快照准备脚本 | Python 3 |
| `docs/` | 架构审查、对齐文档、来源说明 | |

### 现状（2026-12 实测；精确数量会变，改前以当前源码和审计为准）

- `:app` 仍是主体：约 30 个 Activity、`presentation`/`ui` 与 15 个 app 内 feature 包承载大部分界面和业务；只有 `:feature:home`、`:feature:video` 是独立 Gradle 模块。不要再按“补齐所有 feature 模块”作为默认目标，见 `docs/MODULARIZATION_REVIEW.md`。
- 早期拆分已完成：`BiliApi` 是兼容转发壳，设置拆到 `feature/settings` 与 `infra/storage`，`core/application` 已有 Session/Playback/Queue 等控制器，`AppGraph` 实际委托 `AppContainer`；剩余问题主要是展示层直接读取与进程级单例。
- 全量 JVM 测试约 2,100 项（2026-12 实测），普通 CI 会全量执行；`:app` 约 100 个测试文件。新逻辑仍按 §7 补测试。

---

## 3. 目标架构（重构完成后长这样）

> 历史目标图，不是必须继续拆分的清单；模块化取舍见 `docs/MODULARIZATION_REVIEW.md`，当前只有 `:feature:home`、`:feature:video` 是物理模块。

完整论证见 **`docs/ARCHITECTURE_REVIEW.md`**；这里只给执行时需要的部分。

```
:app                   组装壳：路由表 + AppContainer(依赖注入) + 启动逻辑
feature:*              按业务切：home / video / dynamic / message / search /
                       space / library / live / settings / onboarding
                      每个内部四层：presentation → application → (domain)
core:model             实体与值对象（纯 Kotlin）
core:domain            仓储接口 + 纯业务策略（纯 Kotlin，无 Android/网络/JSON）
core:application       跨屏状态：Session、PlaybackController、DownloadQueue
core:navigation        路由契约（feature 之间不互相依赖）
core:common            结果类型、错误、日志、格式化
core:ui                = AdaptiveTeakUI 公共组件契约；宿主 :TeakUI 只保留业务适配
infra:bili             HTTP、签名、Cookie、各业务 Api 分片、dto、mapper
infra:storage          设置(DataStore)、播放进度、下载缓存
infra:playback         ExoPlayer 适配、后台播放 Service、媒体通知、画中画
```

### 依赖规则（违反即打回）

| 规则 | 说明 |
|---|---|
| `presentation` **只能**依赖 `application` 与 `core:ui` | 不许出现 `api.xxx()`、不许 `import okhttp/org.json` |
| `application` **只能**依赖 `domain` 与 `core:model` | 不许出现 Compose 的 `@Composable` |
| `domain` **零依赖** | 不许出现 `import android.*` / `okhttp3` / `org.json` / `coil` |
| `infra` 实现 `domain` 的接口 | 只被 `:app` 在启动时装配，`feature` 看不见实现 |
| `feature` 之间禁止互相 `import` | 跨 feature 走 `core:navigation` 契约或 `core:application` 状态 |
| 完成标准 | 单文件 ≤ 400 行，单函数 ≤ 80 行，单函数参数 ≤ 12 个 |

> **模块名对照**：上图是目标架构。公共 UI 使用 AdaptiveTeakUI 的 `:teakui`；宿主 `:TeakUI` 是 bdFun 专用适配层，不应放入通用组件。其余模块的现状以 Gradle 配置和迁移清单为准。

### 迁移期的"双轨制"

新旧代码会并存一段时间，按下面办：

1. **新功能一律写在新位置**（feature/core/infra），不写进 `BiliApi` 和巨型 Composable。
2. **搬旧代码只做"搬迁"**：不改行为、不改逻辑、不顺手重命名。要改行为，另开一个任务。
3. **搬完就删旧文件**，不留 `XxxOld.kt` / 注释掉的副本 / 双写。
4. **一个 PR 只做一件事**，PR 描述里写任务编号（如 `P1-03`）。

---

## 4. 代码约定（从现有代码提炼，不是凭空规定）

| 项 | 约定 |
|---|---|
| 缩进 / 风格 | 4 空格；`kotlin.code.style=official`；项目**没有** ktlint/detekt 配置，别引入 |
| 注释 | **中文**，解释"为什么这么做"，不解释"这行在干嘛" |
| 可见性 | 模块内部优先 `internal`，只有跨模块契约才 `public` |
| Composable 命名 | 大写驼峰（`VideoGridCard`）；`@Composable` 只出现在 presentation 层 |
| 状态 | 新代码用**不可变 `UiState` + `StateFlow`**；`mutableStateOf` 只允许出现在 StateHolder 内部 |
| 错误处理 | 旧代码大量 `runCatching{}.getOrNull()`（历史写法，允许保留）；**新代码用显式 `Result<T, AppError>` 或领域错误类型** |
| 日志 | 用 `data/LogCollector.kt`（仅 debug 生效，内存 3000 行、文件 2MB 上限）；**禁止 `println`** |
| 依赖 | 版本锁在 `gradle/libs.versions.toml`；**新增依赖必须在 PR 里写明理由与替代方案评估** |
| 文案 | 中文硬编码（现状）。不要"顺手"迁移到 `strings.xml`，那是独立任务 |
| 网络 | 不要在主线程；网络实现位于 `infra:bili`，其分片 API 内部已 `withContext(Dispatchers.IO)`，新代码沿用这个边界 |
| 线程 | 不要自己 `Thread{}`（少数历史代码除外）；用 coroutines |

---

### 图标规范

- 界面图标只使用官方 MIUIX 和项目内的 Lucide 350。MIUIX 有同语义的 `MiuixIcons.Regular.*` 时，显式选用 Regular。Regular 缺少该语义或状态时，可使用官方 MIUIX 的 Basic、Glass 等图标。
- Lucide 统一从 `LucideIcons` 获取，通过 AdaptiveTeakUI 的 `tools/icons/generate_lucide.py` 生成。Lucide 上游以描边宽度调线重，本项目将 350 固定为 24×24 视口上的 1.75 单位描边。拓展图标须登记固定来源并沿用同一生成流程。
- 新增或更换按钮时，复用同语义的图标，保持状态、点击范围和无障碍文案。应用标识、第三方品牌标识和用户内容按各自来源展示。
- 首页顶栏的消息入口保留原有 `MiuixIcons.Messages`、尺寸和配色。

## 5. 常见任务手册

### 5.1 新增一个 B 站接口

1. 先用真实请求确认路径、参数、返回字段（别猜）。
2. 落点：`infra:bili` 下对应分片（`VideoApi` / `CommentApi` / …）。
3. 写 `dto`（只描述 JSON 结构）+ `mapper`（转成 `core:model` 的实体）。
4. 在 `core:domain` 的仓储接口上加方法；实现放 `infra:bili`。
5. 补 mapper 单测：拿一段**真实返回的 JSON 字符串**当固定样本。
6. 迁移期如果 UI 还要走旧的 `BiliApi`，就加一个薄转发，**不要复制逻辑**。

### 5.2 新增一个页面

1. 新页面放对应 `app/.../feature/<名字>/`（已物理模块化的除外），内部 `presentation/` + `application/`；只有确有必要且符合 `docs/MODULARIZATION_REVIEW.md` 时才新建 Gradle feature 模块。
2. 路由写在 `core:navigation` 的契约里，`Activity`/导航壳只负责传参。
3. 页面入参**必须显式**，不许写进全局传参槽。
4. 首屏状态要有三种：加载中 / 空 / 出错（现有页面的通病是只有"加载中"和"空白"）。

### 5.3 新增一个设置项

1. 落点：`core:domain` 的 `SettingsRepository` 分组接口（外观 / 播放 / 弹幕 / 消息 / 通用）。
2. 存储实现放 `infra:storage`；**不要**再往兼容入口 `SettingsStore` 里加字段，新字段加到 `feature/settings` 的分组控制器。
3. 默认值必须写在一个地方（不要在 UI 里散落 `?: 80`）。
4. 涉及播放器/弹幕的，要在设置页和实际生效处都验证一遍。

### 5.4 改播放器行为

1. 先看现有回归测试（`app/src/test/kotlin/com/aritxonly/bdfun/ui/VideoExitOwnershipTest.kt`、`core/application` 的 PlaybackSession/Queue 测试、`infra:playback` 的 reclaim/notification 测试）与 `docs/PLAYBACK_BUFFER_RECOVERY.md`；不要绕过已有决策逻辑。
2. 播放器的三个敏感点：**旋转、画中画、后台播放**。改任意一个，另两个必须回归验证。
3. 后台播放的入口在 `ui/BackgroundPlayback.kt` + `BackgroundPlaybackService.kt` + `MediaPlayback.kt`，三处状态要一致。
4. 自动暂停/恢复的逻辑有单测（`app/src/test/.../VideoExitOwnershipTest.kt` 等），别绕过。

### 5.5 改弹幕渲染

`danmaku-engine` 里已有清晰分层（`parser` / `engine` / `render` / `control`），**按它的接口扩展，不要在 `app` 里写渲染逻辑**。改动必须补测试——它是全项目测试最全的模块，别拉低水位。

---

## 6. 已知坑（真实踩过 / 代码里写死的约束）

| 坑 | 说明 |
|---|---|
| Miuix 版本锁 | composite build 不能混 AGP 版本，升级 Miuix 要同时对齐 AGP / Kotlin / Compose |
| 主界面限帧 | 手机端 `MainActivity` 固定请求 120Hz（「信息流帧率」设置项已移除，60Hz 设备由系统降级）；平板端（`isTabletDevice`）豁免 `preferredRefreshRate`，交由系统自适应刷新率调度（兼容 144Hz 等面板）。静止降帧/播放帧率由「智能刷新率」单独处理（平板端同样交还系统）。手机端底栏玻璃每帧要录整屏，**别删手机端这段**，否则会掉帧 |
| `BUILD_STAMP` | 每次构建写入构建时刻；`versionName` 由 `releaseVersion` 决定，debug 加 `-debug` 后缀 |
| debug 包名 | 自动加 `.debug` 后缀；`-Ppkg=` 会覆盖并**取消**该后缀 |
| `minSdk 37` | 只面向 Android 17 基线，不要加低于 37 的降级兼容代码 |
| `FreezeWatchdog` | 只在 debug 启动（由 `AppContainer` 初始化）。别在 release 打开 |
| `LogCollector` | release 不初始化、不写文件；只有 debug 有崩溃记录 |
| 真机调试日志 | debug 日志在 `files/bdFun-logs/current.log`，主线程冻结在 `files/freeze.log`；用 `adb shell run-as <debug应用ID> cat ...` 拉取。logcat 环形缓冲可能为空，优先看应用日志；输出前脱敏 URL/token |
| 大量 `remember` 状态 | 屏幕旋转/进程回收会丢；现有 `*Memory` 单例是补丁。新代码不要再加这种补丁 |
| 全局传参 | 历史 `AppGraph.pendingXxx` 已清理；新页面入参走 `Route` / Intent 显式传递，禁止新增全局传参槽 |
| R8 fullMode | `android.enableR8.fullMode=true`；反射/序列化相关改动要在 release 构建下验证 |
| 浮层玻璃自采样 | 画在播放器/录制层之上的浮层（如全屏评论面板）若继续读 Activity 根部的 `LayerBackdrop`，`RenderNode` 会形成「底片里包含采样方」的自引用，`prepareTreeImpl` 递归到栈溢出直接 SIGSEGV。当前解法是面板内 `LocalTeakBackdrop provides null`（玻璃退化为平面底）；更好的解法是把浮层挂到 `layerBackdrop` 录制层之外 |

---

## 7. 测试与验证

**默认边界**：除非任务明确要求验证，只做本地编译和 JVM 测试；不安装 APK、不操作真机/模拟器，真机验收由维护者执行。

```bash
gradlew.bat :danmaku-engine:test          # 快，先跑这个
gradlew.bat :app:testDebugUnitTest        # app 逻辑测试
gradlew.bat :app:assembleDebug            # 最终必须过
```

全量 JVM 测试与 CI 模块列表以 `.github/workflows/architecture.yml` 的 `Run all JVM unit tests` 为准；只跑 `:app:testDebugUnitTest` 不代表全量通过。架构/模块边界改动另跑 `./gradlew checkLayering`。

**硬要求**：

- `core:domain` 及任何纯逻辑的新增/修改，**必须**有纯 JVM 测试（不启模拟器、不联网）。
- 覆盖不到的 UI 改动，在 PR 中列出需由维护者执行的**手动验收清单**。视频相关至少覆盖：进入播放 → 切清晰度 → 切分P → 全屏旋转 → 画中画 → 后台播放 → 退出 → 重新进入恢复进度。
- 不许为了让测试过而改测试的断言（除非原断言本身就是错的，且 PR 里说明）。

---

## 8. 文档索引

| 文件 | 内容 |
|---|---|
| `docs/ARCHITECTURE_REVIEW.md` | 历史架构审查与目标分层（背景参考；现状以当前审计为准） |
| `docs/KOTLIN_SIZE_AUDIT.md` | Kotlin PSI完整尺寸基线、实际超标清单与严格任务 |
| `docs/MIGRATION_TODO.md` | 历史归档任务卡（勿按当前待办领取） |
| `docs/REFACTOR_COMPLETION_AUDIT.md` | 2026-11-13 完成度快照（测试数/包名已过期，仅参考已做事项） |
| `docs/MODULARIZATION_REVIEW.md` | 2026-11-13 模块化复盘（暂不批量拆模块的结论可参考） |
| `docs/GLOBAL_OBJECT_AUDIT.md` | 2026-11-13 全局对象快照（历史口径） |
| `docs/SCOPE_AND_CACHE_AUDIT.md` | 2026-11-13 作用域与内存补丁快照（初始化归属已变化） |
| `docs/CI.md` | CI 检查、真机签名测试包与环境配置 |
| `docs/DEADLINER_GLASS_SYNC.md` | 玻璃材质与 Deadliner 的同步约定 |
| `docs/HYPERPILI_DYNAMIC_ALIGNMENT.md` | 动态页与上游实现的对齐说明 |
| `docs/HYPERPILI_MESSAGE_ALIGNMENT.md` | 消息页与上游实现的对齐说明 |
| `.local/AdaptiveTeakUI-<revision>/components/docs/PAGE_CHROME_SPEC.md` | 页面骨架规范（运行 setup 脚本后可见） |
| `.local/AdaptiveTeakUI-<revision>/components/docs/PROVENANCE.md` | 组件来源与许可（运行 setup 脚本后可见） |
| `docs/AGENTS_CHECKPOINTS.md` | AGENTS §10 历史检查点原文归档（2026-11-11 至 2026-12-16） |
| `README.md` | 面向用户的介绍与构建说明 |

---

## 9. 给 AI 助手的工作流程（建议照做）

1. **先读**：本文件；历史背景读 `docs/ARCHITECTURE_REVIEW.md`，模块化取舍读 `docs/MODULARIZATION_REVIEW.md`；其余架构审计是 2026-11-13 历史快照，现状以本页、源码和 CI 为准；`docs/MIGRATION_TODO.md` 仅作历史归档参考。
2. **再定位**：用搜索找真实调用点，不要凭文件名猜。
3. **小步改**：只做当前任务明确要求的事；扩大的部分记下来，另开任务。
4. **自检**：对着 §3 的依赖规则表和 §3 的完成标准（行数/参数）检查一遍。
5. **报告**：说明改了什么、为什么、怎么验证的、有什么没做。

---

## 10. 变更记录

2026-11-11 至 2026-12-16 的逐条迁移/实现检查点已原文归档至 [`docs/AGENTS_CHECKPOINTS.md`](docs/AGENTS_CHECKPOINTS.md)。按需查阅历史约束，不再把流水账写回本文件；新的通用规则请直接补到对应章节。

| 日期 | 变更 | 作者 |
|---|---|---|
| 2026-11-11 | 初版：现状盘点、目标分层、依赖规则、约定、已知坑 | 架构审查 |
| 2026-12-27 | 校正包名与现状，补充当前状态文档导航、手动验收边界和真机日志约定，移除模型专用子代理指令 | AI |
| 2026-12-27 | 历史检查点原文迁入 docs/AGENTS_CHECKPOINTS.md；技术内容保留 | AI |
