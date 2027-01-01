// Migrated from Deadliner 3b561656 working tree; see docs/deadliner-modal-migration.md.
package com.aritxonly.teakui.modal

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.material.TeakModalKind
import com.aritxonly.teakui.material.miuixModalMaterial
import com.aritxonly.teakui.material.GlassMaterialRecipe
import com.aritxonly.teakui.material.GlassTintStyle
import com.aritxonly.teakui.material.teakGlassMaterial
import com.aritxonly.teakui.material.softGlassTintColor
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
data class MiuixModalSurface(
    val modifier: Modifier,
    val backgroundColor: Color,
)

/**
 * Resolves one material policy for every Miuix modal surface.
 *
 * Advanced material off uses an opaque container; enabled material uses shared soft-glass optics.
 */
@Composable
fun rememberMiuixModalSurface(
    kind: TeakModalKind,
    shape: Shape,
    recipe: GlassMaterialRecipe,
    backdrop: Backdrop? = null,
): MiuixModalSurface {
    val advancedMaterial = LocalTeakMaterialSpec.current
    val resolvedBackdrop = backdrop ?: LocalTeakBackdrop.current
        ?: LocalAdvancedMaterialDialogBlurHostState.current?.modalBackdrop
    val origin = com.aritxonly.teakui.LocalTeakThemeMode.current == com.aritxonly.teakui.ThemeMode.Origin
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val container = when {
        kind == TeakModalKind.BottomSheet && (origin || !isDark) -> MiuixTheme.colorScheme.background
        else -> MiuixTheme.colorScheme.surfaceContainer
    }
    val modalMaterial = advancedMaterial.fineTuning.miuixModalMaterial(kind)

    if (!advancedMaterial.textureBlurEnabled) {
        return MiuixModalSurface(Modifier, container)
    }

    if (resolvedBackdrop == null) return MiuixModalSurface(Modifier, container)
    if (origin) {
        return originFrostedPanel(shape, resolvedBackdrop, container, modalMaterial, isDark)
    }
    val tint = if (kind == TeakModalKind.Dialog || !isDark) container
        else advancedMaterial.fineTuning.softGlassTintColor(isDark)
    return MiuixModalSurface(
        modifier = Modifier.teakGlassMaterial(
            advancedMaterial = advancedMaterial, backdrop = resolvedBackdrop, shape = shape,
            tint = tint, tintStyle = GlassTintStyle.Neutral, isDark = isDark, recipe = recipe,
            blurRadiusOverride = modalMaterial.blurRadiusDp,
            tintAlphaOverride = modalMaterial.backgroundAlpha,
        ),
        backgroundColor = Color.Transparent,
    )
}

/** Root-hosted Miuix dialog; conditional callers may disappear before its exit finishes. */
@Composable
fun MiuixDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    modifier: Modifier = Modifier,
    maxWidth: Dp = TeakModalDefaults.DialogMaxWidth,
    insideMargin: androidx.compose.ui.unit.DpSize? = null,
    content: @Composable () -> Unit,
) {
    val host = LocalAdvancedMaterialDialogBlurHostState.current
    val request = MiuixDialogRequest(title, summary, modifier, minOf(maxWidth, TeakModalDefaults.DialogMaxWidth),
        insideMargin, currentCompositionLocalContext, onDismissRequest, content)
    if (host == null) {
        MiuixDialogSurface(show, request, onDismissFinished = {})
        return
    }
    val id = remember { Any() }
    SideEffect { if (show) host.present(id, request) else host.hide(id) }
    DisposableEffect(host, id) { onDispose { host.hide(id) } }
}
