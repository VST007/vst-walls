package com.vst.walls.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.DailyPick
import com.vst.walls.data.FavoritesStore
import com.vst.walls.data.HiddenStore
import com.vst.walls.wallpaper.ScreenSize
import com.vst.walls.wallpaper.WallpaperSetter
import com.vst.walls.wallpaper.startingLook
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

/** Sets the next wallpaper in the background. */
class RotationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val scheduler = RotationScheduler(applicationContext)
    private val setter = WallpaperSetter(applicationContext)

    override suspend fun doWork(): Result {
        val settings = scheduler.settings
        if (!settings.enabled) return Result.success()
        val done = try {
            when (settings.source) {
                RotationSource.DAILY_PICK -> setDailyPick(settings)
                RotationSource.FAVORITES -> setNextFavorite(settings)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        return if (done) Result.success() else Result.retry()
    }

    private suspend fun setDailyPick(settings: RotationSettings): Boolean {
        val data = CatalogRepository.get(applicationContext).load()
        val pick = DailyPick.today(LocalDate.now(), data.catalog, data.daily, hiddenIds()) ?: return false
        if (pick.id == scheduler.lastDailyPick) return true
        val (screenW, screenH) = ScreenSize.get(applicationContext)
        setter.apply(pick, settings.target, startingLook(pick, screenW, screenH))
        scheduler.lastDailyPick = pick.id
        return true
    }

    private suspend fun hiddenIds() = HiddenStore.get(applicationContext).load().mapTo(HashSet()) { it.id }

    private suspend fun setNextFavorite(settings: RotationSettings): Boolean {
        val favorites = FavoritesStore.get(applicationContext).load().associateBy { it.item.id }
        val hidden = hiddenIds()
        val next = RotationRules.nextOnes(favorites.keys.toList(), scheduler.lastFavorite)
            .filter { it !in hidden }.map(favorites::getValue)
        if (next.isEmpty()) return true // all removed or hidden since: leave the wallpaper alone
        val set = RotationRules.firstThatWorks(next) { setter.apply(it.item, settings.target, it.edit) } ?: return false
        scheduler.lastFavorite = set.item.id
        return true
    }
}
