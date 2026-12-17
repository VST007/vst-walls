package com.vst.walls.data

import java.security.MessageDigest
import java.time.LocalDate

/**
 * Picks the wallpaper of the day. Same rule as daily_pick() in catalog/build.py:
 * the id whose sha256("yyyy-mm-dd|id") hex string is smallest wins.
 * Used when daily.json has no entry for today (an old catalog, or offline for weeks).
 */
object DailyPick {
    fun pick(date: LocalDate, ids: Collection<String>): String? =
        ids.minByOrNull { sha256Hex("$date|$it") }

    /** @param hidden ids marked "Not for me". Another picture takes their day, the same one in Today and in auto-rotation. */
    fun today(date: LocalDate, catalog: Catalog, daily: Daily?, hidden: Set<String> = emptySet()): CatalogItem? {
        val items = catalog.items.filter { it.id !in hidden }
        val byId = items.associateBy { it.id }
        daily?.days?.firstOrNull { it.date == date.toString() }?.let { day ->
            byId[day.id]?.let { return it }
        }
        val preferred = items.filter { it.fit == "crop" }.ifEmpty { items }
        return pick(date, preferred.map { it.id })?.let { byId[it] }
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
