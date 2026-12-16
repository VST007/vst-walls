package com.vst.walls.ui

import kotlin.math.max

/** How the full-screen viewer shows a picture: zoom, and how far its center is moved from the screen center (px). */
data class ViewerState(val zoom: Float, val panX: Float, val panY: Float)

/** A picture scaled to cover a view, in pixels. At zoom 1 it overflows the view in one direction at most. */
data class CoverFit(val viewW: Float, val viewH: Float, val width: Float, val height: Float) {

    /** The same crop that the artwork screen shows: centered on the focus point (0..1). */
    fun start(focusX: Float, focusY: Float) = ViewerState(
        zoom = 1f,
        panX = (viewW - width) * (focusX - 0.5f),
        panY = (viewH - height) * (focusY - 0.5f),
    )

    /**
     * Applies one pinch-and-drag step. The picture grows around the fingers ([centroidX], [centroidY],
     * in view pixels) and always keeps covering the view.
     */
    fun move(
        from: ViewerState, centroidX: Float, centroidY: Float, dragX: Float, dragY: Float, pinch: Float,
    ): ViewerState {
        val zoom = (from.zoom * pinch).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val grow = zoom / from.zoom
        val cx = centroidX - viewW / 2
        val cy = centroidY - viewH / 2
        return ViewerState(
            zoom = zoom,
            panX = inside((from.panX - cx) * grow + cx + dragX, width * zoom, viewW),
            panY = inside((from.panY - cy) * grow + cy + dragY, height * zoom, viewH),
        )
    }

    private fun inside(pan: Float, picture: Float, view: Float): Float {
        val limit = max(0f, (picture - view) / 2)
        return pan.coerceIn(-limit, limit)
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 5f

        fun of(imageW: Int, imageH: Int, viewW: Int, viewH: Int): CoverFit {
            if (imageW <= 0 || imageH <= 0) return CoverFit(viewW.toFloat(), viewH.toFloat(), viewW.toFloat(), viewH.toFloat())
            val scale = max(viewW.toFloat() / imageW, viewH.toFloat() / imageH)
            return CoverFit(viewW.toFloat(), viewH.toFloat(), imageW * scale, imageH * scale)
        }
    }
}
