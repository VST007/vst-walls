package com.vst.walls.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.OnAmber
import com.vst.walls.ui.theme.Paper

/** The one chip style of the app: amber marks the current choice. */
@Composable
fun ChoiceChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, fontSize = 13.sp) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = Paper, selectedContainerColor = Amber, selectedLabelColor = OnAmber,
            disabledLabelColor = Muted.copy(alpha = 0.6f),
        ),
    )
}
