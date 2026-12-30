# ARCHITECTURE.md — 运行时架构不变量与唯一原语

> 描述跨模块必须成立的运行时不变量、推荐共享原语与自动化棘轮门禁。代码风格、UI 控件与审查清单见 [`../CODING_STANDARDS.md`](../CODING_STANDARDS.md)。

## 1. 模块依赖方向（硬门禁）

由 `tools/check-layering.py` 与 `tools/check-module-graph.py` 强制执行：

- `core:model` / `core:common` / `core:domain` / `core:application` / `core:navigation`：纯 Kotlin，零 Android / Compose / OkHttp / JSON 依赖。
- `infra:bili` / `infra:storage` / `infra:playback`：实现 `core:domain` 契约，不依赖 `app` 或 `feature`。
- `feature:home` / `feature:video` 与 `app/.../feature/<name>`：feature 之间禁止直接互引。
- `presentation` 只依赖 `application` 与 UI 层，禁止直连 `infra` / `api.*()`；`Activity` 禁止直接访问 `AppGraph.api` 或 `infra:bili`。

## 2. 运行时架构不变量与唯一推荐原语

| 领域 | 不变量 | 唯一推荐原语 / 落点 | 自动守卫 |
| --- | --- | --- | --- |
| **账号与状态作用域** | `AppContainer` 中的所有状态持有者必须显式归类（账号隔离 / 进程级账号无关 / 临时棘轮）；懒加载资源切号清理不提前触发初始化 | `SessionResourceSlot`、`SessionResetRegistry`（`core/application`） | `AppContainerSessionScopeTest` |
| **播放页退出与悬浮圆盘** | 视频、直播间、本地视频与悬浮圆盘遵循同一套退出/保活策略，禁止在壳层写旁路判断 | `applyPlaybackPageExit`（`app/.../playback/VideoExitPlayback.kt`）、`BackgroundPlaybackPolicy`、`shouldShowBackgroundDisc` | `no_live_disc_policy_bypass`、`BackgroundPlaybackPolicyTest` |
| **异步分页与取消安全** | 所有分页/列表加载必须在 `try/finally` 中仅由当前代际释放 loading，并校验 owner 有效性；错误文案走统一映射；加载更多触发挂在页面 `scope` 而非自取消哨兵 | `PagedLoadGuard<K>`（`core/application`）、`AppError.messageOr` | `PagedLoadGuardTest`、`PgcFollowStateHolderTest` |
| **URL 与 HTTPS 归一化** | 禁止在各 Mapper/UI 手写 `//` 或 `http://` 升级逻辑；所有资源与媒体 URL 统一收敛到单一归一化入口 | `normalizeHttpsUrl` / `normalizeStrictHttpsUrl`（`core/common/BiliImageUrl.kt`）、`JSONObject.httpsUrl`（`infra/bili/mapper/JsonAccessors.kt`） | `no_duplicate_https_normalize`、`BiliImageUrlTest` |
| **B 站接口签名与契约** | 新增播放器元数据/字幕/进度请求必须使用 WBI 签名路径 `/x/player/wbi/v2`，API 与缓存传输禁止裸 `runCatching` 吞取消 | `infra/bili/` 签名请求封装、`cancellableCatching` | `no_unsigned_player_v2`、`no_bili_api_stdlib_run_catching` |
| **UI 壳层与弹窗关闭** | 禁止使用空壳 `TeakLoading`；`HyperAlertDialog` / `HyperWindowDialog` 的 `onDismissRequest` 不得被 `busy` 条件吞掉（防预测性返回锁死） | `InfiniteProgressIndicator`（Miuix） | `no_teak_loading_stub`、`no_busy_swallowed_dialog_dismiss` |
| **设置单一真相** | `settings-index.json` 的 `default` 必须与 `SettingsStateHolder` 初始默认值完全一致 | `indexedSettingBindings`、`JsonSettingsIndexCodec` | `SettingsIndexDefaultConsistencyTest`、`SettingsRoundTripTest` |
| **日志边界** | 生产代码禁止 `println(` | `LogCollector`（仅 debug 生效） | `no_production_println` |

## 3. 棘轮机制（Ratchet）

历史存量债务锁在 [`../config/architecture-ratchet.json`](../config/architecture-ratchet.json) 中，由 `tools/check-architecture-invariants.py` 接入 Gradle `checkLayering` 与 `tools/local-check.sh`：

- **只许降，不许升**：某文件的违规次数超过基线时立刻阻断 CI。
- **强制收紧**：某文件的违规次数**低于**基线（债务已修复）时同样报错，要求同步下调或删除该条基线，确保清理成果永久固化。
- `AppContainerSessionScopeTest.ratchetSessionLeakDebt` 与 `SettingsIndexDefaultConsistencyTest.knownDefaultDrift` 遵循相同的只降不升原则。

### 常用校验命令

```bash
python3 tools/check-architecture-invariants.py   # 单独检查静态棘轮
python3 tools/test_architecture_invariants.py    # 运行棘轮规则正反例单测
bash tools/local-check.sh --fast                 # 快速全量静态门禁
bash tools/local-check.sh --ci                   # 对齐 Android CI 的完整验证
```

## 4. 演进闭环与活文档预算

- **修一次，封一类**：可复发的结构性/逻辑性 Bug 修复后，优先补入 `tools/check-architecture-invariants.py` 或 JVM 契约测试；无法自动化的硬件/体验链路才写入 `CODING_STANDARDS.md` 或 `tools/adb-diag.sh`。
- **三次法则**：同一模式出现第 3 次时下沉为 `core/common` 或 `core/application` 下的小原语，并同步封堵旧写法。
- **活文档预算**：`AGENTS.md` `<= 70` 行、`docs/ARCHITECTURE.md` `<= 80` 行（由 `tools/git-hooks/pre-commit` 自动校验），过时方案保留历史快照标注不混入现行规范。
