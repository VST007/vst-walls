package com.vst.walls.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException

/** Draws the Today widget in the background. */
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val done = try {
            TodayWidget.draw(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        return when {
            done -> Result.success()
            TodayWidget.NOW in tags -> {
                TodayWidget.refreshOnline(applicationContext)
                Result.success()
            }
            else -> Result.retry()
        }
    }
}
