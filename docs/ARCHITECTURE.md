# ARCHITECTURE.md — 运行时架构不变量与唯一原语

> 跨模块必须成立的运行时不变量、共享原语与自动化棘轮门禁。代码风格与 UI 规范见 [`../CODING_STANDARDS.md`](../CODING_STANDARDS.md)。

## 1. 模块依赖方向（硬门禁）

由 `tools/check-layering.py` 与 `tools/check-module-graph.py` 强制执行：
- `core:*`：纯 Kotlin，零 Android / Compose / OkHttp / JSON 依赖与 B 站 HTTP 路径。
- `infra:bili` / `infra:storage` / `infra:playback`：实现 `core:domain` 契约，不依赖 `app` 或 `feature`；`infra:bili` 对上仅暴露深门面 `BiliData`，`android.*` 仅限边缘适配器 `BiliHost.kt` 与 `BiliCookieJar.kt`。
- `feature:home` / `feature:video` 与 `app/.../feature/<name>`：feature 之间禁止直接互引。
- `presentation` 禁止直连 `infra` / `api.*()`；`Activity` 禁止直接访问 `AppGraph.api` 或 `infra:bili`。

## 2. 运行时架构不变量与自动守卫

| 领域 | 不变量与唯一原语 | 自动守卫 |
| --- | --- | --- |
| **账号与状态作用域** | `AppContainer` 全部状态显式归类并接入 `SessionResourceSlot` / `SessionResetRegistry`（含冷启动 `effectiveAccountMid`）；Window 租约用 `decorView` tag + `WeakReference`；`MainActivity` 固定 `singleTop` + 非栈底单实例守卫 | `AppContainerSessionScopeTest`、`MainActivityEntryPolicyTest`、`no_static_window_weak_map`、`main_activity_single_top` |
| **播放退出与媒体** | 在线播放页统一走 `PlayerPageLifecycle`（`requestHandOff()` 单一收口），本地视频页小窗复用 `PipWindowLifecycle`，悬浮圆盘走 `shouldShowBackgroundDisc`；统一 Media3 `PlaybackMediaNotificationCoordinator`；视频浏览栈与 `Returning To Player` 唯一真相收口 `VideoBrowsingSession`（经 `VideoBrowsingTransitionPort` 接转场，禁顶层 `"fromVideoPage"`/`"rootFromVideoPage"` extra）；视频层保持零拷贝 `SurfaceView` 布局排布 | `PlaybackMediaNotificationCoordinatorTest`、`VideoBrowsingSessionTest`、`no_scattered_request_hand_off`、`no_live_disc_policy_bypass`、`no_platform_media_session`、`no_surface_view_graphics_layer_record`、`no_runtime_from_video_page_extra` |
| **听视频续播与播放源** | 前台 `Player Page` 与后台 `Floating Disc` 共用 `ListenContinuationCoordinator`（模式/曲终/队列/15s 预载）；播放源准备、URL 刷新、音轨切换与错误降级统一收口 `PlayerSourceCoordinator` | `ListenContinuationCoordinatorTest`、`ListenContinuationPreloadAndStepTest`、`PlayerSourceCoordinatorTest` |
| **登录会话、IM 与路由** | TV/Web 登录、登出与 OAuth 刷新经 `BiliSessionCoordinator` 单点收口；Web-VC / App-gRPC 双传输 IM 经 `BiliImClient`（`ImTransport`）归一化；参数化 Activity 跳转统一走 `Route` / `RouteIntents` | `BiliSessionCoordinatorTest`、`BiliImClientTest`、`RouteIntentsTest`、`RouteJsonCodecTest` |
| **主壳频道与搜索会话** | 首页 5 频道滚动/预热/刷新由类型化 `HomeChannelRegistry` 统一分发；Compose 滚动状态（`LazyGridState`/`LazyListState`/`LazyStaggeredGridState`）必须留在组合树内（`rememberLazy*State()`），禁止进程单例直接构造持有；顶栏与底栏搜索共用带 `generation` 取消防护的 `ShellSearchSession` | `HomeChannelRegistryTest`、`HomeFeedScrollPolicyTest`、`ShellSearchSessionTest`、`no_singleton_compose_scroll_state` |
| **播放窗口与旋转** | 点播 / 直播 / 本地统一由 `PlaybackWindowCoordinator` 单点裁决全屏、方向锁、重力感应与系统栏（经 `PlaybackWindowPort` 唯一适配器写 `requestedOrientation` 与 Insets） | `PlaybackWindowCoordinatorTest`、`no_scattered_requested_orientation`、`no_scattered_playback_insets_write` |
| **显示与刷新率租约** | 单窗口 VRR（`smartRefresh` / 播放器 / Surface）与重叠 HDR 租约由 `WindowDisplayCoordinator` 统一仲裁与单次精确调度，仅 `WindowDisplayAdapters` 写窗口/Surface 硬件（独立模块 `danmaku-engine` 的 `DanmakuSurfaceView` 自管弹幕覆盖层 `DEFAULT` 帧率提示，不写视频 `FIXED_SOURCE`） | `WindowDisplayCoordinatorTest`、`no_scattered_window_vrr_write`、`no_scattered_window_hdr_write`、`no_scattered_surface_frame_rate` |
| **详情/媒体库/评论/消息会话** | 视频详情与竖屏预加载走 `VideoDetailSession`（4 子 holder `internal`）；媒体库走 `LibrarySession`；主评论/楼中楼/单套操作器/定位走 `CommentSession`；消息草稿与已读回执经 `MessageStateFactory` + `MessageReadReceiptBus` 随账号重置 | `VideoDetailSessionTest`、`LibrarySessionTest`、`CommentSessionTest`、`MessageStateFactoryTest` |
| **异步分页与取消安全** | 分页走 `PagedLoadGuard` / `try/finally` + 代次校验；带 Header 网格按 `totalItemsCount` 触底；API/传输禁用裸 `runCatching` | `PagedLoadGuardTest`、`no_header_unaware_cards_paging`、`no_bili_api_stdlib_run_catching` |
| **URL / 签名 / UI / 日志** | URL 走 `normalizeHttpsUrl`/`httpsUrl`；播放器走 `/x/player/wbi/v2`；禁空壳 `TeakLoading`、禁 `busy` 吞弹窗关闭、禁 `println` | `no_duplicate_https_normalize`、`no_unsigned_player_v2`、`no_teak_loading_stub`、`no_busy_swallowed_dialog_dismiss`、`no_production_println`、`no_bili_http_path_in_domain` |
| **设置单一真相** | `settings-index.json` 的 `default` 必须与 `SettingsStateHolder` 初始默认值完全一致 | `SettingsIndexDefaultConsistencyTest`、`SettingsRoundTripTest` |

