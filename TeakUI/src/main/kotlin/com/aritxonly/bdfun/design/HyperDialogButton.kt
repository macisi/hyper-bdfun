package com.aritxonly.bdfun.design

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class HyperDialogButtonPalette(
    val container: Color,
    val disabledContainer: Color,
    val content: Color,
    val disabledContent: Color,
)

/** 解析 [HyperAlertDialog] 按钮配色：危险操作走错误色，主操作走主色实心，次操作走中性底。 */
internal fun resolveHyperDialogButtonPalette(
    scheme: Colors,
    errorColor: Color,
    primary: Boolean,
    destructive: Boolean,
): HyperDialogButtonPalette = when {
    destructive -> HyperDialogButtonPalette(
        container = scheme.secondaryVariant,
        disabledContainer = scheme.secondaryVariant.copy(alpha = 0.5f),
        content = errorColor,
        disabledContent = scheme.disabledOnSurface,
    )
    primary -> HyperDialogButtonPalette(
        container = scheme.primary,
        disabledContainer = scheme.primary.copy(alpha = 0.38f),
        content = scheme.onPrimary,
        disabledContent = scheme.onPrimary.copy(alpha = 0.7f),
    )
    else -> HyperDialogButtonPalette(
        container = scheme.secondaryVariant,
        disabledContainer = scheme.secondaryVariant.copy(alpha = 0.5f),
        content = scheme.onSecondaryVariant,
        disabledContent = scheme.disabledOnSurface,
    )
}

/** [HyperAlertDialog] 统一操作按钮：直接填满等宽槽位并应用 HyperOS 弹窗按钮样式。 */
@Composable
fun HyperDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    destructive: Boolean = false,
) {
    val scheme = MiuixTheme.colorScheme
    val palette = resolveHyperDialogButtonPalette(
        scheme = scheme,
        errorColor = MaterialTheme.colorScheme.error,
        primary = primary,
        destructive = destructive,
    )
    TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        cornerRadius = 20.dp,
        colors = ButtonDefaults.textButtonColors(
            color = palette.container,
            disabledColor = palette.disabledContainer,
            textColor = palette.content,
            disabledTextColor = palette.disabledContent,
        ),
    )
}
