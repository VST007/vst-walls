package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.data.ExploreFilter
import com.vst.walls.data.ExploreQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.system.measureTimeMillis

class ExploreFilterTest {
    private fun item(
        id: String, title: String, creator: String = "", source: String = "The Met",
        collections: List<String> = emptyList(), colors: List<String> = emptyList(), tags: List<String> = emptyList(),
        moods: List<String> = emptyList(),
    ) = CatalogItem(
        id = id, title = title, creator = creator, source = source, sourceUrl = "", license = "CC0-1.0",
        credit = "", image = "", thumb = "", collections = collections, colors = colors, tags = tags, moods = moods,
    )

    private val filter = ExploreFilter(
        listOf(
            item("1", "Mont Sainte-Victoire", "Paul Cézanne", collections = listOf("paintings"), colors = listOf("blue", "green")),
            item("2", "Night at Sea", "Katsushika Hokusai", collections = listOf("prints", "night"), colors = listOf("blue")),
            item("3", "Carina", "GSFC", source = "NASA", collections = listOf("space"), colors = listOf("dark"), tags = listOf("Hubble")),
        ),
    )

    private fun ids(query: ExploreQuery) = filter.apply(query).map { it.id }.sorted()

    @Test fun emptyQueryReturnsEverything() = assertEquals(listOf("1", "2", "3"), ids(ExploreQuery(text = "  ")))

    @Test fun searchIgnoresCaseAccentsPunctuationAndWordOrder() {
        assertEquals(listOf("1"), ids(ExploreQuery("cezanne")))
        assertEquals(listOf("1"), ids(ExploreQuery("CÉZANNE, sainte victoire")))
        assertEquals(listOf("2"), ids(ExploreQuery("hokusai night")))
    }

    @Test fun searchCoversMissionKeywords() = assertEquals(listOf("3"), ids(ExploreQuery("hubble")))

    @Test fun everyFilterMustMatch() {
        assertEquals(listOf("1", "2"), ids(ExploreQuery(color = "blue")))
        assertEquals(listOf("2"), ids(ExploreQuery(color = "blue", collection = "night")))
        assertEquals(emptyList<String>(), ids(ExploreQuery("carina", color = "blue")))
    }

    @Test fun onlyOffersFiltersThatHaveImages() {
        assertEquals(listOf("paintings", "space", "night", "prints"), filter.collections)
        assertEquals(listOf("blue", "green", "dark"), filter.colors)
    }

    @Test fun moodsCombineWithSearchAndColor() {
        val moody = ExploreFilter(
            listOf(
                item("1", "Harbor", colors = listOf("blue"), moods = listOf("dark", "stormy")),
                item("2", "Pond", colors = listOf("blue"), moods = listOf("calm")),
                item("3", "Night", colors = listOf("red"), moods = listOf("dark")),
                item("4", "Harbor"),
            ),
        )
        fun ids(query: ExploreQuery) = moody.apply(query).map { it.id }
        assertEquals(listOf("calm", "dark", "stormy"), moody.moods)
        assertEquals(listOf("1", "3"), ids(ExploreQuery(mood = "dark")))
        assertEquals(listOf("1"), ids(ExploreQuery(mood = "dark", color = "blue")))
        assertEquals(listOf("1"), ids(ExploreQuery("harbor", mood = "dark")))
        assertEquals(emptyList<String>(), filter.moods) // a catalog without moods gets no Mood chip
    }

    @Test fun aMoodOrACollectionButNeverBoth() {
        val query = ExploreQuery("sea", color = "blue")
        assertEquals(query.copy(mood = "calm"), query.withCollection("night").withMood("calm"))
        assertEquals(query.copy(collection = "night"), query.withMood("calm").withCollection("night"))
        assertEquals(query, query.withMood("calm").withMood(null))
        assertFalse(ExploreQuery(mood = "calm").isEmpty)
    }

    @Test fun keepsTheOrderOfTheCatalog() {
        val items = listOf(item("z", "", source = "B"), item("a", "", source = "A"), item("m", "", source = "A"))
        assertEquals(listOf("z", "a", "m"), ExploreFilter(items).apply(ExploreQuery()).map { it.id })
    }

