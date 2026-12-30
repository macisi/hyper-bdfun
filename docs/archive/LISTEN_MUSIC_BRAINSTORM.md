# 听音乐场景体验打磨脑暴（CoolApk 玩家向 P0 / P1 / P2 方案）

> **文档定位**：围绕 HyperBili（`bdFun-hyperos4`）的「听视频」与后台音频续播能力，面向 B 站重度听歌/听播客/听 ASMR 用户群，结合酷安 Android 玩家社区的实用主义与 HyperOS 4 交互审美，输出产品与工程落地的演进方案。
> **范围声明**：本文档为纯体验与架构脑暴方案（R2-Doc），**不对应本轮未授权的业务代码改动**；文中所涉「单曲播放」能力属于本轮 R2-Code 既定交付基座。

---

## 一、现状盘点：HyperBili 已具备的音频与听视频基座

在设计新体验前，先锚定仓库中**已经实现**的能力与真实模块落点，避免重复造轮子：

| 能力域 | 已实现现状（Already Implemented） | 源码落点（真实路径） |
| :--- | :--- | :--- |
| **听视频模式入口与双态视图** | 支持半屏与全屏「听视频」界面；进入后关闭视频渲染轨、保留封面模糊氛围背景、15 秒快进/退、上/下一集与拖动进度条 | `feature/video/.../fullscreen/FullscreenAudioMode.kt`<br>`feature/video/.../inline/InlinePlayerAudioMode.kt`<br>`feature/video/.../player/PlayerInlineBindings.kt` |
| **「单曲播放」与连播策略** | 听视频已内置 `ListenPlayMode`（`Sequential` 顺序播放 / `SinglePlay` 单曲播放 / `SingleLoop` 单曲循环 / `ListLoop` 列表循环），通过 `ListenPlayModeChip` 在半屏与全屏「听视频」直接切换并伴随胶囊反馈；选择「单曲播放」时 `playbackContinuation(..., singleTrackPlay = true)` 强制返回 `PlaybackContinuation.Stop` 并由 `resolvePlayerContinuation` 与普通视频 `fsAutoPlayNext` 隔离 | `core/domain/.../PlaybackContinuationPolicy.kt`<br>`feature/video/.../fullscreen/FullscreenAudioMode.kt`<br>`feature/video/.../inline/InlinePlayerAudioMode.kt`<br>`feature/video/.../player/PlayerContinuationEffects.kt`<br>`feature/video/.../player/VideoPlayerUiState.kt` |
| **后台续播与桌面唱片挂件** | 退出视频页无缝交棒 `ExoPlayer` 至前台服务保活，主页底部悬浮可拖拽/旋转寻址/长按倍速的「后台唱片」 | `infra/playback/.../AndroidBackgroundPlayback.kt`<br>`infra/playback/.../PlaybackForegroundService.kt`<br>`core/application/.../BackgroundDiscPlayback.kt`<br>`app/.../presentation/player/disc/BackgroundPlayDisc.kt` |
| **仅播音频流省流基础** | 「默认仅播声音」策略（关 / 仅移动网 / 始终）、后台且非画中画自动关闭视频轨、直播纯音频流降级兜底 | `core/domain/.../AudioOnlySaverPolicy.kt`<br>`core/application/.../BackgroundQueueLoader.kt` |
| **高解析音质与音频偏好** | 识别标准 AAC / 杜比全景声（`E-AC-3 JOC`）/ Hi-Res 无损（`FLAC`）并生成徽标与规格摘要；支持 `Auto/Dolby/HiRes/Standard` 手动选轨及硬件 `Spatializer` 空间音频探测 | `core/domain/.../PlaybackPolicy.kt`<br>`core/application/.../PlaybackAudioTrackInfo.kt`<br>`infra/playback/.../HyperAudioCapabilities.kt`<br>`infra/playback/.../HyperAudioTrackInfo.kt` |
| **DSP 音效、倍速与蓝牙补偿** | 自研 WSOLA 变速不变调处理器、RMS 动态收敛响度均衡器（避开平台 `LoudnessEnhancer` 削波）、蓝牙设备连接检测与声画延迟补偿 | `infra/playback/.../tempo/TempoAudioProcessor.kt`<br>`infra/playback/.../LoudnessNormalizationAudioProcessor.kt`<br>`app/.../playback/PlayerBluetoothAssembly.kt`<br>`app/.../ui/BluetoothAudio.kt` |
| **定时关闭与空降助手基础** | 支持设置定时关闭时间戳（`fsSleepAt`），到点暂停播放；支持 SponsorBlock 片段加载与 `Off / Prompt / Auto` 跳过策略 | `feature/video/.../player/PlayerContinuationEffects.kt`<br>`core/domain/.../SponsorSegmentPolicy.kt`<br>`feature/video/.../player/PlayerSponsorPresentation.kt` |
| **HyperOS 4 超级岛基础接入** | 媒体通知携带 `miui.focus.param.media` 实现超级岛上岛与拖拽分享；通用 `xiaomiFocusIslandExtras` 胶囊协议封装；`HyperLiveUpdateNotifier` 统一仲裁通知 ID 防双胶囊冲突 | `infra/playback/.../XiaomiMediaIsland.kt`<br>`infra/playback/.../TeakMediaNotificationProvider.kt`<br>`infra/playback/.../MediaPlaybackSession.kt`<br>`app/.../playback/HyperLiveUpdateNotifier.kt` |

