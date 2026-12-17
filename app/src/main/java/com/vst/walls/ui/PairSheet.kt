package com.vst.walls.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.artistName
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.Surface
import com.vst.walls.wallpaper.Renderer
import com.vst.walls.wallpaper.SceneAssets
import com.vst.walls.wallpaper.ScreenSize
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperSetter
import com.vst.walls.wallpaper.WallpaperTransform
import com.vst.walls.wallpaper.startingLook

/** A picture and how it sits on the screen. */
data class PlacedPicture(val item: CatalogItem, val edit: WallpaperEditState)

/** One half of the pair while the sheet is open. It keeps its place when the two are swapped. */
private class Half(val item: CatalogItem, start: WallpaperEditState) {
    var edit by mutableStateOf(start)
    var scene by mutableStateOf<SceneAssets?>(null)
    var failed by mutableStateOf(false)
}

/** Two works by one artist: one for the lock screen, one for the home screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairSheet(
    opened: CatalogItem,
    partner: CatalogItem,
    onDismiss: () -> Unit,
    onSet: (lock: PlacedPicture, home: PlacedPicture) -> Unit,
) {
    val context = LocalContext.current
    val (screenW, screenH) = remember { ScreenSize.get(context) }
    val halves = remember(opened, partner) { listOf(opened, partner).map { Half(it, startingLook()) } }
    var swapped by remember { mutableStateOf(false) }
    val (lock, home) = if (swapped) halves.reversed() else halves

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()) // a phone turned sideways
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Two works by ${artistName(opened.creator)}",
                color = Paper, fontSize = 18.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                listOf("Lock" to lock, "Home" to home).forEach { (label, half) ->
                    key(half.item.id) {
                        Column(
                            Modifier.weight(1f, fill = false).widthIn(max = 170.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhonePreview(half, label, screenW, screenH)
                            Text(label, color = Paper, fontSize = 14.sp)
                        }
                    }
                }
            }
            Text("Drag to move, pinch to crop", color = Muted, fontSize = 13.sp)
            Row(Modifier.widthIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { swapped = !swapped }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Swap", color = Paper)
                }
                Button(
                    onClick = { onSet(PlacedPicture(lock.item, lock.edit), PlacedPicture(home.item, home.edit)) },
                    enabled = halves.all { it.scene != null },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Set both", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** The picture as it will be on the screen, drawn by the same code as the wallpaper. */
@Composable
private fun PhonePreview(half: Half, screen: String, screenW: Int, screenH: Int) {
    val context = LocalContext.current
    LaunchedEffect(half) {
        if (half.scene != null) return@LaunchedEffect
        runCatching { WallpaperSetter.loadScene(context, half.item.image, PREVIEW_IMAGE_SIZE, screenW, screenH) }
            .onSuccess { half.scene = it }
            .onFailure { half.failed = true }
    }
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(screenW.toFloat() / screenH)
            .clip(shape)
            .border(1.dp, Line, shape)
            .semantics { contentDescription = "$screen screen: ${half.item.title}" }
            .pointerInput(half) {
                detectTransformGestures { center, pan, zoom, _ ->
                    val image = half.scene?.image ?: return@detectTransformGestures
                    val moved = WallpaperTransform.drag(half.edit, image.width, image.height, size.width, size.height, pan.x, pan.y)
                    half.edit = WallpaperTransform.pinch(moved, image.width, image.height, size.width, size.height, center.x, center.y, zoom)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val scene = half.scene
        when {
            half.failed -> Text("Couldn\u2019t load the picture", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
            scene == null -> CircularProgressIndicator(color = Amber)
            else -> Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { Renderer.drawScene(it.nativeCanvas, scene, size.width.toInt(), size.height.toInt(), half.edit) }
            }
        }
    }
}

private const val PREVIEW_IMAGE_SIZE = 1200
