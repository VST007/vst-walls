package com.vst.walls.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 0 to 1 without a visible start or end line. */
private fun ease(t: Float) = t * t * (3 - 2 * t)

private fun black(opacity: Float) = Color.argb((opacity * 255).roundToInt(), 0, 0, 0)

/** Darker edges: black that grows from the middle of the screen to its corners. */
object Vignette {
    private const val START = 0.4f    // no darkening up to here; 0 = the middle, 1 = the corners
    private const val STRENGTH = 0.7f // opacity of the black in the corners
    private const val STEPS = 8

    val positions: FloatArray = FloatArray(STEPS + 1) { START + (1 - START) * it / STEPS }
    val opacities: FloatArray = FloatArray(STEPS + 1) { STRENGTH * ease(it.toFloat() / STEPS) }

    /** A circle stretched to the shape of the screen, so it goes through all four corners. */
    fun shader(outW: Int, outH: Int) =
        RadialGradient(0f, 0f, 1f, IntArray(STEPS + 1) { black(opacities[it]) }, positions, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(
                Matrix().apply {
                    setScale(outW / sqrt(2f), outH / sqrt(2f))
                    postTranslate(outW / 2f, outH / 2f)
                },
            )
        }
}

/**
 * Sharp at the top, softer toward the bottom. Softer and softer copies of the picture lie over it, and each one
 * fades in further down. Sizes are fractions of the screen, so a preview and a wallpaper match.
 */
object ProgressiveBlur {
    private const val STEPS = 6

    /** @param blur like the Blur slider, 0..1. [from] and [to]: where the copy starts to show and is fully there. */
    class Layer(val blur: Float, val from: Float, val to: Float) {
        fun mask(outH: Int) = LinearGradient(
            0f, from * outH, 0f, to * outH,
            IntArray(STEPS + 1) { black(ease(it.toFloat() / STEPS)) }, null, Shader.TileMode.CLAMP,
        )
    }

    val layers = listOf(Layer(0.12f, 0.30f, 0.50f), Layer(0.27f, 0.45f, 0.68f), Layer(0.6f, 0.62f, 0.90f))
}

/** Glow: the bright parts of the picture, made soft and added as light ("screen" blend). Dark parts add nothing. */
object Glow {
    const val BLUR = 1f // like the Blur slider
    private const val START = 0.5f // brightness from which a color glows
    private const val STRENGTH = 0.9f

    /** Keeps only what glows, 0..255 like Tone.matrix(). */
    fun brightParts(): FloatArray {
        val scale = STRENGTH / (1 - START)
        return FloatArray(20) { i ->
            when {
                i == 18 -> 1f
                i >= 15 -> 0f
                i % 5 == 4 -> -START * scale * 255
                i % 5 == i / 5 -> scale
                else -> 0f
            }
        }
    }
}

/**
 * Ribbed glass: upright ribs that each squeeze a wider strip of the picture into their own width, with a light and a
 * dark side. Plain drawing without a shader, so it is the same on every phone.
 */
object RibbedGlass {
    const val RIBS = 16
    const val SQUEEZE = 2f // how many rib widths of the picture show in one rib

    /** The left edge of a rib in output pixels. Whole pixels, so there is never a gap between two. */
    fun left(rib: Int, outW: Int): Int = (rib * outW / RIBS.toFloat()).roundToInt()

    /** Where the strip that shows in a rib starts on the picture. Never outside it. */
    fun source(rib: Int, outW: Int): Float {
        val left = left(rib, outW)
        val width = left(rib + 1, outW) - left
        return (left - (SQUEEZE - 1) / 2 * width).coerceIn(0f, outW - SQUEEZE * width)
    }

    /** Draws what [draw] draws, seen through the glass. Calls it once for each rib. */
    fun draw(canvas: Canvas, outW: Int, outH: Int, draw: () -> Unit) {
        for (rib in 0 until RIBS) {
            val left = left(rib, outW)
            val start = canvas.save()
            canvas.clipRect(left, 0, left(rib + 1, outW), outH)
            canvas.translate(left - source(rib, outW) / SQUEEZE, 0f)
            canvas.scale(1 / SQUEEZE, 1f)
            draw()
            canvas.restoreToCount(start)
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), Paint().apply { shader = shading(outW) })
    }

    private fun shading(outW: Int) = LinearGradient(
        0f, 0f, outW / RIBS.toFloat(), 0f,
        intArrayOf(
            Color.argb(26, 0, 0, 0), Color.argb(0, 255, 255, 255), Color.argb(36, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Color.argb(0, 0, 0, 0), Color.argb(87, 0, 0, 0),
        ),
        floatArrayOf(0f, 0.08f, 0.22f, 0.36f, 0.5f, 1f), Shader.TileMode.REPEAT,
    )
}
