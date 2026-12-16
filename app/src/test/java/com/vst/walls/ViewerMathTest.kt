package com.vst.walls

import com.vst.walls.ui.CoverFit
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerMathTest {
    // 4000 x 3000 painting on a 1080 x 2400 phone: covers it at 3200 x 2400.
    private val fit = CoverFit.of(4000, 3000, 1080, 2400)

    @Test
    fun pictureCoversTheScreen() {
        assertEquals(3200f, fit.width, 1e-2f)
        assertEquals(2400f, fit.height, 1e-2f)
    }

    @Test
    fun startsOnTheFocusPoint() {
        assertEquals(1f, fit.start(0.5f, 0.5f).zoom, 0f)
        assertEquals(0f, fit.start(0.5f, 0.5f).panX, 0f)
        assertEquals(1060f, fit.start(0f, 0.5f).panX, 1e-2f)  // left edge of the picture on the left of the screen
        assertEquals(-1060f, fit.start(1f, 0.5f).panX, 1e-2f)
    }

    @Test
    fun zoomStaysBetweenOneAndFive() {
        val start = fit.start(0.5f, 0.5f)
        assertEquals(5f, fit.move(start, 540f, 1200f, 0f, 0f, 40f).zoom, 0f)
        assertEquals(1f, fit.move(start, 540f, 1200f, 0f, 0f, 0.1f).zoom, 0f)
    }

    @Test
    fun dragStopsAtThePictureEdges() {
        val start = fit.start(0.5f, 0.5f)
        val far = fit.move(start, 540f, 1200f, 9999f, 9999f, 1f)
        assertEquals(1060f, far.panX, 1e-2f)
        assertEquals(0f, far.panY, 1e-2f)                     // full height already visible
        val zoomed = fit.move(start.copy(zoom = 2f), 540f, 1200f, 0f, -9999f, 1f)
        assertEquals(-1200f, zoomed.panY, 1e-2f)
    }

    @Test
    fun theSpotUnderTheFingersStaysThere() {
        val start = fit.start(0.5f, 0.5f)
        val s = fit.move(start, 700f, 1500f, 0f, 0f, 2f)
        // The spot was 160, 300 px from the center; twice as big, it needs the picture moved back by as much.
        assertEquals(-160f, s.panX, 1e-2f)
        assertEquals(-300f, s.panY, 1e-2f)
    }

    @Test
    fun unknownImageSizeJustFillsTheScreen() {
        val unknown = CoverFit.of(0, 0, 1080, 2400)
        assertEquals(1080f, unknown.width, 0f)
        assertEquals(2400f, unknown.height, 0f)
    }
}