---

## 二、总体分级路线（CoolApk 玩家社区视角）

酷安玩家对「B 站当播放器使」的核心诉求非常直接：**省电省流、切歌不卡、队列好用、别乱跳过头、锁屏/车机/超级岛好控、音质标识明明白白**。按投入产出比与痛点烈度划分为 **P0 / P1 / P2** 三级：

- **P0（高频刚需 · 补齐"能当音乐 App 用"的最小闭环）**：播放队列抽屉与随机/循环重构、真·纯音频省流链路、定时关闭渐弱与"播完本首停止"、系统耳机拔出即停与 AVRCP 队列联动。
- **P1（体验质感 · 拉满听歌沉浸感与社区玩法）**：歌词 / CC 字幕 / 热评时间轴双视图、Hi-Res / Dolby 音质直显与流控策略、SponsorBlock 音乐段智能联动、封面取色氛围光与 HyperOS 4 流体动效、无缝切歌（Gapless）。
- **P2（极客与生态 · 差异化护城河）**：HyperOS 4 超级岛实时歌词/倒计时胶囊、Crossfade 交叉淡入淡出、防误触锁屏与车载大字模式、响度均衡场景预设与音频链路可视化面板。

---

## 三、分模块深度脑暴方案

### 模块 1：核心听歌链路（队列、省流、去广告、音质、切歌）

#### [P0] 1.1 队列 / 收藏夹 / 合集歌单抽屉（Queue Drawer）
- **痛点**：目前 `PlaybackQueueStateHolder` 在后台默默维护稍后再看/历史/收藏夹队列，但「听视频」全屏/半屏及主页唱片挂件上**看不到完整待播队列**，也无法临场插播、拖拽排序或移除不想听的曲目；`BackgroundQueueLoader` 目前只支持单步 `skip(delta)`，没有全局播放模式（如随机播放）概念。
- **交互设计**：
  - 在 `FullscreenAudioMode` 右侧/底部及 `BackgroundPlayDisc` 上滑/展开面板中提供「播放队列」胶囊入口。
  - **三段式视图**：
    1. **当前队列**：展示曲目序号、封面、时长、来源标签（分 P / 合集 / 收藏夹），支持拖拽重排、左滑移出队列、点击即刻切歌；顶部在既有 `ListenPlayMode`（顺序播放 / 单曲播放 / 单曲循环 / 列表循环）基础上补充「随机播放」开关（与 `ListenPlayModeChip` 联动）。
    2. **同稿件分 P / 合集快速跳转**：针对多 P 音乐合集（如"华语金曲 100 首"），支持按关键词在抽屉内快速搜索分 P。
    3. **收藏夹歌单直达**：允许用户把某个 B 站收藏夹标记为「我的歌单」，一键替换当前队列并以音频模式起播。
- **工程落点**：
  - `core:application`：扩展 `PlaybackQueueStateHolder`，增加 `shuffleEnabled`、`shuffledOrder`、`moveItem(from, to)`、`removeAt(index)`、`playAt(index)`；保持 `generation` 并发防护语义。
  - `core:domain`：在 `PlaybackContinuationPolicy.kt` 扩展随机索引与队列末端回环策略，与既有 `singleTrackPlay` / `loopMode` 正交组合。

