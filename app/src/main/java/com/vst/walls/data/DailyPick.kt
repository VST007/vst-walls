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

    fun today(date: LocalDate, catalog: Catalog, daily: Daily?): CatalogItem? {
        if (catalog.items.isEmpty()) return null
        val byId = catalog.items.associateBy { it.id }
        daily?.days?.firstOrNull { it.date == date.toString() }?.let { day ->
            byId[day.id]?.let { return it }
        }
        val preferred = catalog.items.filter { it.fit == "crop" }.ifEmpty { catalog.items }
        return pick(date, preferred.map { it.id })?.let { byId[it] }
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
