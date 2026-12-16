package com.vst.walls

import com.vst.walls.ui.next
import com.vst.walls.wallpaper.FocusZone
import com.vst.walls.wallpaper.PreviewOverlayMode
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperFilter
import com.vst.walls.wallpaper.WallpaperTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusZoneTest {
    private val turned = WallpaperEditState(zoom = 1.5f, rotation = 33f, offsetX = 0.1f, offsetY = -0.06f)

    /** Where the circle's center is on a 1080 x 2400 screen. */
    private fun onScreen(e: WallpaperEditState): Pair<Float, Float> {
        val p = WallpaperTransform.placement(1600, 1200, 1080, 2400, e)
        return WallpaperTransform.map(p, 1600, 1200, e.focusX * 1600, e.focusY * 1200)
    }

    private fun move(e: WallpaperEditState, panX: Float, panY: Float, pinch: Float = 1f) =
        FocusZone.move(e, 1600, 1200, 1080, 2400, panX, panY, pinch)

    @Test
    fun `unmap is the reverse of map`() {
        val p = WallpaperTransform.placement(1600, 1200, 1080, 2400, turned)
        val (x, y) = WallpaperTransform.map(p, 1600, 1200, 300f, 900f)
        val (ix, iy) = WallpaperTransform.unmap(p, 1600, 1200, x, y)
        assertEquals(300f, ix, 0.1f)
        assertEquals(900f, iy, 0.1f)
    }

    @Test
    fun `starts in the middle of the screen with a radius of 30 percent of its width`() {
        val e = FocusZone.turnOn(turned, 1600, 1200, 1080, 2400)
        val (x, y) = onScreen(e)
        assertEquals(540f, x, 1f)
        assertEquals(1200f, y, 1f)
        val scale = WallpaperTransform.placement(1600, 1200, 1080, 2400, e).scale
        assertEquals(324f, FocusZone.radius(1600, 1200, e) * scale, 1f)
    }

    @Test
    fun `adds blur only if nothing else would show, and takes it away again`() {
        val on = FocusZone.turnOn(WallpaperEditState(), 1600, 1200, 1080, 2400)
        assertEquals(FocusZone.STARTING_BLUR, on.blur)
        assertEquals(WallpaperEditState(), FocusZone.turnOff(on))
        assertEquals(0.7f, FocusZone.turnOff(on.copy(blur = 0.7f)).blur)

        val noir = WallpaperEditState(selectedFilter = WallpaperFilter.OLED_NOIR)
        assertEquals(0f, FocusZone.turnOn(noir, 1600, 1200, 1080, 2400).blur)
    }

    @Test
    fun `follows the finger on a turned and zoomed picture`() {
        val e = move(FocusZone.turnOn(turned, 1600, 1200, 1080, 2400), 100f, -40f)
        val (x, y) = onScreen(e)
        assertEquals(640f, x, 1f)
        assertEquals(1160f, y, 1f)
        assertEquals("the picture stays where it is", turned, FocusZone.turnOff(e))
    }

    @Test
    fun `stays inside the picture and between the smallest and largest size`() {
        val e = FocusZone.turnOn(WallpaperEditState(), 1600, 1200, 1080, 2400)
        val far = move(e, 99_999f, -99_999f, pinch = 100f)
        assertEquals(1f, far.focusX)
        assertEquals(0f, far.focusY)
        assertEquals(FocusZone.MAX_SIZE, far.focusSize)
        assertEquals(FocusZone.MIN_SIZE, move(e, 0f, 0f, pinch = 0.001f).focusSize)
    }

    @Test
    fun `the mask goes smoothly from sharp to nothing`() {
        assertEquals(1f, FocusZone.opacities.first())
        assertEquals(0f, FocusZone.opacities.last(), 0.001f)
        assertEquals(1f, FocusZone.positions.last(), 0.001f)
        assertTrue(FocusZone.positions.toList().zipWithNext().all { (a, b) -> a < b })
        assertTrue(FocusZone.opacities.toList().zipWithNext().all { (a, b) -> a >= b })
    }

    @Test
    fun `the preview button goes off, lock, home, off`() {
        val seen = generateSequence(PreviewOverlayMode.OFF) { it.next() }.take(4).toList()
        assertEquals(
            listOf(PreviewOverlayMode.OFF, PreviewOverlayMode.LOCK, PreviewOverlayMode.HOME, PreviewOverlayMode.OFF), seen,
        )
    }
}