## 3. 四条防复发铁律

1. **作用域先于状态**：新建缓存/持久化/全局状态前先明确 `AccountScoped(mid)`、`ActivityScoped` 或 `ProcessScoped`；账号级必须按 `mid` 分桶或接入 `SessionResetRegistry`。
2. **异步写必带顺序或代次契约**：跨协程/线程/`delay`/Binder 的落盘与回写，必须具备单队列串行、`generation` 校验或触发前捕获不可变快照之一。
3. **升级即删旧路（单一真相）**：底层替换（渲染、协议、会话 ID、Tab、播放管线）时同步清除旧入口与双轨假设，不留两套写入口或两套 ID 规则。
4. **列表四态齐备**：列表/信息流验收固定覆盖「首屏空、首屏错、多页去重与 `totalItemsCount` 触底、非空翻页失败可点击重试」。

## 4. 棘轮机制（Ratchet）

存量债务锁在 [`../config/architecture-ratchet.json`](../config/architecture-ratchet.json)，由 `tools/check-architecture-invariants.py` 接入 `checkLayering` 与 `tools/local-check.sh`：
- **只许降，不许升**：超过基线阻断 CI；低于基线同样报错，强制同步收紧。
- `AppContainerSessionScopeTest.ratchetSessionLeakDebt` 与 `SettingsIndexDefaultConsistencyTest.knownDefaultDrift` 同理。

```bash
python3 tools/check-architecture-invariants.py   # 单独检查静态棘轮
python3 tools/test_architecture_invariants.py    # 棘轮规则正反例单测
bash tools/local-check.sh --fast                 # 快速全量静态门禁
bash tools/local-check.sh --ci                   # 对齐 Android CI 的完整验证
```

## 5. 演进闭环与活文档预算

- **修一次，封一类**：可复发 Bug 修复后优先补入 `tools/check-architecture-invariants.py` 或 JVM 契约测试；硬件/体验链路写入 `CODING_STANDARDS.md`。
- **共享测试夹具**：纯 JVM 夹具在 `testFixtures(project(":core:common"))`，Android 内存桩在 `:infra:testing`（零生产依赖）。
- **代码尺寸红线（400/80/12）**：由 `:tools:kotlin-audit:checkKotlinSizes` 守卫（单文件 `<= 400` 行、函数/Lambda `<= 80` 行、参数 `<= 12` 个）；拆分超长 Composable 时，先将同源状态/回调收拢为轻量 Holder/Options 对象再提取子函数，改完后先跑 `--fast` 即时校验。
- **活文档预算**：`AGENTS.md` `<= 70` 行、`docs/ARCHITECTURE.md` `<= 80` 行（由 `tools/git-hooks/pre-commit` 自动校验）；领域术语见 [`../CONTEXT.md`](../CONTEXT.md)。