#### [P0] 1.2 仅播音频流省流强化（Pure-Audio MPD & 预加载）
- **痛点**：当前点击「听视频」时，`PlayerControlEffects.kt` 调用 `playback.setVideoEnabled(false)` 关闭视频渲染器选轨；但若在进入听视频前已构建含全档位视频的 `PlaybackDashSource`（`PlaybackDash.kt`），或切到下一集重新 `playInfo()` 时，仍可能拉取视频分片头部（init segment）甚至在非 DASH 回退流（`fallbackUrl`）下载带画面的完整 MP4，移动网络下白白耗流。
- **增强方案**：
  - **纯音频模式 MPD 构建**：当用户处于 `audioOnly == true` 或命中 `resolveInitialVideoAudioOnly`（移动网络自动仅播声音）时，`buildPlaybackDashSource()` 支持 `audioOnly = true` 变体——MPD 中只写入 Audio `AdaptationSet`（包含标准 AAC + Dolby + FLAC），彻底避免 ExoPlayer 探测或预缓冲视频轨字节。
  - **渐进流兜底提示**：对于无 DASH 仅存在 `fallbackUrl` 的古老稿件，在听视频界面胶囊提示「当前稿件仅提供音画合流，已关闭画面渲染」，避免用户误以为纯音频省流失效。
  - **后台下一首音频预取**：利用现有 `HyperMediaPreloadManager`，在当前曲目剩余 `< 15s` 时仅预解析下一首 `audioUrl` 并做 256KB 首包预热，做到切歌秒开。

#### [P1] 1.3 SponsorBlock 联动音乐场景（跳过片头片尾 / 非音乐段）
- **痛点**：B 站大量音乐 MV、Live 现场与二创翻唱包含几十秒的片头独白、赞助口播、片尾求三连；现有 `SponsorSegmentPolicy.kt` 与 `PlayerSponsorPresentation.kt` 在视频态工作良好，但在「听视频」界面被隐藏或没有针对 `music_offtopic`（MV 中非音乐片段）做细分策略。
- **增强方案**：
  - 在 `core/model/video/SponsorSegment.kt` 解析并透传 `category`（如 `intro`、`outro`、`music_offtopic`、`sponsor`）。
  - 在「听视频设置」提供独立开关：**「听歌自动跳过片头片尾与非音乐片段」**（默认仅在 `fsAudioOnly == true` 时对 `intro` / `outro` / `music_offtopic` 生效，不影响普通视频观看习惯）。
  - 在 `FullscreenAudioMode` 进度条保留 `SponsorProgressDots` 标记区间，自动跳过后弹出轻提示胶囊（如 `已跳过 0:24 非音乐片段 · 可撤销`）。

#### [P1] 1.4 Hi-Res / Dolby / FLAC 音质标识与音轨面板外显
- **痛点**：HyperBili 已经完成了很扎实的底层音质识别（`PlaybackAudioTrackInfo`、`HyperAudioCapabilities`、`PlaybackAudioPreference`），但当前音轨选择器埋在视频画质面板里，进入「听视频」后画质按钮不可见，导致纯听用户在听歌页看不到当前是不是 Hi-Res FLAC 或杜比全景声，也无法现场切音轨。
- **增强方案**：
  - 在 `FullscreenAudioMode` 标题下方与 `HalfScreenAudioMode` 封面旁新增**音质标签胶囊**（如金标 `Hi-Res · FLAC 96kHz`、蓝标 `Dolby Atmos · 5.1`、`AAC 320kbps`）。
  - 点击胶囊直接在听视频页面拉起极简**音轨选择 Sheet**：展示设备 `Spatializer` 硬件能力、当前可用音轨（自动 / 杜比 / Hi-Res / 标准）与估算码率流量消耗；支持配置「Wi-Fi 优先 Hi-Res / 移动网络锁定标准 AAC 省流」。

#### [P1 / P2] 1.5 无缝切歌（Gapless）与 Crossfade 淡入淡出
- **P1 — Gapless 无缝衔接**：针对 Live 专辑、串烧或分段古典乐，目前 `BackgroundQueueLoader.skip()` 和 `onPageSelected` 会重新走 `player.setMediaSource()`，中间有 300ms~800ms 停顿。可在 `Media3PlaybackController` 为同源多 P / 已预取音频列表启用 ExoPlayer `Playlist` 队列项预装填（提前注入下一个 `MediaItem` 的 `audioUrl`），由 `AudioOffload` / 解码器连续解码实现真 Gapless。
- **P2 — Crossfade 交叉淡入淡出**：针对歌单连播，提供 `0s / 2s / 4s` 交叉淡化选项。工程上在 `infra:playback` 维护双 `ExoPlayer` 实例或基于 `LoudnessNormalizationAudioProcessor` 同源采样率下的双通道混音管线，在曲末最后 N 秒触发下一首预起播并同步执行对数曲线音量包络交叉（启用 Crossfade 时自动临时绕过硬件 `AudioOffload`，与现有 `resolveBackgroundAudioOffload()` 规则一致）。

