package com.vst.walls.work

import com.vst.walls.wallpaper.Target
import kotlinx.coroutines.CancellationException

enum class RotationSource { DAILY_PICK, FAVORITES }

enum class RotationInterval(val hours: Long) { SIX_HOURS(6), DAILY(24), THREE_DAYS(72) }

/** What the user chose in the schedule sheet. */
data class RotationSettings(
    val enabled: Boolean = false,
    val source: RotationSource = RotationSource.DAILY_PICK,
    val interval: RotationInterval = RotationInterval.DAILY, // used only with favorites
    val target: Target = Target.BOTH,
) {
    /**
     * How often the worker wakes up. The daily pick changes at midnight, so look for a new one a
     * few times a day; the worker does nothing when it is already set.
     */
    val checkEveryHours: Long get() = if (source == RotationSource.DAILY_PICK) 3 else interval.hours

    /** True if saving this over the old settings should change the wallpaper right away. */
    fun changesNow(old: RotationSettings): Boolean =
        enabled && (!old.enabled || source != old.source || target != old.target)
}

/** Which wallpaper comes next. Plain Kotlin, so it is covered by unit tests. */
object RotationRules {

    /**
     * The ids to try, in order: from the one after the last wallpaper, around to the start.
     * The last wallpaper itself is left out unless it is the only one.
     */
    fun nextOnes(ids: List<String>, last: String?): List<String> {
        val at = ids.indexOf(last)
        return if (at < 0 || ids.size < 2) ids else ids.drop(at + 1) + ids.take(at)
    }

    /** Tries each candidate until one works and returns it, or null if they all fail. */
    suspend fun <T : Any> firstThatWorks(candidates: List<T>, set: suspend (T) -> Unit): T? {
        for (candidate in candidates) {
            try {
                set(candidate)
                return candidate
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Try the next one.
            }
        }
        return null
    }
}