    @Test fun naturePhotosHaveTheirOwnChip() {
        val f = ExploreFilter(
            listOf(item("1", "Red Fox", "A. Painter", collections = listOf("nature", "animals"), colors = listOf("red"), moods = listOf("calm"))),
            nature = listOf(
                item("n1", "Red Fox", "Jim Peaco", "National Park Service", listOf("nature photos"), listOf("light"), listOf("Yellowstone")),
                item("n2", "Black Pool", "Jim Peaco", "National Park Service", listOf("nature photos"), listOf("blue", "red")),
            ),
        )
        fun ids(query: ExploreQuery) = f.apply(query).map { it.id }
        assertTrue(f.hasNature)
        assertFalse("without photos there is no chip", filter.hasNature)
        assertEquals(listOf("n1", "n2"), ids(ExploreQuery(collection = ExploreQuery.NATURE)))
        assertEquals(listOf("n2"), ids(ExploreQuery(collection = ExploreQuery.NATURE, color = "red")))
        assertEquals(listOf("n1"), ids(ExploreQuery("yellowstone fox", collection = ExploreQuery.NATURE)))
        // Not among the art, whatever is chosen there...
        assertEquals(listOf("1"), ids(ExploreQuery()))
        assertEquals(listOf("1"), ids(ExploreQuery(color = "red")))
        assertEquals(listOf("1"), ids(ExploreQuery(mood = "calm")))
        assertEquals(listOf("1"), ids(ExploreQuery("fox", collection = "nature")))
        assertEquals(listOf("1"), ids(ExploreQuery("fox", mood = "calm")))
        assertEquals("the photos add no other chip", listOf("nature", "animals"), f.collections)
        // ...but a search in everything finds them, after the art.
        assertEquals(listOf("1", "n1"), ids(ExploreQuery("fox")))
        assertEquals("the chip's colors are there to choose", listOf("blue", "red", "light"), f.colors)
    }

    /** Three weeks of pictures, seen on simulated dates. */
    @Test fun newThisWeekFollowsTheDate() {
        val items = listOf(item("launch", "")) + listOf("2027-01-04", "2027-01-11", "2027-01-18").flatMap { date ->
            listOf(item("$date-a", "Sea").copy(released = date), item("$date-b", "Hill").copy(released = date))
        }
        fun on(date: String, weeks: Int) = ExploreFilter(items.take(1 + 2 * weeks), LocalDate.parse(date))
        fun new(filter: ExploreFilter, text: String = "") = filter.apply(ExploreQuery(text, ExploreQuery.NEW)).map { it.id }

        assertFalse("nothing weekly yet", on("2027-01-04", 0).hasNew)
        assertEquals(listOf("2027-01-04-a", "2027-01-04-b"), new(on("2027-01-04", 1)))
        assertEquals("still the evening before in America", 2, new(on("2027-01-03", 1)).size)
        assertEquals("week 2 replaces week 1", listOf("2027-01-11-a", "2027-01-11-b"), new(on("2027-01-11", 2)))
        assertEquals("not downloaded yet", listOf("2027-01-11-a", "2027-01-11-b"), new(on("2027-01-18", 2)))
        assertEquals("search works inside the chip", listOf("2027-01-18-b"), new(on("2027-01-20", 3), "hill"))
        assertFalse("the phone has been offline", on("2027-01-27", 3).hasNew)
        assertEquals("older weeks stay in the catalog", 7, on("2027-01-27", 3).apply(ExploreQuery()).size)
    }

    @Test fun searchStaysFastWithAYearOfExtraPictures() {
        val many = ExploreFilter(List(2700) { item("$it", "Landscape with a River $it", "Some Painter of $it", tags = List(12) { t -> "word $t" }) })
        many.apply(ExploreQuery("river"))
        val ms = measureTimeMillis { repeat(20) { many.apply(ExploreQuery("river 26")) } } / 20
        assertTrue("one search took $ms ms", ms < 50)
    }
}
