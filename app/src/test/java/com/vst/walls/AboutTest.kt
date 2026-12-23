package com.vst.walls

import com.vst.walls.data.AppLinks
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.Credits
import com.vst.walls.data.isFresh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.URLDecoder

/** Credits, the report link and the catalog's freshness. Tests run in the app/ folder. */
class AboutTest {
    private val hour = 60 * 60 * 1000L

    private fun fields(link: String) = URI(link).rawQuery.split("&")
        .associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }

    @Test fun `the idea link fills in the version`() {
        val fields = fields(AppLinks.suggestFeature("1.2.0-debug"))
        assertEquals("1.2.0-debug", fields["app-version"])
        assertTrue("id: app-version\n" in File("../.github/ISSUE_TEMPLATE/${fields["template"]}").readText())
    }

    @Test fun `the report link fills in the image, whatever is in its title`() {
        val item = CatalogItem(
            id = "met-42", title = "Café & Night #2 = 100% \u201cblue\u201d", source = "The Met",
            sourceUrl = "https://example.org/a?b=1&c=2", license = "CC0-1.0", credit = "", image = "", thumb = "",
        )
        val fields = fields(AppLinks.reportImage(item))
        assertEquals("Image report: ${item.title}", fields["title"])
        assertEquals(item.id, fields["image-id"])
        assertEquals(item.title, fields["image-title"])
        assertEquals(item.sourceUrl, fields["image-link"])
        // The names must exist in the form, or GitHub ignores them.
        val form = File("../.github/ISSUE_TEMPLATE/${fields["template"]}").readText()
        fields.keys.filter { it.startsWith("image-") }.forEach { assertTrue(it, "id: $it\n" in form) }
    }

    @Test fun `every license text ships with the app`() = Credits.notices.forEach {
        assertTrue(it.file, File("src/main/assets/licenses/${it.file}").length() > 1000)
    }

    @Test fun `the app and CREDITS list the same sources`() {
        val page = File("../CREDITS.md").readText()
        Credits.sources.forEach {
            assertTrue(it.name, it.name in page)
            assertTrue(it.terms, it.terms in page)
        }
    }

    @Test fun `the catalog is downloaded again after 12 hours`() {
        val now = 1000 * hour
        assertFalse("never downloaded", isFresh(0, now))
        assertTrue(isFresh(now - 11 * hour, now))
        assertFalse(isFresh(now - 12 * hour, now))
        assertFalse("the phone's clock was wrong", isFresh(now + hour, now))
    }

    @Test fun `and right after an update of the app`() {
        val now = 1000 * hour
        assertFalse("saved before the update", isFresh(now - 2 * hour, now, updatedAt = now - hour))
        assertTrue("saved after it", isFresh(now - hour, now, updatedAt = now - 2 * hour))
        assertFalse("saved after it, but long ago", isFresh(now - 12 * hour, now, updatedAt = now - 20 * hour))
    }
}
