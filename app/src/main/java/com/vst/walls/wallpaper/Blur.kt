package com.vst.walls.wallpaper

import android.graphics.Bitmap

/**
 * Three passes of a box blur, which together look like a Gaussian blur.
 * Runs in plain Kotlin on any Android version.
 */
object Blur {
    fun blurBitmap(bitmap: Bitmap, radius: Int) {
        require(bitmap.isMutable) { "Bitmap must be mutable" }
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        blurPixels(px, w, h, radius)
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
    }

    /** Blurs ARGB pixels in place. */
    fun blurPixels(px: IntArray, w: Int, h: Int, radius: Int) {
        if (radius < 1 || w < 1 || h < 1) return
        val tmp = IntArray(px.size)
        repeat(3) {
            pass(px, tmp, w, h, radius, horizontal = true)
            pass(tmp, px, w, h, radius, horizontal = false)
        }
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val div = 2 * r + 1
        for (line in 0 until lines) {
            fun idx(i: Int): Int {
                val k = i.coerceIn(0, len - 1)
                return if (horizontal) line * w + k else k * w + line
            }
            var a = 0
            var red = 0
            var g = 0
            var b = 0
            for (i in -r..r) {
                val p = src[idx(i)]
                a += p ushr 24
                red += p shr 16 and 0xFF
                g += p shr 8 and 0xFF
                b += p and 0xFF
            }
            for (i in 0 until len) {
                dst[idx(i)] = (a / div shl 24) or (red / div shl 16) or (g / div shl 8) or (b / div)
                val out = src[idx(i - r)]
                val inn = src[idx(i + r + 1)]
                a += (inn ushr 24) - (out ushr 24)
                red += (inn shr 16 and 0xFF) - (out shr 16 and 0xFF)
                g += (inn shr 8 and 0xFF) - (out shr 8 and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }
}
