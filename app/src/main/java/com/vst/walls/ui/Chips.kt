package com.vst.walls.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.OnAmber
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SurfaceHigh

/** The one chip style of the app: amber marks the current choice. */
@Composable
fun ChoiceChip(
    label: String, selected: Boolean, enabled: Boolean = true, trailingIcon: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, fontSize = 13.sp) },
        trailingIcon = trailingIcon,
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = Paper, selectedContainerColor = Amber, selectedLabelColor = OnAmber,
            disabledLabelColor = Muted.copy(alpha = 0.6f),
            iconColor = Muted, selectedTrailingIconColor = OnAmber,
        ),
    )
}

/** The one menu style of the app. Put it in a Box with the button that opens it. */
@Composable
fun SmallMenu(open: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = DropdownMenu(
    expanded = open,
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(14.dp),
    containerColor = SurfaceHigh,
    border = BorderStroke(1.dp, Line),
    content = content,
)
