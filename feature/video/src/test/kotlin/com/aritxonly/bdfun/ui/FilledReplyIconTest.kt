package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.toImageVector

class FilledReplyIconTest {
    @Test
    fun replySymbolOuterContourRemainsExtractable() {
        val symbol = MiuixIcons.Symbol.Messages.toImageVector(SymbolWeights.Regular)
        val firstPath = symbol.root.firstOrNull() as? VectorPath
        assertTrue(firstPath != null)
        assertTrue(firstPath!!.pathData.any { it is PathNode.Close })

        val filled = buildFilledReplyIcon()
        assertEquals("FilledReply", filled.name)
        assertTrue(filled.viewportWidth > 0f && filled.viewportHeight > 0f)
        val builtPath = filled.root.single() as VectorPath
        assertTrue(builtPath.pathData.last() is PathNode.Close)
    }
}
