package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.HiddenStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HiddenStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { folder.root.resolve("hidden.json") }

    private fun item(id: String) = CatalogItem(
        id = id, title = "Title of $id", creator = "Someone", source = "A museum", sourceUrl = "https://example.org/$id",
        license = "cc0", credit = "Credit of $id", image = "https://example.org/$id.jpg", thumb = "https://example.org/$id-s.jpg",
    )

    @Test fun `hidden pictures survive a restart, newest first and once each`() = runBlocking {
        val store = HiddenStore(file)
        assertEquals(emptyList<CatalogItem>(), store.load())
        listOf("a", "b", "a").forEach { store.hide(item(it)) }
        assertEquals(listOf(item("a"), item("b")), HiddenStore(file).load())
    }

    @Test fun `brought back`() = runBlocking {
        val store = HiddenStore(file)
        store.hide(item("a"))
        store.hide(item("b"))
        store.bringBack("a")
        assertEquals(listOf(item("b")), HiddenStore(file).load())
    }

    @Test fun `an unreadable file doesn't stop the app`() = runBlocking {
        file.writeText("{broken")
        val store = HiddenStore(file)
        assertEquals(emptyList<CatalogItem>(), store.load())
        store.hide(item("a"))
        assertEquals(listOf(item("a")), HiddenStore(file).load())
    }
}
