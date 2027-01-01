# 视频播放功耗优化与真机实测归档

> 记录 `hyper-bdfun` 针对“视频播放功耗高于官方 B 站”反馈的四层定位、分阶段优化改造（Phase 1 → Phase 1b → Phase 2）及小米 HyperOS 4 真机实测数据（2027-01-01 归档）。

---

## 1. 测试环境与采样口径

- **测试机型**：Xiaomi `25053RT47C`（`d062da03`），HyperOS 4 / Android 17（`1280×2772` @ `520 dpi`，`font_scale=1.0`，`Night mode: yes`）。
- **测试版本**：`com.macisi.hyperbdfun`（Release R8 构建）对比官方客户端 `tv.danmaku.bili`（`9.25.0`）。
- **基准场景**：视频 `BV1RP2jzqE3Q`，竖屏内联播放，隐藏全部播放控件，开启常规弹幕。
- **采集口径**：每次重置 `dumpsys gfxinfo`，连续采集 **20 秒** 活跃播放窗口，并用 `dumpsys media_session` 校验窗口起止 `PlaybackState` 处于 `PLAYING(3)` 且播放进度正常推进约 `18s–20s`：
  - 进程总 CPU%：`/proc/$PID/stat` 的 `(Δutime + Δstime) / CLK_TCK / Δt × 100%`（单核满载为 `100%`，多核可超过 `100%`）。
  - 线程拆分：`top -H -b -n 4 -d 5 -p $PID` 取 4–5 个采样均值。
  - 帧耗时与合成栈：`dumpsys gfxinfo`、`dumpsys SurfaceFlinger`、`dumpsys display`。

---

## 2. 根因诊断（四层归因）

### 2.1 无弹幕对照组确认核心瓶颈
关闭弹幕后，`bdFun`（Release）总 CPU 降至 **`47.30%`**（`top -H` `47.52%`，`RenderThread` 接近 `0%`）；开启弹幕基线为 **`124.75%`**，中间 **`~77%` 的单核 CPU 增量几乎全部源自弹幕触发的渲染与合成开销**。

### 2.2 根因拆解
1. **弹幕帧率与离屏开销（Phase 1 解决）**：
   - 默认未开启 60Hz 弹幕限帧（120Hz 全速重绘）；
   - 原文本弹幕无位图缓存，每帧直接走 `StaticLayout` / `canvas.drawText` 排版重绘；
   - 原实现通过 `View.alpha` / Compose `graphicsLayer { alpha }` 设置弹幕整体透明度，导致每帧触发 HWUI 离屏 `saveLayer` 拷贝。
2. **全窗 `LayerBackdrop` 误包播放器（Phase 1b 解决）**：
   - `VideoScreenLayout` 通过 `TeakRootPageLayout` 把实时玻璃录屏 `layerBackdrop(pageBackdrop)` 挂在包含 `VideoDetailPlayerWindow` 的整窗根容器上，导致每次弹幕重绘都会触发 `RenderThread` 重录 `1280×2772` 离屏材质快照（`IssueDraw` P50 约 `10.1ms`）。
3. **普通 `View` 弹幕拖累全窗 `VRI` 重绘（Phase 2 解决）**：
   - 改造前 `DanmakuView` 宿主在 `VRI[VideoActivity]` 内，每次 `invalidate()` 仍以 60fps 驱动 `1280×2772` 整窗 Compose/HWUI 走查与合成。
   - 官方 B 站采用 **双 `SurfaceView`（视频 `SurfaceView` + 透明弹幕 `SurfaceView`）** 交由 SurfaceFlinger/HWC 硬件直合（`DEVICE(2)`），空闲时 `VRI` 仅约 `~2 fps`。
4. **外部 ROM 白名单差异**：
   - 官方 `tv.danmaku.bili` 命中 HyperOS ROM `PRIORITY_MIUI_REFRESH_RATE` 白名单将系统刷新率锁在 `60.00 Hz`；第三方包名即使下发窗口 `preferredRefreshRate` 与 `Surface.setFrameRate(60f)`，系统面板仍可能保持 `120 Hz` 调度。但在 Phase 2 移除 `VRI` 重绘后，总 CPU 已低于官方客户端。

