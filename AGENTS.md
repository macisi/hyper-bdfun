# AGENTS.md — hyper-bdfun 工作指引

面向小米 HyperOS 4 + Android 17（`minSdk 37` / `targetSdk 37` / `compileSdk 37.2` / JDK 21）的第三方 B 站客户端。

## 1. 红线护栏

- **远端仓库**：只推 **`hyper`**（`git@github.com:macisi/hyper-bdfun.git`）；严禁向 `origin`（上游 `QxTeak/bdFun`）推送任何分支或标签（`pre-push` 强拦截）。
- **密钥与脱敏**：严禁读取、打印或提交 `keystore.properties` / `*.jks`；输出日志前脱敏 token、Cookie 与带鉴权 URL。
- **人工闸门**：未经用户明确指令，不执行 `git commit`、`git push`、打 tag、发版或真机装包/操作。
- **包名与版本真相**：应用 ID 为 `com.macisi.hyperbdfun`（debug 加 `.debug`），Kotlin namespace 保持 `com.aritxonly.bdfun`；版本号唯一真相在 `app/build.gradle.kts` 的 `releaseVersion`。

## 2. 协作节奏（Solo + Agent）

- **先核实再改动**：批量修复或复杂重构前先读源码核实根因与方案，获用户确认后再动代码；不打表面补丁。
- **修一次封一类**：结构性 Bug 修复后，同步补入 `tools/check-architecture-invariants.py` 或 JVM 契约单测，防止回潮。
- **校验闭环**：循环修复与 UI 微调跑 `--fast`（~3s）或 `--changed`，最终交付/提交前跑一次 `--ci` 收口；涉及真机观感、HDR 或通知体验时，由用户口令装 debug 验收后再发版。
- **上游选择性同步**：跟进 `origin`（上游 `QxTeak/bdFun`）提交时，按 HyperOS 4 设计语言、纯血 API 37 架构与克制设置项原则做筛选取舍，不盲目全量同步。

## 3. 常用校验命令

```bash
bash tools/local-check.sh --fast           # ~3s：checkKotlinSizes + checkLayering + tools 单测
bash tools/local-check.sh --changed [ref]  # 增量：先快速门禁，再仅跑受变更影响的单测
bash tools/local-check.sh --quick          # 核心模块单测（core/playback/video/app）
bash tools/local-check.sh --ci             # 对齐 Android CI：全量 JVM 单测 + :app:lintDebug + 脚本测试
bash tools/local-check.sh --apk            # --quick + :app:assembleDebug
```

> 任务名差异：`core:*` 为纯 JVM 模块（`:test`）；其余 Android 模块（含 `ui-kit:*`）为 `:testDebugUnitTest`。推送后同步跟踪 `Android CI` 与 `Android 发布` 工作流。

## 4. 双轨目录速查

| 职责 | 唯一落点 |
| --- | --- |
| **独立 Gradle Feature（仅 2 个）** | `feature/home/`、`feature/video/` |
| **其余 App 内 Feature** | `app/.../feature/<name>/` 与 `app/.../presentation/` |
| **播放器四层边界** | Activity/Window/VRR/HDR 租约在 `app/.../ui/` & `app/.../playback/`；编排与手势在 `feature/video/.../presentation/`；ExoPlayer/MediaSession/保活在 `infra/playback/`；策略模型在 `core/domain/` & `core/application/` |
| **B 站 API / 缓存 / 弹幕** | 网络与 Mapper 在 `infra/bili/`；设置与进度存储在 `infra/storage/`；弹幕引擎在 `danmaku-engine/` |
| **UI 组件库** | `com.aritxonly.teakui.*` 源码全部在 `ui-kit/`（窗口断点 `adapter/`、壳与控件 `components/`、HyperOS 顶栏与材质 `theme-hyper/`，Miuix 锁版本见 `tools/setup-miuix.py`）；顶层 `TeakUI/` 仅存 `com.aritxonly.bdfun.design` 适配 |

*(注：`app/.../` 简写自 `app/src/main/kotlin/com/aritxonly/bdfun/`。)*

## 5. 高频非显性踩坑

- **主界面 120Hz 与平板豁免**：手机端 `MainActivity` 固定 120Hz（底栏实时玻璃录屏所需，勿删）；平板端（`isTabletDevice`）豁免锁帧交还系统自适应调度。
- **R8 fullMode**：`android.enableR8.fullMode=true`，涉及反射或序列化改动须验证 `:app:assembleRelease`。
- **调试日志与依赖锁定**：`FreezeWatchdog` / `LogCollector` 仅在 debug 生效（`files/bdFun-logs/current.log`）；升级 Miuix 须同步对齐 AGP / Kotlin / Compose。

## 6. 按需文档指针

- 新增页面/Tab/状态/缓存/接口，或核对四条防复发铁律与棘轮门禁 → [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- 编写 UI/Miuix/Compose/播放器/HDR/媒体通知，或执行代码审查 → [`CODING_STANDARDS.md`](CODING_STANDARDS.md)
- 整理 `CHANGELOG.md`、升版本或打 Tag 发版 → [`docs/RELEASING.md`](docs/RELEASING.md)
- 修改播放器缓冲恢复、画中画或后台保活 → [`docs/PLAYBACK_BUFFER_RECOVERY.md`](docs/PLAYBACK_BUFFER_RECOVERY.md)
- 查阅播放功耗诊断、分阶段优化与真机基准数据 → [`docs/PLAYBACK_POWER_OPTIMIZATION.md`](docs/PLAYBACK_POWER_OPTIMIZATION.md)
- 首次初始化环境、排查 CI、16KB 对齐或签名构建 → [`docs/CI.md`](docs/CI.md)
- 真机只读诊断（HDR / MediaSession / 日志 / 截图） → [`tools/adb-diag.sh`](tools/adb-diag.sh)
