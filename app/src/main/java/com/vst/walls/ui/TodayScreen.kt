package com.vst.walls.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vst.walls.data.CatalogItem
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Paper
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    applying: Boolean,
    onEdit: (CatalogItem) -> Unit,
    onShare: (CatalogItem) -> Unit,
    onHide: (CatalogItem) -> Unit,
    vm: TodayViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(vm) {
        vm.checkDay()
        onStopOrDispose { }
    }
    when (val s = state) {
        TodayState.Loading -> LoadingView()
        is TodayState.Empty -> MessageView(s.message, action = "Try again", onAction = vm::load)
        is TodayState.Ready -> ArtworkScreen(
            item = s.item,
            license = s.license,
            storyLicense = s.storyLicense,
            eyebrow = "Today · " + s.date.format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)),
            applying = applying,
            onEdit = { onEdit(s.item) },
            onShare = { onShare(s.item) },
            onHide = { onHide(s.item) },
        )
    }
}

@Composable
fun LoadingView() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Amber)
    }
}

/** A centered message with one thing to do about it. */
@Composable
fun MessageView(message: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier.fillMaxSize()) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = Paper, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Button(onClick = onAction, modifier = Modifier.padding(top = 24.dp).height(48.dp)) { Text(action) }
    }
}
