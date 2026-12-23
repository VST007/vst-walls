package com.vst.walls

import android.content.Context
import com.vst.walls.data.CatalogData
import com.vst.walls.data.CatalogRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** When the picture lists are downloaded, and what the app shows without internet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogRepositoryTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private val dir = File(app.filesDir, "catalog")
    private val hour = 60 * 60 * 1000L
    private val asked = mutableListOf<String>()

    @Before fun setUp() {
        dir.deleteRecursively()
        updatedAt(0)
    }

    private fun updatedAt(time: Long) {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).lastUpdateTime = time
    }

    private fun list(vararg ids: String) = ids.joinToString(",", """{"items":[""", "]}") {
        """{"id":"$it","title":"$it","source":"","sourceUrl":"","license":"","credit":"","image":"","thumb":""}"""
    }

    /** Opens the app anew. A file that isn't in [server] can't be downloaded. */
    private fun open(server: Map<String, String>): CatalogData = runBlocking {
        asked.clear()
        CatalogRepository(app, "https://example.org/walls/") { url ->
            val name = url.removePrefix("https://example.org/walls/")
            asked += name
            server[name] ?: throw IOException("offline")
        }.load()
    }

    private fun CatalogData.ids() = catalog.items.map { it.id }
    private fun CatalogData.natureIds() = nature.items.map { it.id }

    @Test fun `an update of the app brings a fresh list right away`() {
        val old = mapOf("catalog.json" to list("a"), "daily.json" to """{"days":[]}""", "nature.json" to list("n1"))
        val new = old + mapOf("catalog.json" to list("a", "b"), "nature.json" to list("n1", "n2"))
        assertEquals(listOf("a"), open(old).ids())
        assertEquals("the copy is only seconds old", listOf("a"), open(new).ids())
        assertEquals(emptyList<String>(), asked)

        updatedAt(System.currentTimeMillis())
        File(dir, "catalog.json").setLastModified(System.currentTimeMillis() - hour)
        val fresh = open(new)
        assertEquals(listOf("a", "b"), fresh.ids())
        assertEquals(listOf("n1", "n2"), fresh.natureIds())
        assertEquals(setOf("catalog.json", "daily.json", "nature.json"), asked.toSet())
    }

    @Test fun `without internet after an update, the last list stays`() {
        open(mapOf("catalog.json" to list("a"), "nature.json" to list("n1")))
        updatedAt(System.currentTimeMillis())
        File(dir, "catalog.json").setLastModified(System.currentTimeMillis() - hour)
        val offline = open(emptyMap())
        assertTrue("catalog.json" in asked)
        assertEquals("downloaded", offline.origin)
        assertEquals(listOf("a"), offline.ids())
        assertEquals(listOf("n1"), offline.natureIds())
    }

    @Test fun `a broken or missing nature list never costs the other pictures`() {
        assertEquals(listOf("a"), open(mapOf("catalog.json" to list("a"), "nature.json" to list("n1"))).ids())
        File(dir, "catalog.json").setLastModified(System.currentTimeMillis() - 13 * hour)
        val broken = open(mapOf("catalog.json" to list("a", "b"), "nature.json" to "<html>"))
        assertEquals(listOf("a", "b"), broken.ids())
        assertEquals(listOf("n1"), broken.natureIds())
    }

    @Test fun `the nature photos never mix with the other pictures`() {
        val data = open(mapOf("catalog.json" to list("a"), "nature.json" to list("n1", "n2")))
        assertEquals(listOf("a"), data.ids())
        assertEquals(listOf("n1", "n2"), data.natureIds())
    }
}
