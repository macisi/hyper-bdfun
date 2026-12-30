# TeakUI 来源清单

更新时间：2026-11-13

这份清单按**文件**区分来源，避免把“直接移植”“同源重构”“参数参考”“自己新写”混在一起。

判定方法：

- 与 HyperPiliPlus 的 `com.aritxonly.deadliner` Kotlin 层逐文件比对；
- 去除注释和空白后计算代码相似度，再结合功能判断；
- 相似度只作辅助，不是法律结论。

## A. 直接移植 / 基本同源

这些文件和 HyperPiliPlus 的同功能文件高度一致，主要是改包名、改名、少量接口适配。

| TeakUI 文件 | HyperPiliPlus 对应文件 |
| --- | --- |
| `material/GlassMaterialSpec.kt` | `ui/material/glass/GlassMaterialSpec.kt` |
| `material/GlassRefractionShader.kt` | `ui/material/glass/GlassRefractionShader.kt` |
| `material/TeakGlassPressFeedback.kt` | `ui/material/glass/SoftGlassPressFeedback.kt` |
| `material/TeakGlassShadow.kt` | `ui/material/glass/SoftGlassShadow.kt` |
| `material/TeakMaterialFineTuning.kt` | `model/AdvancedMaterialFineTuning.kt` |
| `material/TeakMaterialLevel.kt` | `model/AdvancedMaterialLevel.kt` |
| `material/TeakMaterialTuning.kt` | `model/AdvancedMaterialTuning.kt` |
| `material/TeakModalMaterialTuning.kt` | `model/MiuixModalMaterialTuning.kt` |
| `navigation/TeakFloatingTabMotion.kt` | `ui/navigation/FloatingTabMotion.kt` |
| `chrome/TeakProgressiveTopBar.kt` | `ui/material/glass/ProgressiveTopBarMaterial.kt` |

## B. 同源，但已经过 Teak 重构 / 改名

这些不是原样复制，功能对应，但结构或接口已经改过。

| TeakUI 文件 | HyperPiliPlus 对应文件 | 说明 |
| --- | --- | --- |
| `material/GlassMaterialModifier.kt` | `GlassMaterialModifier.kt` | 适配 Teak 材质接口 |
| `material/TeakGlassSurface.kt` | `SoftGlassSurface.kt` | 改为 Teak 的玻璃表面封装 |
| `material/TeakMaterial.kt` | `ui/theme/AdvancedMaterial.kt` | 改为 Teak 材质入口 |
| `navigation/TeakFloatingTabBar.kt` | `MiuixFloatingTabBar.kt` | 改名、接入 Teak 玻璃，布局有调整 |
| `navigation/TeakFloatingNavigationShadow.kt` | `FloatingNavigationShadow.kt` | 改名、适配 Teak |

## C. Teak 自己新写 / 重新组合

这些没有可直接对应的 HyperPiliPlus 同名文件，代码是 Teak 这一层新写的。
其中有些使用了 HyperPiliPlus 的玻璃 recipe 或视觉参数，但组件本身不是复制。

| TeakUI 文件 | 说明 |
| --- | --- |
| `chrome/TeakPageScaffold.kt` | Teak 页面外壳、位置常量、顶栏/大标题/返回键组合 |
| `chrome/TeakPageChrome.kt` | Teak 的折叠/返回键状态与滚动跟踪 |
| `chrome/TeakTopOverlay.kt` | Teak 顶部 overlay，本次新写 |
| `chrome/TeakGlassBackButton.kt` | 按钮组件新写；玻璃背景/recipe 直接复用 HyperPiliPlus 材质 |
| `chrome/TeakManualProgress.kt` | Teak 的手动补间 |
| `chrome/TeakMotion.kt` | Teak 的全局动效开关 |
| `motion/TeakParticleFlow.kt` | 可删除标签流与粒子飘散；MIUIX 无同类组件，按本项目视觉自写（Compose `animateBounds` + 自绘 Canvas） |
| `chrome/TeakContinuousCornerShape.kt` | Teak 连续曲率圆角 |
| `chrome/TeakGlass.kt` | Teak 玻璃图标颜色工具 |
| `material/TeakGlassPanel.kt` | Teak 玻璃面板封装 |
| `settings/TeakSettings.kt` | Teak 设置页规范 |
| `navigation/TeakPagerTabs.kt` | 早期 App 内实现，后移入 TeakUI；视觉/配方来自 HyperPiliPlus 体系，代码为新组合 |
| `theme/TeakTheme.kt` | 本次新写的主题适配层，不属于 HyperPiliPlus |

## D. Miuix

**没有复制 Miuix 的源码进 TeakUI。** Miuix 是第三方依赖，提供：

- `LayerBackdrop` / `rememberLayerBackdrop`
- `textureBlur`
- `progressiveTextureBlur`
- `ProgressiveBlur`
- `MiuixTheme` / `ThemeController`
- 底层 RuntimeShader / RenderEffect 封装

使用这些 API 的 TeakUI 文件：

- `chrome/TeakPageScaffold.kt`
- `chrome/TeakProgressiveTopBar.kt`
- `material/TeakGlassSurface.kt`
- `material/GlassMaterialModifier.kt`
- `navigation/TeakFloatingTabBar.kt`
- `navigation/TeakPagerTabs.kt`

## E. HyperIsland

**没有复制 HyperIsland 的源码进 TeakUI。** 只参考了渐进式模糊的部分观感/参数：

