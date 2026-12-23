package com.vst.walls.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vst.walls.BuildConfig
import com.vst.walls.data.AppLinks
import com.vst.walls.data.Credits
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.Surface
import com.vst.walls.update.UpdateCheck
import com.vst.walls.update.WhatsNew
import kotlinx.coroutines.launch

/**
 * Where the pictures come from, the app's version and license, and the license texts.
 *
 * @param onUpdate a new version was found with the button here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsSheet(onDismiss: () -> Unit, onUpdate: () -> Unit) {
    var reading by remember { mutableStateOf<Credits.Notice?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        when (val notice = reading) {
            null -> About(onRead = { reading = it }, onUpdate = onUpdate)
            else -> LicenseText(notice, onBack = { reading = null })
        }
    }
}

private val SheetPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp)

private fun share(context: Context) {
    val text = "VST Walls: real art and real photos of space and nature as wallpapers, free and without ads. ${AppLinks.RELEASES}"
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun About(onRead: (Credits.Notice) -> Unit, onUpdate: () -> Unit) {
    val uri = LocalUriHandler.current
    fun open(link: String) { runCatching { uri.openUri(link) } }
    val context = LocalContext.current
    val news = remember { WhatsNew(context).highlights() }
    var showNews by remember { mutableStateOf(false) }
    if (showNews) WhatsNewSheet(news, onDismiss = { showNews = false })

    LazyColumn(contentPadding = SheetPadding) {
        item {
            Title("VST Walls ${BuildConfig.VERSION_NAME}")
            Text(
                "Free and open source, from the VelianSpeaksTech channel. No ads, no accounts, no tracking.",
                color = Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
            )
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                TextButton(onClick = { open(AppLinks.REPO) }, contentPadding = PaddingValues(0.dp)) { Text("Source code") }
                TextButton(onClick = { open(AppLinks.PRIVACY) }, contentPadding = PaddingValues(0.dp)) { Text("Privacy") }
                TextButton(onClick = { open(AppLinks.YOUTUBE) }, contentPadding = PaddingValues(0.dp)) { Text("YouTube") }
                if (news.isNotEmpty()) TextButton(onClick = { showNews = true }, contentPadding = PaddingValues(0.dp)) { Text("What\u2019s new") }
                TextButton(onClick = { share(context) }, contentPadding = PaddingValues(0.dp)) { Text("Share the app") }
                TextButton(onClick = { open(AppLinks.suggestFeature(BuildConfig.VERSION_NAME)) }, contentPadding = PaddingValues(0.dp)) {
                    Text("Suggest a feature")
                }
                CheckForUpdates(onUpdate)
            }
            Section("Pictures")
        }
        items(Credits.sources) { Line(it.name, it.license, "Open the terms") { open(it.terms) } }
        item {
            Text(
                "These institutions don\u2019t endorse or sponsor the app.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
            )
            Section("Open-source licenses")
        }
        items(Credits.notices) { Line(it.what, it.license, "Read the license") { onRead(it) } }
    }
}

/** The button itself says how it went, so the sheet needs no extra line. */
@Composable
private fun CheckForUpdates(onUpdate: () -> Unit, vm: UpdateViewModel = viewModel()) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UpdateCheck?>(null) }
    TextButton(
        onClick = {
            if (!checking) scope.launch {
                checking = true
                result = vm.checkNow()
                checking = false
                if (result == UpdateCheck.FOUND) onUpdate()
            }
        },
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            when {
                checking -> "Checking\u2026"
                result == UpdateCheck.NEWEST -> "You\u2019re up to date"
                result == UpdateCheck.FAILED -> "Couldn\u2019t check, try again"
                else -> "Check for updates"
            },
        )
    }
}

@Composable
private fun LicenseText(notice: Credits.Notice, onBack: () -> Unit) {
    val context = LocalContext.current
    // In paragraphs, so only the visible ones are laid out.
    val paragraphs = remember(notice) {
        runCatching {
            context.assets.open("licenses/${notice.file}").bufferedReader().use { it.readText() }
                .split(Regex("\\n\\s*\\n")).map { it.trim('\n') }.filter { it.isNotBlank() }
        }.getOrDefault(listOf("The license text could not be read."))
    }
    LazyColumn(contentPadding = SheetPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Title(notice.license)
            TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("Back to credits") }
        }
        items(paragraphs) { Text(it, color = Muted, fontSize = 12.sp) }
    }
}

@Composable
private fun Title(text: String) = Text(
    text, color = Paper, fontSize = 22.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.semantics { heading() },
)

@Composable
private fun Section(text: String) = Text(
    text, color = Muted, fontSize = 12.sp,
    modifier = Modifier.padding(top = 16.dp).semantics { heading() },
)

@Composable
private fun Line(name: String, license: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = Paper, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(license, color = Muted, fontSize = 13.sp)
    }
}
