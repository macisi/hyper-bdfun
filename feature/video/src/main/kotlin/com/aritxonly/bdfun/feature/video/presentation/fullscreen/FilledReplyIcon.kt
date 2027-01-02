package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

private val replySymbolVector by lazy { MiuixIcons.Symbol.Messages.toImageVector(SymbolWeights.Regular) }

/** 符号外轮廓为首条闭合路径，只保留首条闭合轮廓并填充白色。 */
internal fun buildFilledReplyIcon(): ImageVector {
    val icon = replySymbolVector
    val path = icon.root[0] as VectorPath
    val end = path.pathData.indexOfFirst { it is PathNode.Close }
    return ImageVector.Builder("FilledReply", icon.defaultWidth, icon.defaultHeight, icon.viewportWidth, icon.viewportHeight)
        .apply {
            addPath(pathData = path.pathData.take(end + 1), fill = SolidColor(Color.White))
        }.build()
}

@Composable
internal fun filledReplyIcon(): ImageVector = remember { buildFilledReplyIcon() }
