package com.aritxonly.bdfun.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 四级品牌色阶 + 斜向渐变 + 同色系弥散光影。 */
@Immutable
data class BrandRampTokens(
    val brandCore: Color,
    val brandText: Color,
    val brandGradientStart: Color,
    val brandGradientMid: Color,
    val brandGradientEnd: Color,
    val brandContainer: Color,
    val onBrandContainer: Color,
    val brandGlow: Color,
)

/** 品牌主控件禁用态与滑块关键点槽位。 */
@Immutable
data class BrandControlTokens(
    val disabledPrimary: Color,
    val disabledOnPrimary: Color,
    val disabledPrimaryButton: Color,
    val disabledPrimarySlider: Color,
    val sliderKeyPoint: Color,
    val onPrimary: Color = Color.White,
)

/** 方案 A 有色中性表面、层级文字与分割线槽位。 */
@Immutable
data class NeutralSurfaceTokens(
    val background: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val outline: Color,
    val dividerLine: Color,
    val secondaryControl: Color,
    val disabledControl: Color,
)

/** 浮层、阴影、封面底部渐变与分段控件材质令牌。 */
@Immutable
data class MaterialTokens(
    val floatingBarGlassScrim: Color,
    val floatingBarFallbackSurface: Color,
    val floatingBarFallbackBorder: Color,
    val elevatedSurfaceAoShadow: Color,
    val elevatedSurfaceSoftShadow: Color,
    val coverBottomScrim: List<Color>,
    val segmentedTrack: Color,
    val segmentedThumb: Color,
    val segmentedThumbShadow: Color,
)

/** 设置页外观预览卡的轻量色板。 */
@Immutable
data class ThemePreviewPalette(
    val backgroundStart: Color,
    val backgroundEnd: Color,
    val cardSurface: Color,
    val accentBarPrimary: Color,
    val accentBarSecondary: Color,
)

/** 单一外观模式下的完整品牌定义（同时包含高级与基础材质参数）。 */
@Immutable
data class BrandModePalette(
    val brand: BrandRampTokens,
    val controls: BrandControlTokens,
    val neutrals: NeutralSurfaceTokens,
    val advancedMaterial: MaterialTokens,
    val basicMaterial: MaterialTokens,
    val preview: ThemePreviewPalette,
)

/** 经过三轴（外观模式 × 品牌色系 × 材质等级）解析后的只读语义视觉令牌。 */
@Immutable
data class BdFunDesignTokens(
    val appearance: AppearanceMode,
    val brandId: BrandPaletteId,
    val materialTier: MaterialTier,
    val brand: BrandRampTokens,
    val neutrals: NeutralSurfaceTokens,
    val material: MaterialTokens,
    val previewLightPalette: ThemePreviewPalette,
    val previewDarkPalette: ThemePreviewPalette,
) {
    val brandCore: Color get() = brand.brandCore
    val brandText: Color get() = brand.brandText
    val brandGradientStart: Color get() = brand.brandGradientStart
    val brandGradientMid: Color get() = brand.brandGradientMid
    val brandGradientEnd: Color get() = brand.brandGradientEnd
    val brandContainer: Color get() = brand.brandContainer
    val onBrandContainer: Color get() = brand.onBrandContainer
    val brandGlow: Color get() = brand.brandGlow
}

/** 按三轴正交规则解析设计令牌：基础材质下强制将弥散光影 `brandGlow` 归零为透明。 */
fun resolveBdFunDesignTokens(
    appearance: AppearanceMode,
    definition: BrandPaletteDefinition,
    materialTier: MaterialTier,
): BdFunDesignTokens {
    val mode = if (appearance == AppearanceMode.Dark) definition.dark else definition.light
    val resolvedBrand = if (materialTier == MaterialTier.Basic) {
        mode.brand.copy(brandGlow = Color.Transparent)
    } else {
        mode.brand
    }
    val resolvedMaterial = if (materialTier == MaterialTier.Advanced) {
        mode.advancedMaterial
    } else {
        mode.basicMaterial
    }
    return BdFunDesignTokens(
        appearance = appearance,
        brandId = definition.id,
        materialTier = materialTier,
        brand = resolvedBrand,
        neutrals = mode.neutrals,
        material = resolvedMaterial,
        previewLightPalette = definition.light.preview,
        previewDarkPalette = definition.dark.preview,
    )
}

/** 主题树语义视觉令牌入口，由 `BdFunTheme` 在根部注入。 */
val LocalBdFunTokens = staticCompositionLocalOf {
    BrandPaletteRegistry.resolveTokens(
        appearance = AppearanceMode.Light,
        brandId = BrandPaletteId.HyperBlue,
        materialTier = MaterialTier.Basic,
    )
}
