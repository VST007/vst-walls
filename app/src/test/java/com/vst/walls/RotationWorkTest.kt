package com.vst.walls

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.vst.walls.data.FavoritesStore
import com.vst.walls.data.HiddenStore
import com.vst.walls.data.OwnPhotos
import com.vst.walls.wallpaper.Target
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.work.RotationInterval
import com.vst.walls.work.RotationScheduler
import com.vst.walls.work.RotationSettings
import com.vst.walls.work.RotationSource
import com.vst.walls.work.RotationWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

/** The schedule and the background worker, on a simulated Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RotationWorkTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val favorites = RotationSettings(
        enabled = true, source = RotationSource.FAVORITES, interval = RotationInterval.SIX_HOURS, target = Target.BOTH,
    )

    @Before fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun scheduled() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("rotation").get()

    @Test fun `saving schedules, changes and stops one single job`() {
        val scheduler = RotationScheduler(context)
        scheduler.save(RotationSettings(enabled = true))
        val first = scheduled().single()
        assertEquals(WorkInfo.State.ENQUEUED, first.state)
        assertEquals(NetworkType.CONNECTED, first.constraints.requiredNetworkType)
        assertEquals(TimeUnit.HOURS.toMillis(3), first.periodicityInfo!!.repeatIntervalMillis)

        scheduler.save(favorites)
        val second = scheduled().single()
        assertEquals(first.id, second.id)
        assertEquals(TimeUnit.HOURS.toMillis(6), second.periodicityInfo!!.repeatIntervalMillis)
        assertEquals(favorites, RotationScheduler(context).settings)

        scheduler.save(favorites.copy(enabled = false))
        assertEquals(WorkInfo.State.CANCELLED, scheduled().single().state)
    }

    @Test fun `the worker sets one favorite after the other and skips a broken one`() = runBlocking {
        val store = FavoritesStore.get(context)
        store.load().forEach { store.remove(it.item.id) }
        val red = ownPhoto(Color.RED)
        val broken = OwnPhotos.item("file:///missing.png", 100, 200)
        val blue = ownPhoto(Color.BLUE)
        store.save(red, WallpaperEditState(), now = 3)
        store.save(broken, WallpaperEditState(), now = 2)
        store.save(blue, WallpaperEditState(), now = 1)
        val scheduler = RotationScheduler(context).apply { save(favorites) }

        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(red.id, scheduler.lastFavorite)
        assertEquals(Color.RED, wallpaperColor())
        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(blue.id, scheduler.lastFavorite)
        assertEquals(Color.BLUE, wallpaperColor())
        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(red.id, scheduler.lastFavorite)
    }

    @Test fun `the worker never sets a hidden favorite`() = runBlocking {
        val store = FavoritesStore.get(context)
        store.load().forEach { store.remove(it.item.id) }
        val pictures = listOf(Color.RED, Color.GREEN, Color.BLUE).map(::ownPhoto)
        pictures.forEachIndexed { i, it -> store.save(it, WallpaperEditState(), now = 10L - i) }
        val scheduler = RotationScheduler(context).apply { save(favorites) }
        val hidden = HiddenStore.get(context)
        try {
            hidden.hide(pictures[1])
            for (next in listOf(0, 2, 0)) {
                assertEquals(ListenableWorker.Result.success(), run())
                assertEquals(pictures[next].id, scheduler.lastFavorite)
            }
            // Hiding the wallpaper that is on now keeps the order going from there.
            hidden.bringBack(pictures[1].id)
            hidden.hide(pictures[0])
            assertEquals(ListenableWorker.Result.success(), run())
            assertEquals(pictures[1].id, scheduler.lastFavorite)
            // Nothing left to show: the wallpaper stays, and the worker doesn't keep trying.
            pictures.forEach { hidden.hide(it) }
            assertEquals(ListenableWorker.Result.success(), run())
            assertEquals(pictures[1].id, scheduler.lastFavorite)
            assertEquals(Color.GREEN, wallpaperColor())
        } finally {
            pictures.forEach { hidden.bringBack(it.id) }
        }
    }

    /** In the background, as on a phone, while this thread keeps the simulated main thread going for Coil. */
    private fun run(): ListenableWorker.Result {
        val worker = TestListenableWorkerBuilder<RotationWorker>(context).build()
        val result = CoroutineScope(Dispatchers.Default).async { worker.doWork() }
        val deadline = System.currentTimeMillis() + 30_000
        while (!result.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        check(result.isCompleted) { "The worker didn't finish" }
        return runBlocking { result.await() }
    }

    private fun ownPhoto(color: Int) = File.createTempFile("photo", ".png").let { file ->
        val picture = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        OwnPhotos.item(Uri.fromFile(file).toString(), 100, 200)
    }

    private fun wallpaperColor(): Int {
        val shadow = shadowOf(WallpaperManager.getInstance(context))
        val bitmap = shadow.getBitmap(WallpaperManager.FLAG_SYSTEM)
        assertNotNull(bitmap)
        return bitmap!!.getPixel(bitmap.width / 2, bitmap.height / 2)
    }
}