---

## 3. 分阶段优化方案与代码落点

### Phase 1（方案 A-1：弹幕渲染轻量化与默认 60Hz）
- 默认开启 `danmakuLowRefresh`（60fps 上限），并为既有用户补充一次性迁移：`DanmakuSettingsStateHolder.kt`、`SettingsMigrations.kt`、`settings-index.json`、`catalog.js`。
- 新引入 `16MB` `TextBitmapCache` 复用文本弹幕位图；移除 `View.alpha` / Compose `graphicsLayer { alpha }` 层级透明，将透明度下沉至 `TextDrawItem.kt` 与 `BitmapDrawItem.kt` 的 `Paint.alpha` 直绘，消除整层离屏 `saveLayer`。
- 降频弹幕时钟空转：[`PlayerDanmakuEffects.kt`](../feature/video/src/main/kotlin/com/aritxonly/bdfun/feature/video/presentation/player/PlayerDanmakuEffects.kt) 与 [`VideoPlayerEntry.kt`](../feature/video/src/main/kotlin/com/aritxonly/bdfun/feature/video/presentation/player/VideoPlayerEntry.kt) 在无 mode 7–9 高级弹幕时将 `frameMs` 同步间隔由 16ms 降至 200ms。
- 补齐播放 VRR 策略：`RefreshRatePolicy.kt`、`WindowDisplayCoordinator.kt`、`WindowDisplayAdapters.kt`。

