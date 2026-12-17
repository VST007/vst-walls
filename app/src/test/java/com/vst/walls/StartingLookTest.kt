package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.FavoritesStore
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.isOldStartingFade
import com.vst.walls.wallpaper.startingLook
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StartingLookTest {
    @get:Rule val folder = TemporaryFolder()

    private val fade = WallpaperEditState(fitMode = FitMode.GRADIENT)

    private fun item(width: Int, height: Int, suggested: String = "crop") = CatalogItem(
        id = "$width", title = "", source = "", sourceUrl = "", license = "", credit = "", image = "", thumb = "",
        width = width, height = height, fit = suggested,
    )

    private fun old(item: CatalogItem, look: WallpaperEditState) = isOldStartingFade(item, look, 1080, 2400)

    @Test fun `every picture starts filling the screen`() = assertEquals(WallpaperEditState(fitMode = FitMode.CROP), startingLook())

    @Test fun `only a fade the app chose by itself counts as old`() {
        assertTrue(old(item(900, 600), fade))
        assertTrue(old(item(1686, 1264, suggested = "blur"), fade))
        assertFalse("large: the user chose it", old(item(6000, 5000), fade))
        assertFalse("changed by the user", old(item(900, 600), fade.copy(blur = 0.2f)))
        assertFalse(old(item(900, 600), startingLook()))
    }

    @Test fun `old hearts start with crop once, and a fade chosen later stays`() = runBlocking<Unit> {
        val file = folder.root.resolve("favorites.json")
        fun store() = FavoritesStore(file) { old(it.item, it.edit) }
        val (small, large) = item(900, 600) to item(6000, 5000)
        store().apply { save(small, fade, now = 1); save(large, fade, now = 2) }
        file.writeText(file.readText().replaceFirst("\"version\":2", "\"version\":1")) // as 1.1.0 wrote it
        assertEquals(listOf(fade, startingLook()), store().load().map { it.edit })

        store().save(small, fade)
        assertEquals(listOf(fade, fade), store().load().map { it.edit })
    }
}
