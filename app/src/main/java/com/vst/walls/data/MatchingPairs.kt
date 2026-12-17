package com.vst.walls.data

import java.text.Normalizer
import kotlin.math.min

/** The artist's name as people write it: without dates, countries, notes and Japanese letters. "(II)" stays: that is another person. */
fun artistName(creator: String): String = creator
    .replace(Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]"), "")
    .replace(Regex("\\((?!(?:II|III|IV|V)\\))[^)]*\\)"), "")
    .replace(Regex("\\s+"), " ").trim(' ', ',')

/**
 * Finds the second picture of a pair: another work by the same artist that goes well with the first.
 * Only math on the catalog, so a picture always gets the same partner. Building it takes a moment: not on the main thread.
 */
class MatchingPairs(items: List<CatalogItem>) {
    private class Work(val item: CatalogItem) {
        /** The words of the title itself, and of the title with its series. */
        val title = words(item.title.split(SERIES).first().ifBlank { item.title })
        val all = words(item.title) - COMMON
        val portrait = item.aspect < 1
    }

    private val byArtist: Map<String, List<Work>> =
        items.filter(::suitable).groupBy { artistKey(it) }.filter { (artist, works) -> artist.isNotEmpty() && works.size > 1 }
            .mapValues { (_, works) -> works.map(::Work) }

    /** The best partner for [item] that isn't hidden, or null if it has none. */
    fun partner(item: CatalogItem, hidden: Set<String> = emptySet()): CatalogItem? {
        if (!suitable(item)) return null
        val works = byArtist[artistKey(item)] ?: return null
        val first = Work(item)
        return works.filter { it.item.id != item.id && it.item.id !in hidden && !sameWork(first, it) }
            .maxWithOrNull(compareBy<Work> { score(first, it) }.thenBy { tieBreak(item.id, it.item.id) })?.item
    }

    private companion object {
        val SERIES = Regex("\\(|,? from |\\bseries\\b", RegexOption.IGNORE_CASE)
        val SMALL = setOf("the", "a", "an", "of", "in", "on", "at", "to", "and", "with", "from", "by", "near", "for") +
            setOf("de", "het", "een", "van", "te", "en", "bij") // many Rijksmuseum titles are Dutch
        val COMMON = setOf("series", "views")
        val NO_ARTIST = Regex(
            "^(anonymous|unidentified|unknown|attributed|circle|follower|imitator|style|manner|workshop|after|school)\\b" +
                "|\\b(century|dynasty|school)\\b",
        )

        /** Pictures marked "blur" are too small to fill a screen. */
        fun suitable(item: CatalogItem) = item.fit == "crop" && item.source != "NASA" && !item.isOwnPhoto

        /** "Édouard  Manet" -> "edouard manet" */
        fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

        /** Empty when nobody knows who made it. */
        fun artistKey(item: CatalogItem): String = plain(artistName(item.creator)).let { if (NO_ARTIST.containsMatchIn(it)) "" else it }

        /** Museums spell the same Japanese place "Kambara" and "Kanbara". */
        fun words(text: String): Set<String> =
            plain(text).split(" ").filter { it.isNotEmpty() }.mapTo(HashSet()) { it.replace("mb", "nb") } - SMALL

        fun long(words: Set<String>) = words.count { it.length >= 4 }

        /** Museums often have their own print of the same work, with almost the same title. */
        fun sameWork(a: Work, b: Work): Boolean {
            if (a.title.isEmpty() || b.title.isEmpty()) return a.item.title == b.item.title
            val shared = (a.title intersect b.title).size
            return shared * 2 >= (a.title union b.title).size || shared == min(a.title.size, b.title.size)
        }

        fun score(a: Work, b: Work): Int {
            val (first, second) = a.item.collections.toSet() to b.item.collections.toSet()
            val shared = (first intersect second).size
            var score = 2 * shared - ((first union second).size - shared)
            val colors = a.item.colors intersect b.item.colors.toSet()
            if (colors.isNotEmpty()) score += if (a.item.colors.first() == b.item.colors.first()) 2 else 1
            if (a.portrait == b.portrait) score += 2
            if (a.item.source == b.item.source) {
                score += 2 + min(2, long(a.all intersect b.all)) // the same series or place
            } else if (long(a.title intersect b.title) > 0) {
                score -= 6 // could be another print of the same work after all
            }
            return score
        }

        /** Between equally good partners: always the same one, but not the same one for every picture. */
        fun tieBreak(first: String, second: String): Int = (first + second).hashCode() * -1640531535
    }
}
