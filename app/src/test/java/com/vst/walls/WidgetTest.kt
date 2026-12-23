package com.vst.walls

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.View
import android.widget.ImageView
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.DailyPick
import com.vst.walls.data.HiddenStore
import com.vst.walls.widget.Cover
import com.vst.walls.widget.TodayWidget
import com.vst.walls.widget.WidgetPainter
import com.vst.walls.widget.WidgetStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** The Today widget on a simulated home screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private val manager = AppWidgetManager.getInstance(app)
    private val day = LocalDate.of(2026, 12, 23)
    private val colors = mapOf("red" to Color.RED, "green" to Color.GREEN, "blue" to Color.BLUE)

    @Before fun setUp() {
        // The jobs do nothing by themselves here, or they would draw the real date in the middle of a test.
        val idle = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                object : Worker(appContext, workerParameters) {
                    override fun doWork(): ListenableWorker.Result = ListenableWorker.Result.success()
                }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            app, Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(idle).build(),
        )
        WidgetStore(app).clear()
        val dir = File(app.filesDir, "catalog").apply { mkdirs() }
        fun items(names: Collection<String>) = names.joinToString(",") {
            """{"id":"$it","title":"Title $it","creator":"Artist","year":"1900","source":"S","sourceUrl":"","license":"","credit":"",
                "image":"file://${picture(it).path}","thumb":""}"""
        }
        File(dir, "catalog.json").writeText("""{"items":[${items(colors.keys)}]}""")
        File(dir, "daily.json").delete()
        File(dir, "nature.json").writeText("""{"items":[${items((1..40).map { "nature$it" })}]}""")
        forgetCatalog()
    }

    @After fun tearDown() = runBlocking {
        colors.keys.forEach { HiddenStore.get(app).bringBack(it) }
        forgetCatalog()
    }

    private fun forgetCatalog() =
        CatalogRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)

    private fun picture(name: String) = File(app.filesDir, "$name.png").also { file ->
        val picture = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(colors[name] ?: Color.MAGENTA) }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun newWidget(): Int = shadowOf(manager).createWidget(TodayWidget::class.java, R.layout.widget_today)

    /** In the background, as on a phone, while this thread keeps the simulated main thread going for Coil. */
    private fun draw(date: LocalDate = day): Boolean {
        val result = CoroutineScope(Dispatchers.Default).async { TodayWidget.draw(app, date) }
        val deadline = System.currentTimeMillis() + 30_000
        while (!result.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        check(result.isCompleted) { "The widget wasn't drawn" }
        return runBlocking { result.await() }
    }

    /** The id of the picture that a widget shows, from its color; null if it shows none. It must also have that picture's title. */
    private fun shown(widget: Int): String? {
        val view = shadowOf(manager).getViewFor(widget)
        if (view.findViewById<View>(R.id.widget_shown).visibility != View.VISIBLE) return null
        val picture = view.findViewById<ImageView>(R.id.widget_picture)
        val bitmap = (picture.drawable as BitmapDrawable).bitmap
        val color = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        // The saved copy is a JPEG, so its colors are off by a hair.
        fun near(other: Int) = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).all { abs(it(color) - it(other)) < 12 }
        val id = colors.entries.single { near(it.value) }.key
        assertEquals("Today: Title $id, Artist, 1900", picture.contentDescription)
        return id
    }

    /** What the Today tab shows on that date: the same call as in TodayViewModel. */
    private fun today(date: LocalDate = day): String = runBlocking {
        val data = CatalogRepository.get(app).load()
        DailyPick.today(date, data.catalog, data.daily, HiddenStore.get(app).load().mapTo(HashSet()) { it.id })!!.id
    }

    @Test fun `every day the same picture as Today, and never a nature photo`() {
        val widget = newWidget()
        val seen = (0L..20L).map { n ->
            val date = day.plusDays(n)
            assertTrue(draw(date))
            assertEquals(today(date), shown(widget))
            shown(widget)
        }
        assertTrue("it changes", seen.toSet().size > 1)
        assertEquals("the nature photos were there to choose", 40, runBlocking { CatalogRepository.get(app).load() }.nature.items.size)
    }

    @Test fun `a hidden picture leaves the widget`() {
        val widget = newWidget()
        draw()
        val first = shown(widget)!!
        val item = runBlocking { CatalogRepository.get(app).load() }.catalog.items.first { it.id == first }
        runBlocking { HiddenStore.get(app).hide(item) }
        assertTrue(draw())
        assertFalse(first == shown(widget))
        assertEquals(today(), shown(widget))
        runBlocking { HiddenStore.get(app).bringBack(first) }
        draw()
        assertEquals(first, shown(widget))

        // Everything hidden: only the app's name is left.
        runBlocking { CatalogRepository.get(app).load().catalog.items.forEach { HiddenStore.get(app).hide(it) } }
        assertTrue(draw())
        assertNull(shown(widget))
    }

    @Test fun `without internet the last picture stays, unless it was hidden`() {
        val widget = newWidget()
        draw()
        val first = shown(widget)!!
        colors.keys.forEach { File(app.filesDir, "$it.png").delete() }
        val next = (1L..30L).map(day::plusDays).first { today(it) != first }
        assertFalse("must be tried again", draw(next))
        assertEquals(first, shown(widget))
        // The same day again needs no download, also after a restart of the phone.
        val another = newWidget()
        assertTrue(draw())
        assertEquals(first, shown(another))

        val item = runBlocking { CatalogRepository.get(app).load() }.catalog.items.first { it.id == first }
        runBlocking { HiddenStore.get(app).hide(item) }
        assertFalse(draw())
        assertNull(shown(widget))
    }

    @Test fun `a tap opens Today`() {
        val widget = newWidget()
        draw()
        shadowOf(manager).getViewFor(widget).findViewById<View>(android.R.id.background).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val intent = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertNotNull(intent)
        assertEquals(TodayWidget.ACTION_TODAY, intent.action)
        assertEquals(MainActivity::class.java.name, intent.component!!.className)
    }

    @Test fun `it looks for a new day by itself, until the last widget is gone`() {
        fun daily() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(TodayWidget.DAILY).get()
        TodayWidget.refresh(app)
        assertEquals("nothing runs without a widget", 0, WorkManager.getInstance(app).getWorkInfosForUniqueWork(TodayWidget.NOW).get().size)
        newWidget()
        val job = daily().single()
        assertEquals(WorkInfo.State.ENQUEUED, job.state)
        assertEquals(TimeUnit.HOURS.toMillis(3), job.periodicityInfo!!.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, job.constraints.requiredNetworkType)
        TodayWidget().onDisabled(app)
        assertEquals(WorkInfo.State.CANCELLED, daily().single().state)
    }

    @Test fun `the smallest size has only the title`() {
        val item = CatalogItem(
            id = "x", title = "Still Life with Flowers in an Alabaster Vase and Fruit", creator = "Anne Vallayer-Coster", year = "1783",
            source = "", sourceUrl = "", license = "", credit = "", image = "", thumb = "",
        )
        val small = WidgetPainter.text(app, item, 160, 60)
        val normal = WidgetPainter.text(app, item, 160, 180)
        val density = app.resources.displayMetrics.density
        assertTrue("${small.height}", small.height in 1..(36 * density).toInt())
        assertTrue("two lines and the artist", normal.height > 2 * small.height)
        assertTrue(small.width <= 160 * density)
        assertEquals("Anne Vallayer-Coster, 1783", WidgetPainter.byline(item))
        assertEquals("1783", WidgetPainter.byline(item.copy(creator = "")))
    }

    @Test fun `the picture fills the widget around its focus`() {
        // 300x200 on a square of 100: half its size, 50 wider than the widget.
        assertEquals(Cover(0.5f, -25f, 0f), Cover.of(300, 200, 100, 100, 0.5f, 0.5f))
        assertEquals(Cover(0.5f, -50f, 0f), Cover.of(300, 200, 100, 100, 1f, 0.5f))
        assertEquals(0f, Cover.of(300, 200, 100, 100, 0f, 0.5f).left, 0f)
        assertEquals(Cover(1f, 0f, -75f), Cover.of(300, 200, 300, 50, 0.5f, 0.5f))
    }
}
