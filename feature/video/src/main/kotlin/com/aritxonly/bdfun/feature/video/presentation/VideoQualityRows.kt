package com.aritxonly.bdfun.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.HyperCornerShape

@Composable
internal fun VideoQualityRows(
    selection: VideoQualitySelection,
    textColor: Color,
    accentColor: Color,
    highlightSelection: Boolean = false,
    rowContainerColor: Color = Color.Transparent,
    onSelect: (Int) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(if (highlightSelection) 8.dp else 0.dp),
    ) {
        selection.rows.forEach { item ->
            VideoQualityRow(
                item = item,
                selected = item.id == selection.selectedId,
                textColor = textColor,
                accentColor = accentColor,
                highlightSelection = highlightSelection,
                rowContainerColor = rowContainerColor,
            ) {
                if (item.vipLocked) {
                    Toast.makeText(context, "请先成为哔哩哔哩大会员", Toast.LENGTH_SHORT).show()
                } else {
                    onSelect(item.id)
                }
            }
        }
    }
}

@Composable
private fun VideoQualityRow(
    item: VideoQualitySelectionRow,
    selected: Boolean,
    textColor: Color,
    accentColor: Color,
    highlightSelection: Boolean,
    rowContainerColor: Color,
    onClick: () -> Unit,
) {
    val isUnavailable = item.vipLocked || item.unavailable
    val titleColor = when {
        selected -> accentColor
        isUnavailable -> textColor.copy(alpha = 0.5f)
        else -> textColor
    }
    val selectedBg = accentColor.copy(alpha = if (rowContainerColor == Color.Transparent) 0.18f else 0.14f)
    val background = if (selected && highlightSelection) selectedBg else rowContainerColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (highlightSelection) OptionRowHeight else 48.dp)
            .clip(HyperCornerShape(14.dp))
            .background(background)
            .selectable(
                selected = selected,
                enabled = !item.unavailable,
                role = Role.RadioButton,
                interactionSource = null,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                color = titleColor,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            )
            if (item.description != null) {
                Text(item.description, color = textColor.copy(alpha = 0.66f), fontSize = 12.5.sp)
            }
        }
        if (selected) CheckGlyph(accentColor)
    }
}