---

### 模块 2：播放器与交互体验（歌词、动效、锁屏、渐弱定时）

#### [P1] 2.1 歌词 / CC 字幕 / 热评时间轴双视图
- **痛点**：听歌最缺的就是歌词；而 B 站大量音乐视频既没有官方 LRC，也可能只有内嵌 CC 字幕，或者精髓全在评论区「空降指路」和弹幕合唱。
- **交互设计**：在 `FullscreenAudioMode` 右侧区域或左滑切换页面提供**「歌词 / 乐评」双视图**：
  1. **歌词主视图（字幕优先 + 外部 LRC 扩展）**：
     - 优先复用现有 `FullscreenMediaInfo.subtitles`（`SubtitleTrack` / `SubtitleCue`）作为现成时间轴歌词渲染，支持逐句高亮、渐变遮罩与**点击任意一句歌词跳转进度**（调用 `playback.seekToAndPlay(cue.startMs)`）。
     - 若稿件无官方 CC 字幕，提供可选「联网匹配歌词（基于歌名/UP 清理标题检索公共 LRC 源并本地缓存，支持 +0.5s/-0.5s 歌词偏移微调）」。
  2. **热评 & 高能时间轴视图**：
     - 复用 `HotDanmakuWindow`（`VideoPlayerUiStateHolder.hotDanmaku`）与 `CommentRepository` 高赞评论，过滤并按时间戳或段落卡片展示（如"01:32 吉他 Solo 神仙片段"），把 B 站特有的弹幕/评论文化融入听歌体验。

#### [P1] 2.2 封面主色调氛围光与 HyperOS 4 流体动效
- **痛点**：当前 `FullscreenAudioMode` 与 `HalfScreenAudioMode` 的背景仅为单层 `blur(46.dp)` 叠黑色线性渐变，暗部偏死板；而桌面挂件 `DiscCoverEffects.kt` 已经做了封面主色提取（`coverTintColor`）。
- **增强方案**：
  - 将 `DiscCoverEffects.kt` 的封面主色调 / 邻近双色提取能力抽象为共享图像调色器，驱动 `FullscreenAudioMode` 底层**双球/三球缓慢游走的 Mesh 氛围光斑**（低饱和暗调，保证文字对比度 >= 4.5:1）。
  - 封面容器支持两种玩家偏好风格切换：**圆角专辑大封面** vs **黑胶唱片旋转模式**（暂停时唱臂抬起、播放时匀速旋转并带惯性阻尼，复用 `TeakMotion` 开关适配降低动效偏好）。
  - 按钮反馈与切歌过渡复用 HyperOS 4 弹簧物理曲线（`rememberSpringFloat` / `TeakGlassSurface`）。

#### [P0] 2.3 定时关闭渐弱（Fade-out）与「播完本首停止」
- **痛点**：当前 `BindPlayerSleepTimer`（`PlayerContinuationEffects.kt:85-102`）在 `fsSleepAt` 到期时直接硬调用 `playback.pause()`，睡前听歌突然断声非常惊醒；同时定时器逻辑放在 Compose `LaunchedEffect` 中，退出视频页进入 `BackgroundPlayback` 后（Activity 销毁）定时任务会随组合销毁而失效！
- **增强方案（关键架构修补 + 体验升级）**：
  - **定时器下沉到进程级**：将 `sleepTimerDeadlineMs` 与「播完当前曲目后关闭（`stopAfterCurrentTrack`）」从 `VideoPlayerUiStateHolder` 迁移/同步至 `PlaybackSessionStateHolder`（`core:application`），由 `AndroidBackgroundPlayback` / `PlaybackForegroundService` 持有计时，确保退到后台唱片后定时关闭依然可靠生效。
  - **15 秒渐弱算法**：倒计时最后 15 秒平滑将播放器增益从 `1.0f` 按余弦/指数曲线降至 `0.0f`，触发 `playback.pause()` 后立即复位音量至 `1.0f`，避免下次手动点击播放时没声音。
  - **酷安玩家最爱档位**：预设 `15 分钟 / 30 分钟 / 60 分钟 / 播完当前这首 / 播完当前分 P` 一键胶囊。

