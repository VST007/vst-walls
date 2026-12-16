package com.vst.walls.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.vst.walls.R
import com.vst.walls.ui.theme.Ink
import com.vst.walls.ui.theme.Inter
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.wallpaper.PreviewOverlayMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Off -> Lock -> Home -> Off. */
fun PreviewOverlayMode.next(): PreviewOverlayMode = when (this) {
    PreviewOverlayMode.OFF -> PreviewOverlayMode.LOCK
    PreviewOverlayMode.LOCK -> PreviewOverlayMode.HOME
    PreviewOverlayMode.HOME -> PreviewOverlayMode.OFF
}

/** The small button in the corner of the preview. Its icon shows what is on now. */
@Composable
fun PreviewOverlayButton(mode: PreviewOverlayMode, onClick: () -> Unit, modifier: Modifier) {
    IconButton(onClick, modifier) {
        Box(Modifier.size(32.dp).background(Ink.copy(alpha = 0.5f), CircleShape), Alignment.Center) {
            Icon(
                when (mode) {
                    PreviewOverlayMode.OFF -> painterResource(R.drawable.ic_preview)
                    PreviewOverlayMode.LOCK -> rememberVectorPainter(Icons.Filled.Lock)
                    PreviewOverlayMode.HOME -> rememberVectorPainter(Icons.Filled.Home)
                },
                contentDescription = when (mode) {
                    PreviewOverlayMode.OFF -> "Preview the lock screen"
                    PreviewOverlayMode.LOCK -> "Lock screen preview on. Preview the home screen"
                    PreviewOverlayMode.HOME -> "Home screen preview on. Turn the preview off"
                },
                tint = Paper,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * An invented lock or home screen over the preview, to see if a clock stays readable and what it covers.
 * Drawn on a canvas, so screen readers skip it and every size follows the card. Never part of the wallpaper.
 */
@Composable
fun PreviewOverlay(mode: PreviewOverlayMode, darkText: Boolean) {
    val measurer = rememberTextMeasurer()
    val date = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)) }
    val color = if (darkText) Ink else Color.White
    Crossfade(mode, animationSpec = tween(200), label = "preview overlay") { shown ->
        Canvas(Modifier.fillMaxSize()) {
            when (shown) {
                PreviewOverlayMode.LOCK -> lockScreen(measurer, date, color)
                PreviewOverlayMode.HOME -> homeScreen(color)
                PreviewOverlayMode.OFF -> Unit
            }
        }
    }
}

private fun DrawScope.lockScreen(measurer: TextMeasurer, date: String, color: Color) {
    centeredText(measurer, date, 0.045f, size.height * 0.105f, color, Inter, FontWeight.Medium)
    centeredText(measurer, "10:09", 0.23f, size.height * 0.125f, color, SpaceGrotesk, FontWeight.Medium)
    val r = size.width * 0.06f
    val y = size.height * 0.93f
    listOf(size.width * 0.15f, size.width * 0.85f).forEach { x ->
        drawCircle(color.copy(alpha = 0.25f), r, Offset(x, y))
        drawCircle(color.copy(alpha = 0.85f), r * 0.28f, Offset(x, y))
    }
}

/** @param fontSize as a fraction of the card's width, whatever font size the phone is set to. */
private fun DrawScope.centeredText(
    measurer: TextMeasurer, text: String, fontSize: Float, top: Float, color: Color, font: FontFamily, weight: FontWeight,
) {
    val style = TextStyle(color = color, fontSize = (size.width * fontSize).toSp(), fontFamily = font, fontWeight = weight)
    val layout = measurer.measure(text, style, softWrap = false, maxLines = 1)
    drawText(layout, topLeft = Offset((size.width - layout.size.width) / 2f, top))
}

private fun DrawScope.homeScreen(color: Color) {
    val icon = size.width * 0.14f
    val gap = (size.width - 4 * icon) / 5
    val faint = color.copy(alpha = 0.3f)
    fun row(top: Float) = repeat(4) { i ->
        drawRoundRect(faint, Offset(gap + i * (icon + gap), top), Size(icon, icon), CornerRadius(icon * 0.3f))
    }
    val dockTop = size.height * 0.885f
    repeat(3) { row(dockTop - (3 - it) * icon * 1.75f - icon * 0.35f) }
    val margin = gap * 0.5f
    drawRoundRect(
        color.copy(alpha = 0.15f), Offset(margin, dockTop - margin),
        Size(size.width - 2 * margin, icon + 2 * margin), CornerRadius(icon * 0.5f),
    )
    row(dockTop)
}
