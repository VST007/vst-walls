package com.vst.walls.wallpaper

import android.graphics.Bitmap
import kotlin.math.max

/** An image plus what is derived from it for drawing. Build it off the main thread. */
class SceneAssets(
    val image: Bitmap,
    /** A small, soft, cover-cropped copy of the image, to be stretched behind it. */
    val softBackground: Bitmap,
) {
    /** Stretches the soft background up front, so the full-size wallpaper is smooth, not blocky. */
    fun stretchedTo(outW: Int, outH: Int) =
        SceneAssets(image, Bitmap.createScaledBitmap(softBackground, outW, outH, true))

    companion object {
        /** @param screenW the real screen size, also for a preview, so both get the same background. */
        fun build(image: Bitmap, screenW: Int, screenH: Int) =
            SceneAssets(image, softBackground(image, screenW, screenH))

        private fun softBackground(src: Bitmap, outW: Int, outH: Int): Bitmap {
            val box = CropMath.cropToScreen(src.width, src.height, outW, outH)
            val sw = max(8, outW / 12)
            val sh = max(8, outH / 12)
            val slice = Bitmap.createBitmap(src, box.left, box.top, box.width, box.height)
            val small = Bitmap.createScaledBitmap(slice, sw, sh, true).copy(Bitmap.Config.ARGB_8888, true)
            Blur.blurBitmap(small, max(2, sw / 20))
            return small
        }
    }
}
