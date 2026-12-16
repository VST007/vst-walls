package com.vst.walls.wallpaper

import kotlin.math.min

/** Radial focus: a circle of the picture that stays sharp and unfiltered. Stored in image space; this is its math. */
object FocusZone {
    const val MIN_SIZE = 0.08f
    const val MAX_SIZE = 1f

    /** The blur that comes with the focus when nothing else would set the circle apart. */
    const val STARTING_BLUR = 0.4f
    private const val STARTING_RADIUS = 0.3f // of the output width

    /** The soft edge is half a radius long and has the circle's line in its middle. */
    private const val INNER = 0.75f
    const val OUTER = 1.25f
    private const val STEPS = 6

    /** Mask positions, as a fraction of OUTER * radius. */
    val positions: FloatArray = FloatArray(STEPS + 2) { i ->
        if (i == 0) 0f else (INNER + (OUTER - INNER) * (i - 1) / STEPS) / OUTER
    }

    /** Opacity of the sharp picture at each position, eased so the edge shows no line. */
    val opacities: FloatArray = FloatArray(STEPS + 2) { i ->
        val t = if (i == 0) 0f else (i - 1f) / STEPS
        1f - t * t * (3 - 2 * t)
    }

    /** In image pixels. */
    fun radius(imageW: Int, imageH: Int, e: WallpaperEditState): Float = e.focusSize * min(imageW, imageH)

    /** Puts the circle in the middle of the screen, or as close to it as the picture reaches. */
    fun turnOn(e: WallpaperEditState, imageW: Int, imageH: Int, outW: Int, outH: Int): WallpaperEditState {
        val p = WallpaperTransform.placement(imageW, imageH, outW, outH, e)
        val (x, y) = WallpaperTransform.unmap(p, imageW, imageH, outW / 2f, outH / 2f)
        val wouldShowNothing = e.blur <= 0f && e.selectedFilter == WallpaperFilter.ORIGINAL
        return e.copy(
            focusEnabled = true,
            focusX = (x / imageW).coerceIn(0f, 1f),
            focusY = (y / imageH).coerceIn(0f, 1f),
            focusSize = (STARTING_RADIUS * outW / p.scale / min(imageW, imageH)).coerceIn(MIN_SIZE, MAX_SIZE),
            blur = if (wouldShowNothing) STARTING_BLUR else e.blur,
        )
    }

    /** The blur that turnOn() added goes too, unless the user has changed it since. */
    fun turnOff(e: WallpaperEditState): WallpaperEditState {
        val default = WallpaperEditState()
        return e.copy(
            focusEnabled = false, focusX = default.focusX, focusY = default.focusY, focusSize = default.focusSize,
            blur = if (e.blur == STARTING_BLUR) 0f else e.blur,
        )
    }

    /** Follows the fingers: [panX] and [panY] in output pixels. The center stays inside the picture. */
    fun move(
        e: WallpaperEditState, imageW: Int, imageH: Int, outW: Int, outH: Int, panX: Float, panY: Float, pinch: Float,
    ): WallpaperEditState {
        val p = WallpaperTransform.placement(imageW, imageH, outW, outH, e)
        val (dx, dy) = WallpaperTransform.unmapMove(p, panX, panY)
        return e.copy(
            focusX = (e.focusX + dx / imageW).coerceIn(0f, 1f),
            focusY = (e.focusY + dy / imageH).coerceIn(0f, 1f),
            focusSize = (e.focusSize * pinch).coerceIn(MIN_SIZE, MAX_SIZE),
        )
    }
}
