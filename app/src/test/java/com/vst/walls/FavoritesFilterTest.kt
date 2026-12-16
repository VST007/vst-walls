package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.ExploreFilter
import com.vst.walls.data.ExploreQuery
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesFilterTest {
    private fun item(id: String, source: String) = CatalogItem(
        id = id, title = id, source = source, sourceUrl = "", license = "cc0", credit = "", image = "", thumb = "",
    )

    @Test fun `favorites keep their own order and can be searched`() {
        val filter = ExploreFilter(listOf(item("one", "Met"), item("two", "Met"), item("three", "NASA")))
        assertEquals(listOf("one", "two", "three"), filter.apply(ExploreQuery()).map { it.id })
        assertEquals(listOf("one", "two"), filter.apply(ExploreQuery(text = "met")).map { it.id })
    }
}
