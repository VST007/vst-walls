package com.vst.walls.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.vst.walls.MainActivity
import com.vst.walls.R
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.DailyPick
import com.vst.walls.data.HiddenStore
import com.vst.walls.wallpaper.WallpaperSetter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** The picture of the day on the home screen: always the same one as on the Today tab. A tap opens that tab. */
class TodayWidget : AppWidgetProvider() {
    /** A new widget, and all of them after a restart or an update of the app. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        schedule(context)
        refresh(context)
    }

    /** It was resized, or the phone was turned. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(context)

    /** The last one was removed. */
    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context).run { listOf(DAILY, NOW, ONLINE).forEach(::cancelUniqueWork) }
        WidgetStore(context).clear()
    }

    companion object {
        const val DAILY = "widget"
        const val NOW = "widget-now"
        const val ONLINE = "widget-online"

        /** Tells MainActivity to show the Today tab, whatever is open. */
        const val ACTION_TODAY = "com.vst.walls.TODAY"

        private val drawing = Mutex()

        private fun manager(context: Context): AppWidgetManager? = AppWidgetManager.getInstance(context) // null on devices without widgets

        private fun ids(context: Context): IntArray =
            manager(context)?.getAppWidgetIds(ComponentName(context, TodayWidget::class.java)) ?: IntArray(0)

        /**
         * Looks for a new day a few times a day, like auto-rotation. Android switches a part of WorkManager on and off with its
         * first and last job, which updates every widget again. This job never ends, so that can't go round in circles.
         */
        private fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetWorker>(3, TimeUnit.HOURS).setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Draws the widgets again soon, also without internet. Does nothing if there are none. */
        fun refresh(context: Context) {
            if (ids(context).isEmpty()) return
            val request = OneTimeWorkRequestBuilder<WidgetWorker>().addTag(NOW).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }

        /** The new picture didn't load: again as soon as there is internet. */
        fun refreshOnline(context: Context) {
            val request = OneTimeWorkRequestBuilder<WidgetWorker>().setConstraints(online).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONLINE, ExistingWorkPolicy.REPLACE, request)
        }

        /**
         * Shows today's picture on every widget. If it can't be loaded, the last one stays, unless the user has hidden it.
         * False if it should be tried again.
         */
        suspend fun draw(context: Context, today: LocalDate = LocalDate.now()): Boolean = drawing.withLock {
            val ids = ids(context)
            if (ids.isEmpty()) return true
            val data = CatalogRepository.get(context).load()
            val hidden = HiddenStore.get(context).load().mapTo(HashSet()) { it.id }
            val pick = DailyPick.today(today, data.catalog, data.daily, hidden)
            val store = WidgetStore(context)
            val last = withContext(Dispatchers.IO) { store.load() }
            var done = true
            val shown = when {
                pick == null -> null
                last?.item?.id == pick.id -> last
                else -> try {
                    val picture = WidgetPicture(pick, WallpaperSetter.loadBitmap(context, pick.image, PICTURE_SIDE))
                    withContext(Dispatchers.IO) { store.save(picture) }
                    picture
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    done = false
                    last?.takeIf { it.item.id !in hidden }
                }
            }
            withContext(Dispatchers.Default) {
                val manager = manager(context) ?: return@withContext
                ids.forEach { manager.updateAppWidget(it, views(context, shown, manager.getAppWidgetOptions(it))) }
            }
            done
        }

        private const val PICTURE_SIDE = 2000

        private fun views(context: Context, picture: WidgetPicture?, options: Bundle): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            // Android gives the size for a phone held upright as narrowest and highest, and for one turned sideways the other way round.
            val sideways = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            fun size(upright: String, turned: String) = options.getInt(if (sideways) turned else upright).takeIf { it > 0 } ?: 160
            val width = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            val height = size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)

            views.setViewVisibility(R.id.widget_empty, if (picture == null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_shown, if (picture == null) View.GONE else View.VISIBLE)
            if (picture != null) {
                views.setImageViewBitmap(R.id.widget_picture, WidgetPainter.picture(context, picture, width, height))
                views.setImageViewBitmap(R.id.widget_text, WidgetPainter.text(context, picture.item, width, height))
                views.setContentDescription(R.id.widget_picture, WidgetPainter.description(picture.item))
            }
            val open = Intent(context, MainActivity::class.java).setAction(ACTION_TODAY)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            return views
        }
    }
}
