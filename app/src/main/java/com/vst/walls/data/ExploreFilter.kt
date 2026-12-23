package com.vst.walls.data

import java.text.Normalizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What the user has picked on the Explore screen. Null = no limit. */
data class ExploreQuery(
    val text: String = "",
    val collection: String? = null,
    val color: String? = null,
    val mood: String? = null,
) {
    val isEmpty: Boolean get() = text.isBlank() && collection == null && color == null && mood == null

    /** A mood or a collection, never both: choosing one clears the other. */
    fun withCollection(id: String?) = copy(collection = id, mood = if (id == null) mood else null)
    fun withMood(id: String?) = copy(mood = id, collection = if (id == null) collection else null)

    companion object {
        /** The chip for the user's own choices. It sits among the collections but isn't one from the catalog. */
        const val FAVORITES = "favorites"

        /** The chip for the newest weekly pictures, shown only while there are some. */
        const val NEW = "new this week"

        /** The chip for the nature photos, which have a list of their own. "nature" is museum art. */
        const val NATURE = "nature photos"
    }
}

/**
 * Searching for Explore. Plain Kotlin, so it is covered by unit tests. Keeps the order of the list:
 * the catalog builder already mixes museums and themes, and released pictures never change places.
 *
 * @param today decides which pictures count as new this week.
 * @param nature the nature photos. Only their own chip shows them, and a search without a category or mood finds them too.
 */
class ExploreFilter(items: List<CatalogItem>, today: LocalDate = LocalDate.now(), nature: List<CatalogItem> = emptyList()) {
    private class Entry(val item: CatalogItem, val text: String)

    private val entries = items.map(::entry)
    private val natureEntries = nature.map(::entry)

    private fun entry(item: CatalogItem): Entry {
        val words = listOf(item.title, item.creator, item.year, item.source) + item.collections + item.tags
        return Entry(item, normalize(words.joinToString(" ")))
    }

    private val newIds = newThisWeek(items, today).mapTo(HashSet()) { it.id }

    /** False when nothing came out lately; an empty chip would only confuse. */
    val hasNew: Boolean get() = newIds.isNotEmpty()

    val hasNature: Boolean get() = natureEntries.isNotEmpty()

    /** Collections that have images, in display order; unknown ones go last. */
    val collections: List<String> = sorted(items.flatMap { it.collections }, ORDER)

    /** Moods that have images, the same way. */
    val moods: List<String> = sorted(items.flatMap { it.moods }, MOODS)

    /** Color buckets that have images, in display order. */
    val colors: List<String> = (items + nature).flatMap { it.colors }.toSet().let { used -> COLORS.filter { it in used } }

    /** Every chosen filter must match, and so must every word of the search, in any order. */
    fun apply(query: ExploreQuery): List<CatalogItem> {
        val words = normalize(query.text).split(' ').filter { it.isNotEmpty() }
        val pictures = when {
            query.collection == ExploreQuery.NATURE -> natureEntries
            words.isNotEmpty() && query.collection == null && query.mood == null -> entries + natureEntries
            else -> entries
        }
        return pictures.filter { e ->
            (query.collection == null || query.collection == ExploreQuery.NATURE || query.collection in e.item.collections ||
                (query.collection == ExploreQuery.NEW && e.item.id in newIds)) &&
                (query.color == null || query.color in e.item.colors) &&
                (query.mood == null || query.mood in e.item.moods) &&
                words.all { it in e.text }
        }.map { it.item }
    }

    companion object {
        private val ORDER = listOf(
            "paintings", "space", "nature", "earth", "landscapes", "animals", "japanese prints", "night",
            "architecture", "patterns", "prints", "impressionism",
        )
        private val MOODS = listOf("calm", "dark", "stormy", "cozy")
        val COLORS = listOf("blue", "green", "amber", "red", "dark", "light")

        private val MARKS = Regex("\\p{M}+")
        private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

        private fun sorted(ids: List<String>, order: List<String>): List<String> = ids.distinct()
            .sortedWith(compareBy({ order.indexOf(it).let { i -> if (i < 0) order.size else i } }, { it }))

        /** Lower case, no accents, no punctuation: "Cézanne," and "cezanne" are the same. */
        fun normalize(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(MARKS, "").lowercase(Locale.ROOT).replace(SEPARATORS, " ").trim()

        /**
         * The latest weekly pictures. They come out at night in UTC and phones look for them at most every 12 hours, so the
         * date may still be tomorrow here, and last week's stay until the next ones have had a day to arrive.
         */
        fun newThisWeek(items: List<CatalogItem>, today: LocalDate): List<CatalogItem> {
            val latest = items.maxOfOrNull { it.released }.orEmpty()
            val date = runCatching { LocalDate.parse(latest) }.getOrNull() ?: return emptyList()
            return if (ChronoUnit.DAYS.between(date, today) in -1..8) items.filter { it.released == latest } else emptyList()
        }
    }
}
