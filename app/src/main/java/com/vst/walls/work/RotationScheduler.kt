package com.vst.walls.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.vst.walls.wallpaper.Target
import java.util.concurrent.TimeUnit

/** Remembers the rotation settings and keeps Android's schedule in step with them. */
class RotationScheduler(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("rotation", Context.MODE_PRIVATE) // not backed up, see res/xml

    val settings: RotationSettings
        get() {
            val default = RotationSettings()
            return RotationSettings(
                enabled = prefs.getBoolean("enabled", default.enabled),
                source = saved("source", default.source),
                interval = saved("interval", default.interval),
                target = saved("target", default.target),
            )
        }

    /** The last favorite that the rotation set. */
    var lastFavorite: String?
        get() = prefs.getString("lastFavorite", null)
        set(id) = prefs.edit().putString("lastFavorite", id).apply()

    /** The last daily pick that the rotation set. */
    var lastDailyPick: String?
        get() = prefs.getString("lastDailyPick", null)
        set(id) = prefs.edit().putString("lastDailyPick", id).apply()

    fun save(new: RotationSettings) {
        val old = settings
        if (new == old) return
        val now = new.changesNow(old)
        prefs.edit().apply {
            putBoolean("enabled", new.enabled)
            putString("source", new.source.name)
            putString("interval", new.interval.name)
            putString("target", new.target.name)
            if (now) remove("lastDailyPick") // so today's picture is set again
        }.apply()

        val work = WorkManager.getInstance(app)
        if (!new.enabled) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<RotationWorker>(new.checkEveryHours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        // Applies to the next run only; after that it follows the interval.
        if (now) request.setNextScheduleTimeOverride(System.currentTimeMillis())
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request.build())
    }

    private inline fun <reified E : Enum<E>> saved(key: String, default: E): E =
        enumValues<E>().find { it.name == prefs.getString(key, null) } ?: default

    private companion object {
        const val WORK_NAME = "rotation"
    }
}
