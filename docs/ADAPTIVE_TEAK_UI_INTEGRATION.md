# bdFun 的 AdaptiveTeakUI 接入约定

bdFun 通过 Gradle composite build 接入 AdaptiveTeakUI。固定版本由 `gradle/adaptive-teakui/revision` 管理。公共组件用法见 [AdaptiveTeakUI API 参考](https://github.com/AritxOnly/AdaptiveTeakUI/tree/main/apiref)。

## 主题范围

bdFun 只面向 HyperOS，主题固定为 AdaptiveTeakUI 的 `ThemeMode.Hyper`，界面预设固定为 `HyperOS 4`（`TeakUiStyle.style = 2`）。应用入口统一经 [BdFunTheme.kt](../app/src/main/kotlin/com/aritxonly/bdfun/ui/BdFunTheme.kt) 注入，页面不要直接调用 `TeakUITheme`。AdaptiveTeakUI 仍保留 Color / Origin 适配供其他项目使用，bdFun 不启用，也不开放主题切换。

## 播放器图标

[PlayerGlyphs.kt](../TeakUI/src/main/kotlin/com/aritxonly/bdfun/design/PlayerGlyphs.kt) 为 bdFun 的视频与直播共用播放图标提供绘制。调用方从 `com.aritxonly.bdfun.design` 导入：

| API | bdFun 用途 |
| --- | --- |
| `PlayGlyph(res, tint, size)` | 由调用方传入 `TeakIcon.PlayerPlay`；默认 24dp，内容描述为「播放」。 |
| `PauseGlyph(tint)` | 保留播放器的两条 6 × 22dp 胶囊与 5dp 间距。 |
| `PixelIcon(res, modifier, tint, contentDescription)` | 绘制调用方传入的播放器资源，复用 AdaptiveTeakUI 的抗锯齿 Painter。 |

视频和直播都依赖 bdFun 的 `:TeakUI`。业务图标资源和播放动作由调用方提供。三个绘制入口最初由 bdFun 播放器整理到 AdaptiveTeakUI，现归回 bdFun 的展示层。

## 界面预设

bdFun 当前只启用 `HyperOS 4` 预设（`interface_style = 2`），应用入口固定把 `TeakUiStyle.style` 设为 `2`，不再根据保存值切换布局。`design_style` 与 `interface_style` 仍保留固定 getter（`1` / `2`）以兼容旧设置字段和迁移测试。下表是历史存储约定，其余取值不再启用：

| 存储值 | 预设 | bdFun 布局 |
| --- | --- | --- |
| `0` | 官方 `Official` | 悬浮导航、圆角内容卡片。 |
| `1` | 经典 `Classic` | 贴边导航、分隔线与下划线分段；列表与评论区按对应场景采用平面布局。 |
| `2` | `HyperOS 4`（`HyperOs4`） | 保留现代卡片几何，启用底部搜索栏及其转场。 |

应用入口统一经 [BdFunTheme.kt](../app/src/main/kotlin/com/aritxonly/bdfun/ui/BdFunTheme.kt) 固定 `ThemeMode.Hyper` 与 `TeakUiStyle.style = 2`，不再读取保存值。`TeakDesign` 决定卡片形状、分组标题留白、列表间距，`TeakLayout` 决定贴边布局与底部搜索。主导航的应用级组合见 [MainBottomNavigation.kt](../app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainBottomNavigation.kt)。

AdaptiveTeakUI 保留这组通用预设兼容入口，bdFun 只使用 `HyperOS 4` 对应的 `TeakDesign` / `TeakLayout`；关闭高级材质时回退为平面底色。`BdFunTheme` 内部仍使用 `TeakUITheme` 注入主题。[v0.1.0 样式声明](https://github.com/AritxOnly/AdaptiveTeakUI/blob/v0.1.0/components/src/main/kotlin/com/aritxonly/teakui/theme/TeakStyle.kt)

## 首页与视频页材质

- 首页频道使用共享分段组件处理拖动及分页位置。bdFun 的双行首页顶栏由 [MainHomeChrome.kt](../app/src/main/kotlin/com/aritxonly/bdfun/presentation/shell/MainHomeChrome.kt) 按主工具行设置 `materialContentHeightLimit`，分段行继续正常测量。
- 弹幕设置、倍速等播放器控件若绘制在正文的材质录制层内，使用非采样表面。调用 `TeakGlassPanel` 时可传入 `solid = true`，避免读回同一个 backdrop。播放器下方的独立渐进材质已由外层处理状态栏时，可用 `includeStatusBar = false`。
- 白色直播控件的深色遮罩由 bdFun 提供。顶栏、详情和普通玻璃控件的阴影由主题适配器选取，对话框和底部面板分别从应用提供的材质调节参数读取样式。
