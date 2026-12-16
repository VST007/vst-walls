package com.vst.walls.wallpaper

import kotlin.math.roundToInt

/** A rectangle in image pixels: left/top inclusive, right/bottom exclusive. */
data class CropBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

object CropMath {
    /**
     * The largest box with the screen's aspect ratio that fits in the image,
     * centred on the focus point (0..1) and pushed back inside the image edges.
     */
    fun cropToScreen(
        imageW: Int, imageH: Int, screenW: Int, screenH: Int,
        focusX: Float = 0.5f, focusY: Float = 0.5f,
    ): CropBox {
        require(imageW > 0 && imageH > 0 && screenW > 0 && screenH > 0)
        val screenAspect = screenW.toDouble() / screenH
        val imageAspect = imageW.toDouble() / imageH
        return if (imageAspect > screenAspect) {
            // Image is wider than the screen: keep full height, choose a horizontal slice.
            val w = (imageH * screenAspect).roundToInt().coerceIn(1, imageW)
            val left = (focusX * imageW - w / 2.0).roundToInt().coerceIn(0, imageW - w)
            CropBox(left, 0, left + w, imageH)
        } else {
            // Image is taller (or same shape): keep full width, choose a vertical slice.
            val h = (imageW / screenAspect).roundToInt().coerceIn(1, imageH)
            val top = (focusY * imageH - h / 2.0).roundToInt().coerceIn(0, imageH - h)
            CropBox(0, top, imageW, top + h)
        }
    }

    /**
     * True when a hard crop would be blown up too far to look sharp: the cropped
     * slice is under 75% of the screen's height. Then "blurred fit" looks better.
     */
    fun cropTooSoft(imageW: Int, imageH: Int, screenW: Int, screenH: Int): Boolean {
        val box = cropToScreen(imageW, imageH, screenW, screenH)
        return box.height < screenH * 0.75
    }
}