### Phase 1b（方案 A-2：隔离播放器 `LayerBackdrop` 与窗口帧率提示）
- `TeakRootPageLayout` 新增 `captureContentBackdrop` 控制（[`TeakRootPage.kt`](../ui-kit/components/src/main/kotlin/com/aritxonly/teakui/chrome/TeakRootPage.kt)、[`TeakActivityScaffold.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/ui/TeakActivityScaffold.kt)、[`VideoActivityContent.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/ui/video/VideoActivityContent.kt)）；[`VideoScreenLayout.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/ui/video/VideoScreenLayout.kt) 将 `VideoDetailPlayerWindow` 移出 `layerBackdrop(pageBackdrop)` 采样树，仅播放器下方详情区域保留玻璃背景源。
- `WindowDisplayAdapters.kt` 同步写入 `window.attributes.preferredRefreshRate`（并于重获焦点时经 `resetVrrCache()` 穿透缓存强制重下发）；[`MainActivity.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/MainActivity.kt) 在 `onResume`/`onPause` 动态切换 `preferredRefreshRate`，避免透明详情窗下残留 120Hz 投票；[`BdFunActivity.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/BdFunActivity.kt) 在 `dispatchTouchEvent` 上报 `windowDisplayCoordinator.recordWindowTouch()`（配 200ms 节流）保障半屏评论区 120Hz 跟手与非播放页快速退档。

### Phase 2（方案 B：独立透明 `DanmakuSurfaceView`）
- **`danmaku-engine` 渲染宿主抽象与模块边界**：
  - 新增 [`DanmakuRenderHost.kt`](../danmaku-engine/src/main/java/com/bytedance/danmaku/render/engine/DanmakuRenderHost.kt)、[`DanmakuFrameScheduler.kt`](../danmaku-engine/src/main/java/com/bytedance/danmaku/render/engine/DanmakuFrameScheduler.kt) 与 [`DanmakuSurfaceView.kt`](../danmaku-engine/src/main/java/com/bytedance/danmaku/render/engine/DanmakuSurfaceView.kt)：抽取 `DanmakuView` 与 `DanmakuSurfaceView` 共用 Choreographer 帧调度器并统一采用纯 API 37 基线写法；`DanmakuSurfaceView` 继承 `SurfaceView`，调用 `setZOrderMediaOverlay(true)` + `holder.setFormat(PixelFormat.TRANSLUCENT)`，使用 `holder.lockHardwareCanvas()`、`PorterDuff.Mode.CLEAR` 与 `controller.draw(...)`，并对自身透明覆盖层直接调用 `Surface.setFrameRate(..., FRAME_RATE_COMPATIBILITY_DEFAULT, CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS)` 与 `View.setRequestedFrameRate(...)`。
  - **架构边界说明**：`danmaku-engine` 为独立渲染子模块，`DanmakuSurfaceView` 仅以 `DEFAULT` 兼容模式投票弹幕覆盖层帧率（暂停/休眠即撤回为 `0f`），不写视频主层 `FIXED_SOURCE`，与 `app`/`feature` 经 `WindowDisplayAdapters` 统一治理视频 Surface 职责正交，属于有意保留的模块边界例外（另见 [`ARCHITECTURE.md`](ARCHITECTURE.md) §2）。
  - 更新 [`DanmakuView.kt`](../danmaku-engine/src/main/java/com/bytedance/danmaku/render/engine/DanmakuView.kt)、[`KotlinExtensions.kt`](../danmaku-engine/src/main/java/com/bytedance/danmaku/render/engine/utils/KotlinExtensions.kt)、[`ByteDanceDanmakuEngine.kt`](../danmaku-engine/src/main/java/com/android/purebilibili/danmaku/engine/ByteDanceDanmakuEngine.kt) 与 [`DanmakuRenderView.kt`](../danmaku-engine/src/main/java/com/android/purebilibili/danmaku/engine/DanmakuRenderView.kt)（默认保持 `useSurfaceView = false` 向后兼容）。
- **播放器接入与边界回退**：
  - [`PlayerSurfaceSlots.kt`](../feature/video/src/main/kotlin/com/aritxonly/bdfun/feature/video/presentation/player/PlayerSurfaceSlots.kt) 与 [`PlayerSurface.kt`](../feature/video/src/main/kotlin/com/aritxonly/bdfun/feature/video/presentation/player/PlayerSurface.kt) 注入 `LocalDanmakuUseSurfaceView`：常规横竖屏与小窗启用 `SurfaceView`；`PortraitFeed`（`VerticalPager` + 遮罩）与 SDR `TextureView` 镜像模式自动回退普通 `View`，避免与 `TextureView` 洞穿冲突。
  - [`DanmakuLayer.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/presentation/player/danmaku/DanmakuLayer.kt) 对 `AndroidView` 包裹 `key(renderView)`，[`DanmakuEngineEffects.kt`](../app/src/main/kotlin/com/aritxonly/bdfun/presentation/player/danmaku/DanmakuEngineEffects.kt) 补充 `renderView` / `engine` 依赖键；`LiveDanmakuOverlay` 维持默认 `View` 模式以避免洞穿 `LiveAudioOnlyBackdrop`。
  - 新增 [`DanmakuSurfaceViewTest.kt`](../danmaku-engine/src/test/java/com/android/purebilibili/danmaku/engine/DanmakuSurfaceViewTest.kt) 覆盖宿主绑定、帧率切换与 Surface 生命周期。

---

## 4. 全阶段 20s 实测数据对比

