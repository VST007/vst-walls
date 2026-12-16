package com.vst.walls.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced

private const val START_SCALE = 0.6f
private const val MILLIS = 380

/**
 * Grows and fades in the first time [id] comes onto the screen; [seen] remembers which ids did, so scrolling back stays calm.
 * Only drawing changes, never the layout. With "Remove animations" on in the phone's settings it appears at once.
 */
fun Modifier.appearOnce(id: String, seen: MutableSet<String>): Modifier = composed {
    val progress = remember(id) { Animatable(if (id in seen) 1f else 0f) }
    // The grid prepares tiles before they are visible; the animation must wait until this one really is.
    var placed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, placed) {
        if (placed && progress.value < 1f) {
            seen += id
            progress.animateTo(1f, tween(MILLIS, easing = FastOutSlowInEasing))
        }
    }
    onPlaced { placed = true }.graphicsLayer {
        alpha = progress.value
        scaleX = START_SCALE + (1 - START_SCALE) * progress.value
        scaleY = scaleX
    }
}
