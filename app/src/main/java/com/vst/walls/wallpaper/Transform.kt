package com.vst.walls.wallpaper

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class Target { HOME, LOCK, BOTH }

/** Where the image's centre goes, how big it is and how it is turned. */
data class Placement(val scale: Float, val rotation: Float, val centerX: Float, val centerY: Float)

object WallpaperTransform {
    fun placement(imageW: Int, imageH: Int, outW: Int, outH: Int, e: WallpaperEditState): Placement {
        val sx = outW.toFloat() / imageW
        val sy = outH.toFloat() / imageH
        val base = if (e.fitMode == FitMode.CROP) max(sx, sy) else min(sx, sy)
        return Placement(
            scale = base * e.zoom,
            rotation = e.rotation,
            centerX = outW / 2f + e.offsetX * outW,
            centerY = outH / 2f + e.offsetY * outH,
        )
    }

    /**
     * Moves an unturned picture by ([dx], [dy]) output pixels, but never past its own edges: a picture that covers the
     * screen keeps covering it, and one that shows whole stays whole.
     */
    fun drag(e: WallpaperEditState, imageW: Int, imageH: Int, outW: Int, outH: Int, dx: Float, dy: Float): WallpaperEditState {
        val scale = placement(imageW, imageH, outW, outH, e).scale
        val roomX = abs(imageW * scale - outW) / 2 / outW
        val roomY = abs(imageH * scale - outH) / 2 / outH
        return e.copy(
            offsetX = (e.offsetX + dx / outW).coerceIn(-roomX, roomX),
            offsetY = (e.offsetY + dy / outH).coerceIn(-roomY, roomY),
        )
    }

    /** Pinching an unturned picture around ([x], [y]): what is between the fingers stays there. Never smaller than it started. */
    fun pinch(e: WallpaperEditState, imageW: Int, imageH: Int, outW: Int, outH: Int, x: Float, y: Float, by: Float): WallpaperEditState {
        val zoom = (e.zoom * by).coerceIn(1f, MAX_PINCH)
        val grows = zoom / e.zoom
        val old = placement(imageW, imageH, outW, outH, e)
        return drag(
            e.copy(zoom = zoom), imageW, imageH, outW, outH,
            dx = (x - old.centerX) * (1 - grows), dy = (y - old.centerY) * (1 - grows),
        )
    }

    private const val MAX_PINCH = 4f

    /** Where image pixel (x, y) lands on the output. Same order as Renderer.matrix(). */
    fun map(p: Placement, imageW: Int, imageH: Int, x: Float, y: Float): Pair<Float, Float> {
        val dx = (x - imageW / 2f) * p.scale
        val dy = (y - imageH / 2f) * p.scale
        val r = Math.toRadians(p.rotation.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return (dx * c - dy * s + p.centerX) to (dx * s + dy * c + p.centerY)
    }

    /** The reverse of [map]: the image pixel that shows at (x, y) on the output. Can lie outside the image. */
    fun unmap(p: Placement, imageW: Int, imageH: Int, x: Float, y: Float): Pair<Float, Float> {
        val (dx, dy) = unmapMove(p, x - p.centerX, y - p.centerY)
        return (dx + imageW / 2f) to (dy + imageH / 2f)
    }

    /** A movement on the output, as a movement in image pixels. */
    fun unmapMove(p: Placement, dx: Float, dy: Float): Pair<Float, Float> {
        val r = Math.toRadians(p.rotation.toDouble())
        val c = cos(r).toFloat()
        val s = sin(r).toFloat()
        return ((dx * c + dy * s) / p.scale) to ((dy * c - dx * s) / p.scale)
    }

    /** Blur radius in output pixels: up to 4% of the screen width. */
    fun blurRadius(blur: Float, outW: Int): Float = blur.coerceIn(0f, 1f) * 0.04f * outW

    /** How the finished wallpaper is blurred: shrunk by [BlurPlan.factor], box-blurred, scaled back. Null = no blur. */
    fun blurPlan(blur: Float, outW: Int): BlurPlan? {
        val r = blurRadius(blur, outW)
        if (r < 1f) return null
        val factor = max(1, ceil(r / 8f).toInt())
        return BlurPlan(factor, max(1, (r / factor).roundToInt()))
    }

    /**
     * The RenderEffect radius that makes a preview [previewW] pixels wide look as soft as the finished
     * wallpaper. Android turns that radius into a Gaussian sigma of 0.57735 * radius + 0.5.
     */
    fun previewBlurRadius(blur: Float, outW: Int, previewW: Float): Float {
        val sigma = (blurPlan(blur, outW) ?: return 0f).sigma * previewW / outW
        return ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0f)
    }

    /** Next quarter turn clockwise, snapping a twisted angle to the grid first. */
    fun nextQuarterTurn(rotation: Float): Float =
        ((Math.round(rotation / 90f) + 1) * 90f) % 360f
}

data class BlurPlan(val factor: Int, val radius: Int) {
    /** The Gaussian sigma, in output pixels, that Blur's three box passes add up to. */
    val sigma: Float get() = factor * sqrt(radius * (radius + 1f))
}

/** "Gradient fade": the image fades out over part of its own length, on the two edges that face the bars. */
object Fade {
    const val LENGTH = 0.18f
    private const val STEPS = 6

    /** True: fade the top and bottom. False: fade left and right (image narrower than the screen). */
    fun isVertical(imageW: Int, imageH: Int, outW: Int, outH: Int): Boolean =
        imageW.toLong() * outH >= imageH.toLong() * outW

    /** Positions along the image (0..1), from one faded edge to the other. */
    val positions: FloatArray = FloatArray(2 * (STEPS + 1)) { i ->
        if (i <= STEPS) LENGTH * i / STEPS else 1f - LENGTH * (2 * STEPS + 1 - i) / STEPS
    }

    /** Opacity of the image at each position, eased so the fade has no visible start or end line. */
    val opacities: FloatArray = FloatArray(positions.size) { i ->
        val t = min(i, positions.size - 1 - i).toFloat() / STEPS
        t * t * (3 - 2 * t)
    }
}