| 阶段 / 对照组 | `/proc` 总 CPU | `top -H` 均值 | `RenderThread` | 主线程（UI） | `gfxinfo` P50 / P90 | GPU P50 / P90 | 合成架构与关键观察 |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| `bdFun` 无弹幕对照（Release） | `47.30%` | `47.52%` | `~0%` | `2.12%` | `36ms / 40ms`（42 帧稀疏） | `8ms / 9ms` | 仅视频单 `SurfaceView`，弹幕关闭下限 |
| `bdFun` Baseline（`2.5.4` Release） | `124.75%` | `119.92%` | `71.70%` | `16.70%` | `10ms / 10ms` | `3ms / 4ms` | 120fps 全窗 `VRI` + 全窗 `LayerBackdrop` |
| `bdFun` Phase 1 | `114.85%` | — | `65.08%` | — | `14ms / 16ms` | `2ms / 3ms` | 60fps 全窗 `VRI` + 16MB 缓存 + 零 `saveLayer` |
| `bdFun` Phase 1b | `87.15%` | — | `29.60%` | `14.80%` | `8ms / 10ms` | `2ms / 3ms` | 60fps 全窗 `VRI` + 播放器移出 `LayerBackdrop`（`IssueDraw` P50 `10.1ms → 4.09ms`） |
| **`bdFun` Phase 2（当前）** | **`65.15%`**（较基线 `-47.8%`） | **`62.85%`** | **`11.43%`**（较基线 `-84.1%`） | **`11.57%`** | **`5ms / 5ms`** | **`2ms / 3ms`** | 双 `SurfaceView DEVICE(2)`（视频 `z=0` + 透明弹幕 `1280×720 60Hz z=1`），`VRI[VideoActivity]` (`z=2`) 空闲保持 `frame=100` |
| 官方 B 站（`9.25.0`） | `72.10%` | `78.58%` | `< 1.8%` | `4.76%`（另 `CRON.Main 14.46%`、`ijk_ext_render 11.36%`） | `7ms / 13ms` | `1ms / 2ms` | 双 `SurfaceView DEVICE(2)` + HyperOS 60Hz ROM 白名单 |

> 说明：Phase 2 的 `top -H` 四核线程主要分布为 `MediaCodec_loop` (`11.83%`)、`cisi.hyperbdfun` (`11.57%`)、`RenderThread` (`11.43%`，此时仅服务 `1280×720` `DanmakuSurfaceView` 的 HWUI blit，不再遍历 `1280×2772` 全窗 Compose 树)、`bdFun-MediaPrel` (`11.33%`)；`20.153s` 窗口内 `PlaybackState` 从 `52019ms` 连续推进至 `70028ms`。

---

## 5. 真机功能验收与关键护栏

### 5.1 已验证清单
- **门禁**：`bash tools/local-check.sh --fast`（`files=1613 callables=27030 violations=0`）与 `bash tools/local-check.sh --ci`（包含 `:danmaku-engine:testDebugUnitTest`、`:app:testDebugUnitTest`、`:app:lintDebug`）全量通过。
- **内联播放与层级**：隐藏控件下弹幕滚动清晰、背景完全透明；点按弹幕弹出操作浮窗（点赞/复制/举报/更多）、显示控件与字幕均正确叠加在 `DanmakuSurfaceView` 上方。
- **横屏全屏与退出**：横屏（`ROTATION_90`，`2772×1280`）下 `Background for SurfaceView` 正常垫纯黑边、无透底，退出全屏回竖屏内联续播正常无残影。

### 5.2 开发与复测注意事项
- 禁止给 `DanmakuSurfaceView` 调用 `setBackgroundColor(...)`（会触发 `SurfaceView` 在 `VRI` 中绘制并遮挡底层视频）。
- 在 `PortraitFeed`、SDR `TextureView` 镜像模式和 `LiveDanmakuOverlay`（含 `LiveAudioOnlyBackdrop`）中继续走 `useSurfaceView = false` 回退路径。
- 复测功耗对比时务必在 `t = 0` 和 `t = 20s` 核对 `dumpsys media_session` 的 `PlaybackState` 为 `PLAYING(3)` 且进度推进，避免播到末尾停顿导致失真。

```bash
# 20s 播放功耗标准化采集片段（d062da03）
PID=$(adb -s <serial> shell pidof com.macisi.hyperbdfun | tr -d '\r')
adb -s <serial> shell dumpsys gfxinfo com.macisi.hyperbdfun reset >/dev/null
T0=$(date +%s.%N); P0=$(adb -s <serial> shell cat /proc/$PID/stat | awk '{print $14+$15}')
adb -s <serial> shell "top -H -b -n 4 -d 5 -p $PID" > top.txt &
sleep 20
T1=$(date +%s.%N); P1=$(adb -s <serial> shell cat /proc/$PID/stat | awk '{print $14+$15}')
wait
adb -s <serial> shell dumpsys gfxinfo com.macisi.hyperbdfun > gfxinfo.txt
adb -s <serial> shell dumpsys SurfaceFlinger > sf.txt
```
