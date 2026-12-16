package com.vst.walls

import com.vst.walls.wallpaper.CropBox
import com.vst.walls.wallpaper.CropMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMathTest {
    // A 1080 x 2400 phone (aspect 0.45).

    @Test
    fun wideImageKeepsFullHeightAndCentres() {
        // 4000 x 3000 landscape: slice is 1350 wide, centred at 2000.
        assertEquals(CropBox(1325, 0, 2675, 3000), CropMath.cropToScreen(4000, 3000, 1080, 2400))
    }

    @Test
    fun focusPointMovesTheSliceAndStopsAtTheEdge() {
        assertEquals(CropBox(2650, 0, 4000, 3000), CropMath.cropToScreen(4000, 3000, 1080, 2400, focusX = 0.95f))
        assertEquals(CropBox(0, 0, 1350, 3000), CropMath.cropToScreen(4000, 3000, 1080, 2400, focusX = 0.0f))
    }

    @Test
    fun tallImageKeepsFullWidth() {
        // 2000 x 6000: slice is 2000 x 4444, centred vertically.
        val box = CropMath.cropToScreen(2000, 6000, 1080, 2400)
        assertEquals(0, box.left)
        assertEquals(2000, box.width)
        assertEquals(4444, box.height)
        assertEquals(778, box.top)
    }

    @Test
    fun smallImagesAreTooSoftToCrop() {
        assertTrue(CropMath.cropTooSoft(1686, 1264, 1080, 2400))   // AIC-size painting
        assertFalse(CropMath.cropTooSoft(3400, 2267, 1080, 2400))  // Cleveland print size
    }
}
