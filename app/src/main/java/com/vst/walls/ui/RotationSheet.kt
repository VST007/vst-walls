package com.vst.walls.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.OnAmber
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.Surface
import com.vst.walls.ui.theme.SurfaceHigh
import com.vst.walls.wallpaper.Target
import com.vst.walls.work.RotationInterval
import com.vst.walls.work.RotationSettings
import com.vst.walls.work.RotationSource

/**
 * Auto-rotation settings. Nothing changes until Save.
 *
 * @param hidden how many pictures are marked "Not for me". Their line shows only when there are some.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotationSheet(
    current: RotationSettings,
    hasFavorites: Boolean,
    hidden: Int,
    onHidden: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (RotationSettings) -> Unit,
) {
    var draft by remember {
        mutableStateOf(if (hasFavorites) current else current.copy(source = RotationSource.DAILY_PICK))
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().toggleable(draft.enabled, role = Role.Switch) { draft = draft.copy(enabled = it) },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Change wallpaper automatically", color = Paper, fontSize = 18.sp,
                    fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = draft.enabled,
                    onCheckedChange = null, // the whole row is the switch
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = Amber, checkedThumbColor = OnAmber,
                        uncheckedTrackColor = SurfaceHigh, uncheckedThumbColor = Muted, uncheckedBorderColor = Line,
                    ),
                )
            }

            if (draft.enabled) {
                Choice("Pictures", RotationSource.entries, draft.source, ::sourceLabel,
                    enabled = { it != RotationSource.FAVORITES || hasFavorites }) { draft = draft.copy(source = it) }
                if (draft.source == RotationSource.FAVORITES) {
                    Choice("How often", RotationInterval.entries, draft.interval, ::intervalLabel) {
                        draft = draft.copy(interval = it)
                    }
                }
                Choice("Set on", Target.entries, draft.target, ::targetLabel) { draft = draft.copy(target = it) }
                Text(explanation(draft, current, hasFavorites), color = Muted, fontSize = 13.sp)
            }

            if (hidden > 0) Column {
                HorizontalDivider(color = Line)
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onHidden).heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Not for me", color = Paper, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(if (hidden == 1) "1 picture" else "$hidden pictures", color = Muted, fontSize = 14.sp)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted)
                }
            }

            Button(onClick = { onSave(draft) }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun <T> Choice(
    title: String, options: List<T>, chosen: T, label: (T) -> String,
    enabled: (T) -> Boolean = { true }, onChoose: (T) -> Unit,
) {
    Column {
        Text(title, color = Muted, fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { ChoiceChip(label(it), selected = it == chosen, enabled = enabled(it)) { onChoose(it) } }
        }
    }
}

private fun sourceLabel(source: RotationSource) = when (source) {
    RotationSource.DAILY_PICK -> "Daily pick"
    RotationSource.FAVORITES -> "Favorites"
}

private fun intervalLabel(interval: RotationInterval) = when (interval) {
    RotationInterval.SIX_HOURS -> "Every 6 hours"
    RotationInterval.DAILY -> "Daily"
    RotationInterval.THREE_DAYS -> "Every 3 days"
}

private fun targetLabel(target: Target) = when (target) {
    Target.HOME -> "Home"
    Target.LOCK -> "Lock"
    Target.BOTH -> "Both"
}

private fun explanation(draft: RotationSettings, current: RotationSettings, hasFavorites: Boolean): String {
    val rhythm = when {
        draft.source == RotationSource.DAILY_PICK -> "Shows the picture from Today, a new one each day."
        else -> "Goes through your favorites in order, with the look you saved, about every " + when (draft.interval) {
            RotationInterval.SIX_HOURS -> "6 hours."
            RotationInterval.DAILY -> "day."
            RotationInterval.THREE_DAYS -> "3 days."
        }
    }
    val start = if (draft.changesNow(current)) " The first change comes right after you save." else ""
    val hint = if (hasFavorites) "" else " To use favorites, tap the heart on a picture first."
    return "$rhythm$start Needs internet, and Android may run it a little late.$hint"
}
