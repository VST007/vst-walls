package com.vst.walls

import com.vst.walls.wallpaper.Blur
import com.vst.walls.wallpaper.Fade
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperTransform
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransformTest {
    // 4000 x 3000 painting on a 1080 x 2400 phone.

    @Test
    fun cropCoversTheScreenAndFitShowsAllOfIt() {
        val crop = WallpaperTransform.placement(4000, 3000, 1080, 2400, WallpaperEditState(fitMode = FitMode.CROP))
        assertEquals(0.8f, crop.scale, 1e-4f)             // 3000 * 0.8 = 2400 tall
        val fit = WallpaperTransform.placement(4000, 3000, 1080, 2400, WallpaperEditState(fitMode = FitMode.BLURRED))
        assertEquals(0.27f, fit.scale, 1e-4f)             // 4000 * 0.27 = 1080 wide
    }

    @Test
    fun imageCentreFollowsTheOffset() {
        val p = WallpaperTransform.placement(4000, 3000, 1080, 2400, WallpaperEditState(offsetX = 0.1f, offsetY = -0.25f))
        val (x, y) = WallpaperTransform.map(p, 4000, 3000, 2000f, 1500f)
        assertEquals(648f, x, 1e-3f)
        assertEquals(600f, y, 1e-3f)
    }

    @Test
    fun zoomAndClockwiseRotation() {
        val p = WallpaperTransform.placement(4000, 3000, 1080, 2400, WallpaperEditState(zoom = 2f, rotation = 90f))
        // A point 100 px right of the image centre ends up 160 px (100 * 0.8 * 2) below the screen centre.
        val (x, y) = WallpaperTransform.map(p, 4000, 3000, 2100f, 1500f)
        assertEquals(540f, x, 1e-2f)
        assertEquals(1360f, y, 1e-2f)
    }

    @Test
    fun quarterTurnsSnapAndWrap() {
        assertEquals(90f, WallpaperTransform.nextQuarterTurn(0f), 0f)
        assertEquals(90f, WallpaperTransform.nextQuarterTurn(10f), 0f)
        assertEquals(0f, WallpaperTransform.nextQuarterTurn(270f), 0f)
    }

    @Test
    fun blurRadiusScalesWithScreenWidth() {
        assertEquals(0f, WallpaperTransform.blurRadius(0f, 1080), 0f)
        assertEquals(43.2f, WallpaperTransform.blurRadius(1f, 1080), 1e-3f)
        assertEquals(43.2f, WallpaperTransform.blurRadius(5f, 1080), 1e-3f) // clamped
    }

    @Test
    fun everyFitExceptCropShowsTheWholeImage() {
        FitMode.entries.filter { it != FitMode.CROP }.forEach {
            val p = WallpaperTransform.placement(4000, 3000, 1080, 2400, WallpaperEditState(fitMode = it))
            assertEquals(0.27f, p.scale, 1e-4f)
        }
    }

    @Test
    fun previewBlurIsAsSoftAsTheWallpaper() {
        assertEquals(0f, WallpaperTransform.previewBlurRadius(0f, 1080, 400f), 0f)
        listOf(0.1f, 0.4f, 1f).forEach { blur ->
            val previewSigma = 0.57735f * WallpaperTransform.previewBlurRadius(blur, 1080, 400f) + 0.5f
            val exportSigma = WallpaperTransform.blurPlan(blur, 1080)!!.sigma
            assertEquals(exportSigma / 1080, previewSigma / 400, 1e-5f)
        }
        assertEquals(44.9f, WallpaperTransform.blurPlan(1f, 1080)!!.sigma, 0.1f)
    }

    @Test
    fun fadeFacesTheBars() {
        assertTrue(Fade.isVertical(4000, 3000, 1080, 2400))   // wide painting: bars above and below
        assertFalse(Fade.isVertical(1000, 4000, 1080, 2400))  // narrow scroll: bars left and right
    }

    @Test
    fun fadeCoversEighteenPercentOfEachEnd() {
        val p = Fade.positions
        val o = Fade.opacities
        assertEquals(0f, p.first(), 0f)
        assertEquals(1f, p.last(), 1e-6f)
        assertEquals(0f, o.first(), 0f)
        assertEquals(0f, o.last(), 0f)
        assertEquals(0.18f, p[o.indexOfFirst { it == 1f }], 1e-6f)
        assertEquals(0.82f, p[o.indexOfLast { it == 1f }], 1e-6f)
        assertTrue(p.toList().zipWithNext().all { (a, b) -> a < b })
    }
}

class BlurTest {
    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun flatImageStaysFlat() {
        val px = IntArray(25) { gray(120) }
        Blur.blurPixels(px, 5, 5, 2)
        assertArrayEquals(IntArray(25) { gray(120) }, px)
    }

    @Test
    fun brightDotSpreadsEvenly() {
        val w = 9
        val px = IntArray(w * w) { gray(0) }
        px[4 * w + 4] = gray(255)
        Blur.blurPixels(px, w, w, 1)
        val centre = px[4 * w + 4] and 0xFF
        val left = px[4 * w + 3] and 0xFF
        val right = px[4 * w + 5] and 0xFF
        val up = px[3 * w + 4] and 0xFF
        assertTrue(centre in 1..254)
        assertEquals(left, right)
        assertEquals(left, up)
        assertTrue(centre > left)
        assertEquals(0xFF, px[0] ushr 24) // alpha kept
    }
}
