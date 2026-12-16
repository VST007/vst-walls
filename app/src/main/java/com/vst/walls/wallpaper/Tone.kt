package com.vst.walls.wallpaper

/** Saturation, then contrast around mid-grey, as one 4 x 5 color matrix (Android's ColorMatrix layout, 0..255). */
object Tone {
    const val RED = 0.213f
    const val GREEN = 0.715f
    const val BLUE = 0.072f
    private const val MID_GREY = 127.5f

    fun isNeutral(contrast: Float, saturation: Float) = contrast == 1f && saturation == 1f

    fun matrix(contrast: Float, saturation: Float): FloatArray {
        val c = contrast
        val s = saturation
        val r = RED * (1 - s) * c
        val g = GREEN * (1 - s) * c
        val b = BLUE * (1 - s) * c
        val keep = s * c
        val shift = MID_GREY * (1 - c)
        return floatArrayOf(
            r + keep, g, b, 0f, shift,
            r, g + keep, b, 0f, shift,
            r, g, b + keep, 0f, shift,
            0f, 0f, 0f, 1f, 0f,
        )
    }
}
