package com.vst.walls

import com.vst.walls.data.Catalog
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.Daily
import com.vst.walls.data.DailyDay
import com.vst.walls.data.DailyPick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DailyPickTest {
    private val day = LocalDate.of(2026, 12, 15)

    private fun item(id: String, fit: String = "crop") = CatalogItem(
        id = id, title = id, source = "Test", sourceUrl = "https://x/$id", license = "CC0-1.0",
        credit = "Test", image = "https://x/$id.jpg", thumb = "https://x/$id.jpg", fit = fit,
    )

    @Test
    fun matchesPythonBuilder() {
        // catalog/tests/test_build.py asserts the same value: daily_pick(2026-12-15, [a, b, c]) == "a"
        assertEquals("a", DailyPick.pick(day, listOf("a", "b", "c")))
        assertEquals("a", DailyPick.pick(day, listOf("c", "b", "a")))
    }

    @Test
    fun usesDailyJsonWhenItHasToday() {
        val catalog = Catalog(items = listOf(item("a"), item("b"), item("c")))
        val daily = Daily(days = listOf(DailyDay("2026-12-15", "c")))
        assertEquals("c", DailyPick.today(day, catalog, daily)?.id)
    }

    @Test
    fun fallsBackToHashAndPrefersCropImages() {
        val catalog = Catalog(items = listOf(item("a", fit = "blur"), item("b"), item("c")))
        val daily = Daily(days = listOf(DailyDay("2026-01-01", "a")))
        val pick = DailyPick.today(day, catalog, daily)!!
        assertEquals(DailyPick.pick(day, listOf("b", "c")), pick.id)
    }

    @Test
    fun neverPicksAHiddenPicture() {
        val catalog = Catalog(items = listOf(item("a"), item("b"), item("c")))
        val daily = Daily(days = listOf(DailyDay("2026-12-15", "c")))
        assertEquals(DailyPick.pick(day, listOf("a", "b")), DailyPick.today(day, catalog, daily, setOf("c"))?.id)
        assertEquals("b", DailyPick.today(day, catalog, daily, setOf("a", "c"))?.id)
        assertEquals("c", DailyPick.today(day, catalog, daily, setOf("a", "b"))?.id)
        assertNull(DailyPick.today(day, catalog, daily, setOf("a", "b", "c")))
    }

    @Test
    fun emptyCatalogGivesNull() {
        assertNull(DailyPick.today(day, Catalog(), null))
    }
}
