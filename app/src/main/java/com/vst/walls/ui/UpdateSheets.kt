package com.vst.walls.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vst.walls.BuildConfig
import com.vst.walls.data.AppLinks
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.Surface
import com.vst.walls.ui.theme.SurfaceHigh
import com.vst.walls.update.Highlight
import com.vst.walls.update.ReleaseNotes
import com.vst.walls.update.UpdateState

/** Shown once after an update, and from the About sheet. */
@Composable
fun WhatsNewSheet(highlights: List<Highlight>, onDismiss: () -> Unit) = NoticeSheet(
    "What\u2019s new in ${BuildConfig.VERSION_NAME.substringBefore('-')}", onDismiss,
    buttons = { Button(onClick = onDismiss, modifier = Modifier.weight(1f).height(50.dp)) { Text("Got it") } },
) { Highlights(highlights) }

/** A newer version: what it brings, and the whole way to installing it. */
@Composable
fun UpdateSheet(state: UpdateState.Found, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val packages = context.packageManager
    // Android's switch "Allow from this source". It is asked for once; the update goes on as soon as it is on.
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packages.canRequestPackageInstalls()) onUpdate()
    }
    fun start() {
        if (packages.canRequestPackageInstalls()) return onUpdate()
        val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        // Without that settings page, Android's own installer asks instead.
        runCatching { allow.launch(settings) }.onFailure { onUpdate() }
    }

    NoticeSheet(
        "Version ${state.release.versionName} is here", onDismiss,
        buttons = {
            val failed = state is UpdateState.Failed
            OutlinedButton(
                onClick = { if (failed) runCatching { uri.openUri(state.release.page.ifEmpty { AppLinks.RELEASES }) } else onDismiss() },
                modifier = Modifier.weight(1f).height(50.dp),
            ) { Text(if (failed) "Download page" else if (state is UpdateState.Available) "Later" else "Hide", color = Paper) }
            Button(
                onClick = ::start, enabled = state !is UpdateState.Downloading, modifier = Modifier.weight(1f).height(50.dp),
            ) { Text(if (state is UpdateState.Failed || state is UpdateState.Installing) "Try again" else "Update") }
        },
    ) {
        when (state) {
            is UpdateState.Available -> {
                Highlights(ReleaseNotes.highlights(state.release.notes))
                Note(
                    if (packages.canRequestPackageInstalls()) "Your favorites stay. The app closes to update, then just open it again."
                    else "Your favorites stay. Android first asks you to allow updates from VST Walls. That\u2019s only needed once.",
                )
            }
            is UpdateState.Downloading -> {
                Note(state.progress?.let { "Downloading, ${(it * 100).toInt()}%" } ?: "Downloading")
                val bar = Modifier.fillMaxWidth()
                val progress = state.progress
                if (progress != null) LinearProgressIndicator({ progress }, bar, color = Amber, trackColor = SurfaceHigh)
                else LinearProgressIndicator(bar, color = Amber, trackColor = SurfaceHigh)
            }
            is UpdateState.Installing -> Note("Installing. The app closes when it\u2019s done, then just open it again. If Android asks, confirm the update.")
            is UpdateState.Failed -> Note(state.message)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoticeSheet(
    title: String, onDismiss: () -> Unit, buttons: @Composable RowScope.() -> Unit, content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                title, color = Paper, fontSize = 22.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), // the buttons always stay in sight
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), content = buttons)
        }
    }
}

@Composable
private fun Highlights(list: List<Highlight>) = list.forEach {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(it.title, color = Paper, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(it.text, color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun Note(text: String) = Text(text, color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
