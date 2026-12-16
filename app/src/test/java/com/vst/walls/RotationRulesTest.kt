package com.vst.walls

import com.vst.walls.wallpaper.Target
import com.vst.walls.work.RotationInterval
import com.vst.walls.work.RotationRules
import com.vst.walls.work.RotationSettings
import com.vst.walls.work.RotationSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RotationRulesTest {
    private val ids = listOf("a", "b", "c")

    @Test fun `goes through them in order and starts over`() {
        assertEquals(listOf("a", "b", "c"), RotationRules.nextOnes(ids, null))
        assertEquals(listOf("b", "c"), RotationRules.nextOnes(ids, "a"))
        assertEquals(listOf("c", "a"), RotationRules.nextOnes(ids, "b"))
        assertEquals(listOf("a", "b"), RotationRules.nextOnes(ids, "c"))
    }

    @Test fun `never the same twice in a row with two or more`() {
        for (size in 2..5) {
            val some = (1..size).map { "$it" }
            some.forEach { assertFalse(it in RotationRules.nextOnes(some, it)) }
        }
    }

    @Test fun `one favorite is set again, none gives nothing, a removed one starts over`() {
        assertEquals(listOf("a"), RotationRules.nextOnes(listOf("a"), "a"))
        assertEquals(emptyList<String>(), RotationRules.nextOnes(emptyList(), "a"))
        assertEquals(ids, RotationRules.nextOnes(ids, "removed"))
    }

    @Test fun `a failing image is skipped`() = runBlocking {
        val tried = mutableListOf<String>()
        val set = RotationRules.firstThatWorks(ids) { tried += it; if (it != "b") throw IOException() }
        assertEquals("b", set)
        assertEquals(listOf("a", "b"), tried)
    }

    @Test fun `nothing is set if all fail`() = runBlocking {
        assertNull(RotationRules.firstThatWorks(ids) { throw IOException() })
    }

    @Test fun `being stopped by Android is not a failing image`() {
        val tried = mutableListOf<String>()
        assertThrows(CancellationException::class.java) {
            runBlocking { RotationRules.firstThatWorks(ids) { tried += it; throw CancellationException() } }
        }
        assertEquals(listOf("a"), tried)
    }

    @Test fun `changes the wallpaper right away only when that makes sense`() {
        val off = RotationSettings()
        val on = off.copy(enabled = true)
        assertTrue(on.changesNow(off))
        assertFalse(off.changesNow(on))
        assertFalse(on.changesNow(on))
        assertFalse(on.copy(interval = RotationInterval.SIX_HOURS).changesNow(on))
        assertTrue(on.copy(source = RotationSource.FAVORITES).changesNow(on))
        assertTrue(on.copy(target = Target.LOCK).changesNow(on))
    }
}
