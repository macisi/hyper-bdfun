# AGENTS.md — hyper-bdfun 工作指引

面向小米 HyperOS 4 + Android 17（`minSdk 37` / `targetSdk 37` / `compileSdk 37.2` / JDK 21）的第三方 B 站客户端。

## 1. 硬约束

- **远端仓库**：**只推送 `hyper`**（`git@github.com:macisi/hyper-bdfun.git`），**严禁向 `origin`（上游 `QxTeak/bdFun`）推送任何分支或标签**。
- **密钥安全**：**严禁读取或打印 `keystore.properties`**。
- **包名与版本**：应用 ID 为 `com.macisi.hyperbdfun`（debug 自动加 `.debug`），Kotlin namespace 保持 `com.aritxonly.bdfun`。默认版本号唯一真相在 `app/build.gradle.kts` 的 `releaseVersion`（当前 `2.7.0`）；发版须同步更新 `CHANGELOG.md` 与 `app/build.gradle.kts`（及本处版本说明）。
- **尺寸红线**：单 `.kt` 文件 `<= 400` 行，单函数 `<= 80` 行，参数 `<= 12`（`checkKotlinSizes` 强校验）。
- **文案与主题**：简体中文硬编码在 Kotlin（暂不迁 `strings.xml`）；UI 统一走 `BdFunTheme` + Miuix。
- **真机操作边界**：默认只做本地编译与 JVM 测试，不自动装机或操作真机，除非用户明确要求。

## 2. 本地校验入口

首次检出先准备固定 UI 快照：
```bash
python3 tools/setup-adaptive-teakui.py && python3 tools/setup-miuix.py
git config core.hooksPath tools/git-hooks
```

日常开发与提交前使用统一脚本（自动定位 JDK 21 与 `GRADLE_USER_HOME`）：
```bash
bash tools/local-check.sh --fast    # ~3s：checkKotlinSizes + checkLayering + tools 单测
bash tools/local-check.sh --quick   # 核心模块单测（core/playback/video/app）
bash tools/local-check.sh --ci      # 对齐 Android CI：全量 JVM 单测 + :app:lintDebug + 发布脚本测试
bash tools/local-check.sh --apk     # --quick + :app:assembleDebug
```

> Gradle 任务名注意：`core:*`、`adaptive-teakui:segment-compiler` 是纯 JVM 模块（任务为 `:test`），`app`、`infra:*`、`feature:*`、`danmaku-engine`、`TeakUI` 是 Android 模块（任务为 `:testDebugUnitTest`）。推送后务必同步跟踪 `Android CI` 与 `Android 发布` 两条工作流结果。

## 3. 双轨目录边界速查

| 职责 | 唯一落点（勿再猜错模块前缀） |
| --- | --- |
| **独立 Gradle Feature（仅 2 个）** | `feature/home/`、`feature/video/` |
| **其余 App 内 Feature** | `app/.../feature/<name>/`（含 `settings` / `library` / `space` / `live` / `message` / `mine` 等）与 `app/.../presentation/` |
| **播放器四层边界** | Activity/Window/VRR/HDR 租约在 `app/.../ui/` & `app/.../playback/`；编排与手势在 `feature/video/.../presentation/`；ExoPlayer/MediaSession/前台保活在 `infra/playback/`；策略与遥测模型在 `core/domain/` & `core/application/` |
| **B 站 API / 缓存 / 弹幕** | 网络与 Mapper 在 `infra/bili/`；设置与进度存储在 `infra/storage/`；弹幕引擎在 `danmaku-engine/` |
| **UI 组件库** | 公共组件在 `.local/AdaptiveTeakUI-*`（Miuix 0.9.5-rc01）；`TeakUI/` 仅存 `com.aritxonly.bdfun.design` 专用适配 |

*(其中 `app/.../` 简写自 `app/src/main/kotlin/com/aritxonly/bdfun/`。)*

## 4. 高频踩坑

- **主界面 120Hz 与平板豁免**：手机端 `MainActivity` 固定 120Hz（底栏实时玻璃录屏所需，勿删）；平板端（`isTabletDevice`）豁免锁帧交还系统自适应调度。
- **浮层玻璃自采样 SIGSEGV**：播放器或 `LayerBackdrop` 之上的全屏浮层必须设置 `LocalTeakBackdrop provides null` 或移出录制层，否则 `RenderNode` 自引用栈溢出崩溃。
- **R8 fullMode**：`android.enableR8.fullMode=true`，涉及反射或序列化改动须验证 `:app:assembleRelease`。
- **真机调试日志**：`FreezeWatchdog` 与 `LogCollector` 仅在 debug 生效；日志在 `files/bdFun-logs/current.log`（或 `adb-diag.sh logs`），输出前务必脱敏。
- **Miuix/AGP 锁版本**：升级 Miuix 须同步对齐 AGP / Kotlin / Compose，不得破坏 composite build。

## 5. 按需文档指针（Context Pointers）

- **新增页面/Tab/接口/设置项或修改状态作用域、播放生命周期、分页加载前必读（运行时不变量、唯一原语与棘轮门禁）**：[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- **编码规范、Miuix 控件约束、HDR/MediaSession 契约与审查清单**：[`CODING_STANDARDS.md`](CODING_STANDARDS.md)
- **发版流程、`CHANGELOG.md` 规范与自动更新清单**：[`docs/RELEASING.md`](docs/RELEASING.md)
- **播放器缓冲恢复、画中画与后台保活**：[`docs/PLAYBACK_BUFFER_RECOVERY.md`](docs/PLAYBACK_BUFFER_RECOVERY.md)
- **CI 检查、签名测试包与 16KB 对齐**：[`docs/CI.md`](docs/CI.md)
- **Kotlin 尺寸审计与模块化边界结论**：[`docs/KOTLIN_SIZE_AUDIT.md`](docs/KOTLIN_SIZE_AUDIT.md)、[`docs/MODULARIZATION_REVIEW.md`](docs/MODULARIZATION_REVIEW.md)
- **真机只读诊断（HDR / MediaSession / 日志 / 截图）**：[`tools/adb-diag.sh`](tools/adb-diag.sh)