#### [P2] 2.4 防误触锁屏与车载极简模式
- **防误触锁屏**：现有 `fsLocked` 在进入 `fsAudioOnly` 时被隐藏，但揣兜听歌或跑步时屏幕亮起极易误触进度条。在听视频顶栏增加「锁屏防误触」按钮，锁定后仅保留熄屏手势提示与长按 1.5s 解锁按钮，其余区域屏蔽点击。
- **车载 / 骑行极简模式**：一键切换高对比大字排版——封面缩为小图，歌曲名放大至 32sp+，下半屏左半区点击退一首/右半区进一首，中央超大播放暂停热区，左右横滑切歌、上下滑调音量，尽量减少驾驶视线停留。

---

### 模块 3：系统级生态融合（HyperOS 4 超级岛、媒体中心、音频硬件）

#### [P1] 3.1 HyperOS 4 超级岛胶囊进阶（`XiaomiMediaIsland`）
- **现状与边界**：`TeakMediaNotificationProvider.kt` 已通过 `xiaomiMediaIslandExtras` 向系统媒体通知注入 `miui.focus.param.media`（支持岛上拖拽分享），且 `HyperLiveUpdateNotifier.kt` 明确约定后台播放由 `Media3 MediaSession` 统一承载唯一胶囊。
- **增强方案**：
  - **睡眠倒计时 / 音频模式标识联动**：当处于 `audioOnly` 且启用了「定时关闭」或「单曲播放」时，在媒体通知副标题或扩展 `param_v2` 胶囊信息中动态透出精简状态（如 `UP主 · 定时 18m` 或 `UP主 · Hi-Res`），不新发第二个通知 ID，保持单胶囊纯净。
  - **状态同步节流**：遵循 `PlaybackNotificationArbiter` 既有策略，仅在切歌、播放态变化、定时分钟数变化或音质变化时刷新通知，避免每秒刷新触发系统流控或掉帧。

#### [P0] 3.2 系统媒体通知与蓝牙 AVRCP 深度联动
- **痛点**：
  1. `PlaybackForegroundService.kt:272` 在接管后台通知时调用 `player.updateQueue(emptyList(), 0)`，导致系统媒体中心 / 手表 / 车机蓝牙协议（AVRCP）看不到待播列表！
  2. `AndroidBackgroundPlayback.skipDetached()`（`AndroidBackgroundPlayback.kt:319`）仅通过 `BackgroundQueueLoader.skip()` 在当前 `VideoDetail` 的分 P/合集里切集；若用户播放的是单 P 视频但 `PlaybackQueueStateHolder`（收藏夹/稍后再看）里还有下一首，后台切歌和蓝牙耳机双击下一首就会无效。
  3. 蓝牙耳机发出的「快进/下一首」在部分车机上仅支持 `ACTION_SKIP_TO_NEXT`，目前与「播完当前停止」和「队列切歌」尚未完全对齐。
- **增强方案**：
  - **后台队列打通**：让 `BackgroundQueueLoader.skip()` 在 `videoPlaybackPages(detail)` 到达边界时，自动回退读取 `PlaybackQueueStateHolder`（类似前后台统一的 `PlaybackContinuation` 策略），实现蓝牙耳机/锁屏控件无缝跨稿件切歌。
  - **真实媒体队列同步**：将当前有效队列映射为 `List<MediaQueueEntry>` 持续同步给 `MediaPlaybackSession` 与 `PlaybackForegroundService` 的 `SessionPlayerAdapter`，使车载蓝牙屏幕与 HyperOS 媒体中心直接展示并点选待播列表。
  - **自定义通知按钮**：在 Media3 `MediaSession` 注入 `CommandButton`（如「切换单曲/循环模式」或「+15s / -15s」），适配折叠屏锁屏与手环快捷操作。

