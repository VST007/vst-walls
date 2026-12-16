package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.Favorite
import com.vst.walls.data.FavoritesStore
import com.vst.walls.data.OwnPhotos
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.WallpaperEditState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FavoritesStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("favorites.json") }
    private val look = WallpaperEditState(fitMode = FitMode.GRADIENT, zoom = 1.37f, rotation = 12.5f, blur = 0.3f, dim = 0.1f)

    private fun item(id: String) = CatalogItem(
        id = id, title = "Title of $id", creator = "Someone", source = "A museum", sourceUrl = "https://example.org/$id",
        license = "cc0", credit = "Credit of $id", image = "https://example.org/$id.jpg", thumb = "https://example.org/$id-s.jpg",
    )

    private fun ids(list: List<Favorite>) = list.map { it.item.id }

    @Test fun `starts empty`() = runBlocking {
        assertEquals(emptyList<Favorite>(), FavoritesStore(file).load())
    }

    @Test fun `a favorite comes back complete after a restart`() = runBlocking {
        FavoritesStore(file).save(item("a"), look, now = 5)
        assertEquals(listOf(Favorite(item("a"), look, 5)), FavoritesStore(file).load())
    }

    @Test fun `newest first`() = runBlocking {
        val store = FavoritesStore(file)
        store.save(item("a"), look, now = 1)
        store.save(item("b"), look, now = 2)
        assertEquals(listOf("b", "a"), ids(store.load()))
    }

    @Test fun `saving again changes the look and keeps the place`() = runBlocking {
        val store = FavoritesStore(file)
        store.save(item("a"), WallpaperEditState(), now = 1)
        store.save(item("b"), WallpaperEditState(), now = 2)
        store.save(item("a"), look, now = 3)
        assertEquals(listOf("b", "a"), ids(store.load()))
        assertEquals(look, store.load().last().edit)
    }

    @Test fun `removing and restoring`() = runBlocking {
        val store = FavoritesStore(file)
        store.save(item("a"), look, now = 1)
        store.save(item("b"), look, now = 2)
        val a = store.load().last()
        store.remove("a")
        assertEquals(listOf("b"), ids(FavoritesStore(file).load()))
        store.restore(a)
        assertEquals(listOf("b", "a"), ids(FavoritesStore(file).load()))
    }

    @Test fun `an unreadable file is kept aside, not overwritten`() = runBlocking {
        file.writeText("{ not json")
        val store = FavoritesStore(file)
        assertEquals(emptyList<Favorite>(), store.load())
        store.save(item("a"), look, now = 1)
        assertTrue(store.wasDamaged)
        assertEquals("{ not json", folder.root.resolve("favorites.json.damaged").readText())
        assertEquals(listOf("a"), ids(FavoritesStore(file).load()))
    }

    @Test fun `settings from a newer app version don't lose the favorite`() = runBlocking {
        FavoritesStore(file).save(item("a"), look, now = 1)
        file.writeText(file.readText().replace("\"ORIGINAL\"", "\"FROM_THE_FUTURE\"").replace("\"version\":1", "\"version\":1,\"new\":2"))
        val store = FavoritesStore(file)
        assertEquals(look, store.load().single().edit)
        assertFalse(store.wasDamaged)
    }

    @Test fun `an own photo whose copy is gone is dropped`() = runBlocking {
        val photos = OwnPhotos(folder.root.resolve("photos")) { "pixels".byteInputStream() }
        val here = photos.keep(OwnPhotos.item("content://1", 10, 20))
        val gone = photos.keep(OwnPhotos.item("content://2", 10, 20))
        FavoritesStore(file).apply { save(here, look, now = 1); save(gone, look, now = 2) }
        OwnPhotos.fileOf(gone)!!.delete()
        assertEquals(listOf(here.id), ids(FavoritesStore(file).load()))
    }
}
