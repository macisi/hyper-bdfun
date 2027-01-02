package com.aritxonly.teakui.material

import androidx.compose.runtime.staticCompositionLocalOf

/** 全局材质等级：高级态启用实时模糊/折射与弥散光感，基础态干净回退为纯色与极细轮廓。 */
enum class MaterialTier {
    Advanced,
    Basic,
}

/** 根据用户高级材质开关与设备 AGSL RuntimeShader 能力解析材质等级。 */
fun resolveMaterialTier(blurEnabled: Boolean, runtimeShaderSupported: Boolean): MaterialTier =
    if (blurEnabled && runtimeShaderSupported) MaterialTier.Advanced else MaterialTier.Basic

val LocalMaterialTier = staticCompositionLocalOf { MaterialTier.Basic }
