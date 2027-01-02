package com.aritxonly.teakui.theme

import androidx.compose.ui.text.TextStyle

/** 幂等附加 OpenType 等宽数字特性（"tnum"），保留已有 fontFeatureSettings。 */
fun TextStyle.tabularNumbers(): TextStyle {
    val current = fontFeatureSettings?.trim().orEmpty()
    if (current.isEmpty()) return copy(fontFeatureSettings = "tnum")
    val hasTnum = current.split(',').any { token ->
        val name = token.trim().takeWhile { !it.isWhitespace() }.trim('"', '\'')
        name == "tnum"
    }
    return if (hasTnum) this else copy(fontFeatureSettings = "$current, tnum")
}
