package com.vst.walls

import android.graphics.Bitmap
import android.graphics.Color
import com.vst.walls.data.FavoritesStore
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.Renderer
import com.vst.walls.wallpaper.SceneAssets
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperFilter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Favorites saved before vignette, progressive blur, duotone colors, ribbed glass and glow existed.
 * The file and the colors below were recorded from the app as it was then. Never change them to make a test pass.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class OldFavoritesTest {
    @get:Rule val folder = TemporaryFolder()

    private val filters = listOf("ORIGINAL", "OLED_NOIR", "DUOTONE", "FILM_GRAIN")

    private fun favorite(filter: String) = """{"item":{"id":"met-$filter","title":"Hills","source":"The Met",
        "sourceUrl":"https://example.org","license":"CC0-1.0","credit":"CC0","image":"https://example.org/a.jpg","thumb":"https://example.org/b.jpg"},
        "edit":{"fitMode":"GRADIENT","zoom":1.5,"rotation":12.0,"offsetX":0.05,"offsetY":-0.04,"blur":0.4,"dim":0.1,
        "contrast":1.2,"saturation":1.4,"selectedFilter":"$filter","focusEnabled":true,"focusX":0.45,"focusY":0.55,"focusSize":0.2},
        "addedAt":5}"""

    private fun load() = runBlocking {
        val file = folder.root.resolve("favorites.json")
        file.writeText("""{"version":1,"favorites":[${filters.joinToString(",") { favorite(it) }}]}""")
        val store = FavoritesStore(file)
        store.load().also { assertFalse(store.wasDamaged) }
    }

    @Test
    fun `they still load with every setting`() {
        assertEquals(
            filters.map {
                WallpaperEditState(
                    fitMode = FitMode.GRADIENT, zoom = 1.5f, rotation = 12f, offsetX = 0.05f, offsetY = -0.04f, blur = 0.4f,
                    dim = 0.1f, contrast = 1.2f, saturation = 1.4f, selectedFilter = WallpaperFilter.valueOf(it),
                    focusEnabled = true, focusX = 0.45f, focusY = 0.55f, focusSize = 0.2f,
                )
            },
            load().map { it.edit },
        )
    }

    @Test
    fun `they still look the same`() {
        val px = IntArray(800 * 600) { i ->
            Color.rgb(60 + 160 * (i % 800) / 800, 200 - 120 * (i / 800) / 600, 90 + 80 * (i % 800) / 800 * (i / 800) / 600)
        }
        val scene = SceneAssets.build(Bitmap.createBitmap(px, 800, 600, Bitmap.Config.ARGB_8888), 270, 600)
        val now = load().associate { saved ->
            val out = Renderer.render(scene, 270, 600, saved.edit, gpu = false)
            saved.edit.selectedFilter.name to points.map { (x, y) -> out.getPixel(x, y) and 0xFFFFFF }
        }
        val same = recorded.all { (filter, colors) ->
            colors.zip(now.getValue(filter)).all { (a, b) ->
                listOf(16, 8, 0).all { abs((a shr it and 255) - (b shr it and 255)) <= 2 }
            }
        }
        assertTrue("now: " + now.map { (f, c) -> "$f ${c.joinToString { "0x%06X".format(it) }}" }, same && recorded.size == 4)
    }

    // Outside the picture, in the fade, outside the focus, its edge, its middle.
    private val points = listOf(135 to 40, 135 to 190, 30 to 270, 220 to 280, 172 to 250, 130 to 285)

    private val recorded = mapOf(
        "ORIGINAL" to listOf(0x000000, 0x63A736, 0x3F7B47, 0xA48254, 0x878E4A, 0x787C54),
        "OLED_NOIR" to listOf(0x000000, 0x929292, 0x636363, 0x868686, 0x878A64, 0x787C54),
        "DUOTONE" to listOf(0x0D1232, 0x958A7E, 0x726B6A, 0x8C8178, 0x8A895E, 0x787C54),
        "FILM_GRAIN" to listOf(0x000000, 0x63A736, 0x3F7B47, 0xA68556, 0x88904B, 0x787C54),
    )
}