#### [P0 / P2] 3.3 耳机拔出暂停、蓝牙延迟与响度均衡打磨
- **[P0] 耳机拔出 / 蓝牙断开即停**：检查 `Media3PlayerBuilder.kt` 当前仅设置 `.setAudioAttributes(..., /* handleAudioFocus = */ true)`，尚未显式调用 `.setHandleAudioBecomingNoisy(true)`。补齐该配置即可由 ExoPlayer 原生监听 `ACTION_AUDIO_BECOMING_NOISY` 在有线拔出或蓝牙断连毫秒级自动暂停，避免地铁/图书馆外放社死。
- **[P1] 音频模式蓝牙延迟与歌词同步**：复用现有 `PlayerBluetoothAssembly.kt` 的 `bluetoothLatencyEnabled` / `bluetoothLatencyMs`，在音频模式下将延迟偏移同步应用于「歌词/CC 字幕高亮游标」，确保蓝牙耳机听到的歌声与屏幕上滚动的歌词严格对齐。
- **[P2] 响度均衡场景预设**：在 `LoudnessNormalizationAudioProcessor.kt` 现有 `-20 dBFS` 单一目标值基础上，提供两档用户可感预设：**「音乐保真（目标 -16 dBFS，增益区间 0.6~1.6，保留动态起伏）」**与**「助眠/播客均匀（目标 -20 dBFS，增益区间 0.4~2.4，压平突发爆音）」**，同时明确标注开启响度均衡会回退软件音频处理（关闭 `AudioOffload`），供发烧友按需取舍。

---

## 四、跨模块落地架构与合规建议

所有后续实现必须严格遵守仓库 `tools/check-layering.py`、`tools/check-module-graph.py` 与 `KotlinSizeAudit`（单文件 `<= 400` 行、callable `<= 80` 行、参数 `<= 12` 个）：

| 所在模块 | 建议新增/演进组件 | 职责边界（严守分层约束） |
| :--- | :--- | :--- |
| **`core:model`** | `AudioListenModels.kt` | 纯模型：扩展播放模式/随机策略配置、`LyricLine`、`LoudnessPreset`；严禁依赖 `android.*` / `androidx.*`。 |
| **`core:domain`** | `PlaybackContinuationPolicy.kt`（演进，复用既有 `ListenPlayMode`）<br>`AudioSleepTimerPolicy.kt`<br>`SponsorSegmentPolicy.kt`（演进） | 纯规则：多模式切歌决策（`ListenPlayMode` + 随机队列优先级）、渐弱音量曲线公式、音乐场景 SponsorBlock 类别过滤规则。 |
| **`core:application`** | `PlaybackQueueStateHolder.kt`（演进）<br>`PlaybackSessionStateHolder.kt`（演进）<br>`BackgroundQueueLoader.kt`（演进） | 状态机：队列增删重排与随机序维护；进程级定时关闭截止时间与「播完本首停止」状态；后台跨稿件队列取流。 |
| **`infra:playback`** | `Media3PlayerBuilder.kt`<br>`Media3PlaybackController.kt`<br>`AndroidBackgroundPlayback.kt`<br>`XiaomiMediaIsland.kt`<br>`LoudnessNormalizationAudioProcessor.kt` | 平台执行：`handleAudioBecomingNoisy(true)`、纯音频 MPD 组装与 Gapless 预装填、后台渐弱音量调度、`MediaSession` 队列同步、超级岛焦点扩展字段、响度预设参数注入。 |
| **`feature:video`** | `FullscreenAudioMode.kt` / `InlinePlayerAudioMode.kt`（按 400L 拆分子组件）<br>新增 `AudioQueueSheet.kt`、`AudioLyricsPanel.kt`、`AudioQualitySheet.kt` | 表现层：仅消费 `core` 状态与封装好的 Action 对象（保持函数参数 `<= 12` 个，禁止直接访问 `infra` / `AppGraph`）。 |

---

## 五、优先级落地路线图（建议迭代节奏）

1. **第一批（P0 核心稳态与玩家刚需）**：
   - `Media3PlayerBuilder` 开启 `setHandleAudioBecomingNoisy(true)`；
   - 定时关闭状态迁入 `PlaybackSessionStateHolder` + 15s 渐弱 +「播完本首停止」；
   - `BackgroundQueueLoader` 打通 `PlaybackQueueStateHolder` 跨稿件切歌并向 `MediaSession` 同步队列；
   - `FullscreenAudioMode` / `HalfScreenAudioMode` 增加纯音频省流 MPD 路径与「播放队列抽屉」。
2. **第二批（P1 听歌体验跃升）**：
   - 歌词（复用 `SubtitleCue` + 可选 LRC 匹配）与热评时间轴双视图；
   - 音质胶囊外显与 `Spatializer` / Hi-Res / Dolby 选轨面板；
   - 封面主色调动态氛围光与黑胶动效；
   - SponsorBlock 听歌跳过非音乐段 + Gapless 预装填；
   - HyperOS 4 超级岛状态副标题透出。
3. **第三批（P2 极客打磨）**：
   - 防误触锁屏 & 车载极简大字模式；
   - 双路 Crossfade 交叉淡入淡出；
   - 响度均衡「音乐保真 / 播客助眠」预设。
