package com.vst.walls.wallpaper

import android.graphics.Bitmap

/** Looks at the finished picture to choose a readable color for the clock in the Lock / Home preview. */
object SceneAnalysis {
    private const val WIDTH = 64
    private const val TOP = 0.35f // the part of the screen behind a clock
    private const val BRIGHT = 0.6f

    /** True if the top of the wallpaper is so bright that dark text reads better. Call it off the main thread. */
    fun needsDarkText(scene: SceneAssets, screenW: Int, screenH: Int, e: WallpaperEditState): Boolean {
        val h = WIDTH * screenH / screenW
        val small = Renderer.render(scene, WIDTH, h, e, gpu = false)
        return isBright(pixels(small, (h * TOP).toInt()))
    }

    private fun pixels(b: Bitmap, rows: Int) =
        IntArray(b.width * rows).also { b.getPixels(it, 0, b.width, 0, 0, b.width, rows) }

    /** Average luminance, weighted like Tone. */
    fun isBright(argb: IntArray): Boolean {
        var sum = 0.0
        for (c in argb) sum += Tone.RED * (c shr 16 and 255) + Tone.GREEN * (c shr 8 and 255) + Tone.BLUE * (c and 255)
        return sum / argb.size / 255 > BRIGHT
    }
}
