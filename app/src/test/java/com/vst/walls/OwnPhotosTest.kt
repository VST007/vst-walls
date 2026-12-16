package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.OwnPhotos
import com.vst.walls.data.isOwnPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.InputStream

class OwnPhotosTest {
    @get:Rule val folder = TemporaryFolder()
    private val dir by lazy { folder.root.resolve("photos") }

    @Test fun `a kept photo is a copy in the app's folder`() {
        val picked = OwnPhotos.item("content://picker/1", 3000, 4000)
        val kept = OwnPhotos(dir) { address -> "pixels of $address".byteInputStream() }.keep(picked)
        assertEquals(picked.id, kept.id)
        assertEquals(dir, OwnPhotos.fileOf(kept)!!.parentFile)
        assertEquals("pixels of content://picker/1", OwnPhotos.fileOf(kept)!!.readText())
    }

    @Test fun `keeping it again doesn't need the original`() {
        val kept = OwnPhotos(dir) { "pixels".byteInputStream() }.keep(OwnPhotos.item("content://1", 1, 1))
        assertEquals(kept, OwnPhotos(dir) { error("no access anymore") }.keep(kept))
    }

    @Test fun `a copy that fails halfway leaves no photo behind`() {
        val broken = object : InputStream() {
            private var left = 10
            override fun read(): Int = if (left-- > 0) 1 else throw IOException("gone")
        }
        val photos = OwnPhotos(dir) { broken }
        val picked = OwnPhotos.item("content://1", 1, 1)
        assertThrows(IOException::class.java) { photos.keep(picked) }
        assertFalse(dir.resolve(picked.id).exists())
    }

    @Test fun `copies go when their favorite goes`() {
        val photos = OwnPhotos(dir) { "pixels".byteInputStream() }
        val a = photos.keep(OwnPhotos.item("content://1", 1, 1))
        val b = photos.keep(OwnPhotos.item("content://2", 1, 1))
        photos.deleteAllExcept(setOf(a.id))
        assertTrue(OwnPhotos.fileOf(a)!!.exists())
        assertFalse(OwnPhotos.fileOf(b)!!.exists())
    }

    @Test fun `own photos carry no museum, license or credit`() {
        val own = OwnPhotos.item("content://1", 1, 1)
        assertTrue(own.isOwnPhoto)
        assertEquals(listOf("", "", "", ""), listOf(own.source, own.sourceUrl, own.license, own.credit))
        val art = CatalogItem("met-1", "T", source = "Met", sourceUrl = "", license = "cc0", credit = "", image = "", thumb = "")
        assertFalse(art.isOwnPhoto)
    }
}
