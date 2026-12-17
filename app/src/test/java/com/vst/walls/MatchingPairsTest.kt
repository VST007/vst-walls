package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.MatchingPairs
import com.vst.walls.data.artistName
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MatchingPairsTest {
    private fun work(
        id: String, title: String, creator: String, source: String = "The Met", fit: String = "crop",
        collections: List<String> = listOf("prints"), colors: List<String> = emptyList(), aspect: Float = 1.5f,
    ) = CatalogItem(
        id = id, title = title, creator = creator, source = source, sourceUrl = "", license = "", credit = "", image = "", thumb = "",
        fit = fit, collections = collections, colors = colors, aspect = aspect,
    )

    private fun partner(vararg works: CatalogItem, hidden: Set<String> = emptySet()) =
        MatchingPairs(works.toList()).partner(works[0], hidden)?.id

    @Test fun `one artist, however the museum writes the name`() {
        listOf("Utagawa Hiroshige (Japanese, 1797\u20131858)", "Utagawa Hiroshige (I)", "Utagawa Hiroshige \u6b4c\u5ddd \u5e83\u91cd").forEach {
            assertEquals("Utagawa Hiroshige", artistName(it))
            assertEquals(it, "b", partner(work("a", "Rain", "Utagawa Hiroshige"), work("b", "Snow", it)))
        }
        assertEquals("b", partner(work("a", "Plum", "\u00c9douard Manet (French, 1832\u20131883)"), work("b", "Ship", "Edouard Manet")))
        assertNull(partner(work("a", "Rain", "Utagawa Hiroshige"), work("b", "Snow", "Utagawa Hiroshige II (Japanese, 1826\u20131869)")))
        assertNull(partner(work("a", "Boats", "Willem van de Velde (II)"), work("b", "Sea", "Willem van de Velde")))
    }

    @Test fun `no pair when nobody knows the artist`() {
        listOf("", "anonymous", "Unknown", "Unidentified artist", "American 19th Century", "Anonymous, French, 19th century", "Kano School", "\u6b4c\u5ddd").forEach {
            assertNull(it, partner(work("a", "Rain", it), work("b", "Snow", it)))
        }
        assertNull(partner(work("a", "Moon", "Apollo 11", source = "NASA"), work("b", "Earth", "Apollo 11", source = "NASA")))
    }

    @Test fun `never too small, hidden, or the same work again`() {
        val first = work("a", "Evening Snow at Kambara (number sixteen of the series)", "Hiroshige")
        assertNull(partner(first, work("b", "Rain", "Hiroshige", fit = "blur")))
        assertNull(partner(first, work("b", "Rain", "Hiroshige"), hidden = setOf("b")))
        assertNull(partner(first, work("b", "Evening Snow at Kanbara, from the series \"Stations\"", "Hiroshige", source = "Cleveland")))
        assertNull(partner(first))
        assertEquals("c", partner(first, work("b", "Rain", "Hiroshige"), work("c", "Bridge", "Hiroshige"), hidden = setOf("b")))
        assertNull(MatchingPairs(listOf(first, work("b", "Rain", "Hiroshige"))).partner(first.copy(fit = "blur")))
    }

    @Test fun `the best one goes first, and it stays the same`() {
        val first = work("a", "Waves", "Hokusai", collections = listOf("prints", "nature"), colors = listOf("blue"))
        val works = arrayOf(
            first,
            work("b", "Portrait", "Hokusai", collections = listOf("paintings"), colors = listOf("red")),
            work("c", "Lake", "Hokusai", collections = listOf("prints", "nature"), colors = listOf("blue")),
            work("d", "Carp", "Hokusai", collections = listOf("prints", "nature"), colors = listOf("red")),
        )
        assertEquals("c", partner(*works))
        assertEquals("c", partner(first, works[3], works[2], works[1]))
    }

    @Test fun `pinching keeps the place between the fingers and never shows an empty edge`() {
        fun pinch(e: WallpaperEditState, x: Float, y: Float, by: Float) = WallpaperTransform.pinch(e, 2000, 1000, 100, 200, x, y, by)
        fun under(e: WallpaperEditState, x: Float, y: Float) =
            WallpaperTransform.unmap(WallpaperTransform.placement(2000, 1000, 100, 200, e), 2000, 1000, x, y)
        val start = WallpaperEditState(offsetX = 0.5f)
        val closer = pinch(start, 20f, 150f, 2f)
        assertEquals(2f, closer.zoom, 1e-4f)
        assertEquals(under(start, 20f, 150f).first, under(closer, 20f, 150f).first, 0.1f)
        assertEquals(under(start, 20f, 150f).second, under(closer, 20f, 150f).second, 0.1f)
        assertEquals(4f, pinch(closer, 20f, 150f, 9f).zoom, 1e-4f)
        // Back out, also from a corner: it fills the screen again, as at the start.
        val back = pinch(WallpaperTransform.drag(closer, 2000, 1000, 100, 200, 999f, 999f), 0f, 0f, 0.1f)
        assertEquals(1f, back.zoom, 1e-4f)
        assertEquals(0f, back.offsetY, 1e-4f)
        assertEquals(true, back.offsetX in -1.5f..1.5f)
    }

    @Test fun `dragging never shows an empty edge`() {
        fun drag(e: WallpaperEditState, dx: Float, dy: Float) = WallpaperTransform.drag(e, 2000, 1000, 100, 200, dx, dy)
        // Covers the screen: 400 x 200 on 100 x 200, so it can go 150 to each side and not up or down.
        val crop = WallpaperEditState()
        assertEquals(0.1f, drag(crop, 10f, 0f).offsetX, 1e-4f)
        assertEquals(1.5f, drag(crop, 900f, 30f).offsetX, 1e-4f)
        assertEquals(0f, drag(crop, 900f, 30f).offsetY, 1e-4f)
        assertEquals(-1.5f, drag(drag(crop, 900f, 0f), -2000f, 0f).offsetX, 1e-4f)
        // Shown whole: 100 x 50, so it can go up and down.
        val whole = WallpaperEditState(fitMode = FitMode.GRADIENT)
        assertEquals(0f, drag(whole, 40f, 0f).offsetX, 1e-4f)
        assertEquals(0.375f, drag(whole, 0f, 900f).offsetY, 1e-4f)
    }
}
