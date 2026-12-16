package com.vst.walls

import com.vst.walls.wallpaper.Tone
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToneTest {
    private fun apply(m: FloatArray, r: Float, g: Float, b: Float) =
        List(3) { row -> m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 4] }

    @Test
    fun neutralChangesNothing() {
        val identity = FloatArray(20) { if (it % 6 == 0) 1f else 0f }
        assertArrayEquals(identity, Tone.matrix(1f, 1f), 1e-6f)
        assertTrue(Tone.isNeutral(1f, 1f))
        assertFalse(Tone.isNeutral(1.1f, 1f))
        assertFalse(Tone.isNeutral(1f, 0.9f))
    }

    @Test
    fun noSaturationIsGreyAndKeepsGreys() {
        val m = Tone.matrix(1f, 0f)
        val (r, g, b) = apply(m, 200f, 40f, 90f)
        assertEquals(r, g, 1e-3f)
        assertEquals(g, b, 1e-3f)
        apply(m, 80f, 80f, 80f).forEach { assertEquals(80f, it, 1e-3f) }
    }

    @Test
    fun contrastTurnsAroundMidGrey() {
        val m = Tone.matrix(1.5f, 1f)
        assertEquals(listOf(127.5f, 165f, 90f), apply(m, 127.5f, 152.5f, 102.5f))
    }

    @Test
    fun saturationComesBeforeContrast() {
        val both = apply(Tone.matrix(1.3f, 0.4f), 200f, 40f, 90f)
        val (r, g, b) = apply(Tone.matrix(1f, 0.4f), 200f, 40f, 90f)
        val steps = apply(Tone.matrix(1.3f, 1f), r, g, b)
        both.zip(steps).forEach { (a, e) -> assertEquals(e, a, 1e-2f) }
    }

    @Test
    fun alphaIsUntouched() {
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 1f, 0f), Tone.matrix(0.5f, 2f).copyOfRange(15, 20), 0f)
    }
}