以下为历史参数。现行顶栏参数与 Deadliner 的对照见[同步记录](../../docs/DEADLINER_GLASS_SYNC.md#2026-11-28-顶栏渐进模糊)。

- `curve = 1.25`
- `blurRadius = 16`
- `tint = 0.66`
- 顶栏渐进模糊的分层方式

注意：

- `chrome/TeakProgressiveTopBar.kt` 是 **HyperPiliPlus 的直接移植**，不是 HyperIsland；
- `TeakPageScaffold` 里的 `teakProgressiveBarBlur` 是 Teak 自己的 Miuix 封装；
- 具体 `startFraction` 等参数是项目自己调过的，不应笼统说“全部来自 HyperIsland”。

## F. AndroidLiquidGlass 与 Shapes（Kyant0）

两者由 [Kyant0](https://github.com/Kyant0) 提供，均采用 Apache-2.0 许可证。

- [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)：柔光玻璃组件使用其中部分渲染管线能力。`common/material/GlassRefractionShader.kt` 的来源注释明确记录了圆形透镜轮廓与圆角矩形 SDF 思路；该着色器经本项目材质管线适配。上述 Hyper-PiliPlus / Deadliner 的文件级来源并不替代此项底层来源说明。
- [Shapes](https://github.com/Kyant0/Shapes)：通过 `io.github.kyant0:shapes:1.2.0` 使用 `com.kyant.shapes.Capsule`。调用点包括 `common/material/TeakGlassSurface.kt`、`common/navigation/TeakFloatingTabBar.kt`、`TeakPagerTabs.kt`与 `TeakBatchActionBar.kt`，用于玻璃表面与导航/Tab 形状。

许可链接与分发说明见根目录 `THIRD_PARTY_NOTICES.md`。

## 一句话结论

- **HyperPiliPlus**：玻璃材质核心、底栏/Tab 动画、ProgressiveTopBar 等，有直接移植，也有同源重构；
- **Miuix**：模糊能力本身，第三方依赖，没有复制源码；
- **HyperIsland**：只参考渐进模糊的部分参数/观感，没有复制源码；
- **AndroidLiquidGlass / Shapes（Kyant0）**：柔光玻璃部分渲染管线能力与 `Capsule()` 胶囊形状，Apache-2.0；
- **Teak 自己**：页面外壳、顶部 overlay、设置页、PagerTabs、主题适配层等。

## 2026-11-12 · 自有滚动视口

`chrome/TeakScrollContainer.kt`与`chrome/TeakContentWidth.kt`为本项目实现。使用Compose公开Layout/scrollable/ScrollableState，以并列留白手势区替代原centeredListWidth的祖先scrollable；没有复制第三方手势引擎。宽度规则来自本项目原ListContentWidth.kt。

### ResourceGlyph

`common/icons/ResourceGlyph.kt`来自bdFun原`ui/TeakIcons.kt`的通用资源图片绘制，函数体、16dp默认尺寸、着色与contentDescription语义原样；只接收资源ID，不迁入业务图标目录或导航。

### blockTouches

`common/interaction/BlockTouches.kt`来自bdFun原`ui/ManualAnimation.kt`，除换行规范外函数体逐字保留。用于透明覆盖层阻挡触摸，不涉及视频、路由或业务状态。原页面调用同一实现。

### TeakActionSheet

`common/modal/TeakActionSheet.kt`来自bdFun原`ui/TeakActionSheet.kt`的无业务外壳，函数体逐字保留：原MiuixBottomSheet、关闭按钮、默认标题、allowDismiss、Column滚动与padding均不变。业务动作行及资源目录仍在app/feature。

## ICON-16: Lucide / Lucide Extended (2026-11-16)

`src/main/res/drawable/hybrid_*.xml` 来源于 Lucide 和 Lucide Extended 的已审阅 SVG 快照，包含 bdFun issue 16 预设及后续按需登记的图标。

- Lucide: https://github.com/lucide-icons/lucide
- Lucide Extended: https://github.com/applifted/lucide-extended
- 原始 SVG 固定样本：仓库 `tools/icons/lucide-selected.json`；来源与图标映射：`docs/icon-presets/issue-16.json`。
- 许可：ISC；其中来自 Feather 的图形沿用 MIT，完整声明见 [Lucide](licenses/Lucide.txt) 与 [Lucide Extended](licenses/Lucide-Extended.txt)。
- 适配为 Android VectorDrawable。项目 Lucide 350 统一用 24×24 视口、1.75 单位描边。实心图形以中心为基准缩至 92%。
- 重新生成：`python3 tools/icons/generate_lucide.py`。无新增网络或图标库运行时依赖。

## AdaptiveTeakUIIcons

通用矢量按语义映射到项目已固定的 MIUIX 扩展图标及 COUI 2.1.0 的原生图标。Origin 使用 MIUIX Demibold，分享在 Hyper 和 Color 默认沿用预设的 Medium。Color 默认仅将 Back 和 Settings 替换为 COUI。图标依赖使用两个上游的缓存，组件库只保存映射。

Lucide / Lucide Extended 粗版随常规版从同一份审阅样本生成。Origin 给线框增加 0.55 个视口单位，为填充轮廓补 0.4 单位描边，复用原来的裁切和路径填充规则。

### 全量 Lucide 目录

`:lucide` 使用 Iconify 发布的 Lucide 1.2.165 和 Lucide Extended 1.2.9 图标数据包（版本号为数据包版本）。两份 npm 快照和 SHA-512 完整性校验存于 `tools/icons/upstream`。它们分别包含 2,275 和 3,109 个独立图形，包含上游标记为 hidden 的旧图形；306 个别名中有 4 个与正名对应同一 Kotlin 拼写。原设计和许可证沿用上方 Lucide 和 Lucide Extended 声明。

运行 `python3 tools/icons/generate_lucide_catalog.py` 可离线重建类型化入口；加 `--check` 可核对源码和快照。图标几何只保存一份，主题决定线宽，双色图层保留上游的 15% 透明度。每个字重最多保留最近使用的 128 个已解析矢量。
