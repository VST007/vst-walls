package com.vst.walls

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.vst.walls.data.AppLinks
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.Credits
import com.vst.walls.data.FavoritesStore
import com.vst.walls.ui.Welcome
import com.vst.walls.update.AppRelease
import com.vst.walls.update.UpdateState
import com.vst.walls.update.Updater
import com.vst.walls.update.WhatsNew
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/** Walks through the whole app on a simulated phone, a phone turned sideways and a tablet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AppScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** A fresh downloaded catalog, so the test needs no internet. */
    @Before fun setUp() {
        Welcome(RuntimeEnvironment.getApplication()).seen = true
        WhatsNew(RuntimeEnvironment.getApplication()).seen = BuildConfig.VERSION_CODE
        val file = File(RuntimeEnvironment.getApplication().filesDir, "picture.png")
        val pixels = IntArray(600 * 900) { i -> Color.rgb(60 + i / 900 / 4, 200 - i / 600 / 8, 90 + i % 600 / 8) }
        file.outputStream().use {
            Bitmap.createBitmap(pixels, 600, 900, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val picture = "file://${file.path}"
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "catalog").apply { mkdirs() }
        File(dir, "catalog.json").writeText(
            """{"licenses":{"CC0-1.0":{"label":"CC0 1.0","url":"https://example.org"}},"items":[
            {"id":"app-update","title":"Only for 1.0.0","source":"VST Walls","sourceUrl":"","license":"","credit":"","image":"","thumb":""},{"id":"met-1",
            "title":"Hills","creator":"A. Painter","source":"The Met","sourceUrl":"https://example.org","license":"CC0-1.0",
            "credit":"The Met, CC0","image":"$picture","thumb":"$picture","width":2000,"height":3000,"released":"${LocalDate.now()}"},{"id":"met-2","title":"Old Hills","source":"The Met",
            "sourceUrl":"https://example.org","license":"CC0-1.0","credit":"","image":"$picture","thumb":"$picture","fit":"blur"}]}""",
        )
        freshApp()
    }

    private fun waitFor(what: SemanticsMatcher) = try {
        compose.waitUntil(30_000) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: ComposeTimeoutException) {
        // There is no local build, so the build log has to say what was on the screen instead.
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString() }
        val stacks = Thread.getAllStackTraces().filter { (th, st) -> "Default" in th.name || "main" in th.name.lowercase() || "coil" in st.joinToString() || "SDK" in th.name }
            .map { (th, st) -> "STACK " + th.name + " " + th.state + " :: " + st.take(14).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber } }
        throw AssertionError("Waited for ${what.description}, but the screen shows $texts\n" + stacks.joinToString("\n"), e)
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `phone`() = walkThrough(sideways = false)

    @Test @Config(qualifiers = "w891dp-h411dp-land")
    fun `phone turned sideways`() = walkThrough(sideways = true)

    @Test @Config(qualifiers = "w1280dp-h800dp-land")
    fun `tablet`() = walkThrough(sideways = true)

    /** Every control of the Style tab, and that the Lock / Home preview starts off and never counts as a change. */
    @Test @Config(sdk = [35], qualifiers = "w411dp-h891dp-port") // the simulated Android 14 is too old for shaders
    fun `style tab`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Set as wallpaper"))
            compose.onNodeWithText("Set as wallpaper").performClick()
            waitFor(hasContentDescription("Preview the lock screen"))
            val preview = compose.onNodeWithContentDescription("Wallpaper preview")
            val size = preview.getUnclippedBoundsInRoot()

            compose.onNodeWithText("Style").performClick()
            listOf("OLED Noir", "Duotone", "Film grain", "Ribbed glass", "Glow", "Original").forEach {
                compose.onNodeWithText(it).performScrollTo().performClick()
                compose.onNodeWithText(it).assertIsSelected()
            }
            listOf("Vignette", "Progressive blur").forEach {
                compose.onNodeWithText(it).performScrollTo().performClick()
                compose.onNodeWithText(it).assertIsSelected()
            }
            compose.onNodeWithText("Picture").assertDoesNotExist()
            compose.onNodeWithText("Radial focus").performScrollTo().performClick()
            compose.onNodeWithText("Focus").assertIsSelected()

            // The color dots are there only with Duotone, and start with the first pair.
            val midnight = hasContentDescription("Duotone colors: Midnight")
            compose.onNode(midnight).assertDoesNotExist()
            compose.onNodeWithText("Duotone").performScrollTo().performClick()
            compose.onNode(midnight).assertIsSelected()
            compose.onNodeWithContentDescription("Duotone colors: Ocean").performClick()
            compose.onNodeWithContentDescription("Duotone colors: Ocean").assertIsSelected()
            assertEquals("the preview must not jump", size, preview.getUnclippedBoundsInRoot())
            compose.onNodeWithText("Original").performScrollTo().performClick()
            compose.onNode(midnight).assertDoesNotExist()
            compose.onNodeWithText("Drag to move the focus, pinch to resize it").assertIsDisplayed()
            compose.onNodeWithText("Picture").performClick()
            compose.onNodeWithText("Pinch to zoom, twist to rotate, drag to move").assertIsDisplayed()
            assertEquals("the preview must not jump", size, preview.getUnclippedBoundsInRoot())

            compose.onNodeWithContentDescription("Add to favorites with this look").performClick()
            waitFor(hasContentDescription("Remove from favorites"))
            compose.onNodeWithContentDescription("Preview the lock screen").performClick()
            compose.onNodeWithContentDescription("Remove from favorites").assertIsDisplayed()
            compose.onNodeWithContentDescription("Preview the home screen", substring = true).performClick()
            compose.onNodeWithContentDescription("Turn the preview off", substring = true).performClick()
            compose.onNodeWithContentDescription("Preview the lock screen").assertIsDisplayed()
            compose.onNodeWithText("Radial focus").performClick()
            compose.onNodeWithText("Picture").assertDoesNotExist()
        }
    }

    /** The shared catalog stays in memory between tests, so a test with its own catalog has to forget it. */
    private fun forgetCatalog() =
        CatalogRepository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)

    /** View models and the catalog would stay with the first test's app and its pictures. */
    private fun freshApp() {
        ViewModelProvider.AndroidViewModelFactory::class.java.getDeclaredField("_instance").apply { isAccessible = true }.set(null, null)
        forgetCatalog()
        CatalogRepository.get(RuntimeEnvironment.getApplication())
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `swiping through opened pictures`() {
        val dir = RuntimeEnvironment.getApplication().filesDir
        val items = (1..30).joinToString(",") {
            """{"id":"met-$it","title":"Picture $it","source":"The Met","sourceUrl":"https://example.org","license":"CC0-1.0",
                "credit":"","image":"file://$dir/picture.png","thumb":"file://$dir/picture.png","width":2000,"height":3000}"""
        }
        File(dir, "catalog/catalog.json").writeText("""{"licenses":{},"items":[$items]}""")
        forgetCatalog()
        // Now, because the view models keep the first test's app, whose folder has the usual catalog.
        CatalogRepository.get(RuntimeEnvironment.getApplication())
        try {
            ActivityScenario.launch(MainActivity::class.java).use { app ->
                fun back() {
                    app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                    compose.waitForIdle()
                }
                fun picture(n: Int) = compose.onNodeWithContentDescription("Picture $n")
                fun swipeNext(n: Int) = picture(n).performTouchInput { swipeLeft() }

                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText("Explore").performClick()
                waitFor(hasText("30 images"))
                compose.onNodeWithText("Picture 1").performClick()

                // Nothing before the first one; then forward and back.
                picture(1).performTouchInput { swipeRight() }
                compose.onNodeWithText("Picture 1").assertIsDisplayed()
                swipeNext(1)
                compose.onNodeWithText("Picture 2").assertIsDisplayed()
                compose.onNodeWithText("Picture 1").assertDoesNotExist()
                picture(2).performTouchInput { swipeRight() }
                compose.onNodeWithText("Picture 1").assertIsDisplayed()
                swipeNext(1)

                // Shown alone, a drag moves the picture and never leaves it.
                picture(2).performTouchInput { down(center); up() }
                compose.waitUntil(5_000) { compose.onAllNodes(hasText("Picture 2")).fetchSemanticsNodes().isEmpty() }
                swipeNext(2)
                picture(2).assertIsDisplayed()
                back()
                compose.onNodeWithText("Picture 2").assertIsDisplayed()

                // The editor opens the picture you swiped to, and leaves you there.
                for (n in 2..19) swipeNext(n)
                compose.onNodeWithText("Picture 20").assertIsDisplayed()
                compose.onNodeWithText("Set as wallpaper").performClick()
                waitFor(hasText("Adjust wallpaper"))
                back()
                compose.onNodeWithText("Picture 20").assertIsDisplayed()

                // Explore has moved along.
                compose.onNodeWithContentDescription("Back").performClick()
                compose.onNodeWithContentDescription("Back").assertDoesNotExist()
                compose.onNodeWithText("Picture 20").assertIsDisplayed()
            }
        } finally {
            forgetCatalog()
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `new this week chip`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Set as wallpaper"))
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasText("2 images"))
            compose.onNodeWithText("New this week").performClick()
            waitFor(hasText("1 image"))
            compose.onNodeWithText("New this week").assertIsSelected().performClick()
            waitFor(hasText("2 images"))
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `moods`() {
        val app = RuntimeEnvironment.getApplication()
        fun item(title: String, more: String) =
            """{"id":"met-$title","title":"$title","source":"The Met","sourceUrl":"https://example.org","license":"CC0-1.0","credit":"",
                "image":"file://${app.filesDir}/picture.png","thumb":"file://${app.filesDir}/picture.png","width":2000,"height":3000$more}"""
        fun open(vararg items: String, test: () -> Unit) {
            File(app.filesDir, "catalog/catalog.json").writeText(
                """{"licenses":{"CC0-1.0":{"label":"CC0 1.0","url":"https://example.org"}},"items":[${items.joinToString(",")}]}""",
            )
            freshApp()
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText("Explore").performClick()
                waitFor(hasText("${items.size} images"))
                test()
            }
        }
        fun choose(mood: String) {
            compose.onNodeWithText("Mood").performClick()
            waitFor(hasText(mood))
            compose.onNodeWithText(mood).performClick()
        }
        try {
            open(
                item("Pond", ""","moods":["calm"],"collections":["nature"]"""), item("Ship", ""","moods":["dark","stormy"]"""),
                item("Tree", ""","collections":["nature"]"""),
            ) {
                choose("Calm")
                waitFor(hasText("1 image"))
                compose.onNodeWithText("Pond").assertIsDisplayed()
                compose.onNodeWithText("Mood").assertDoesNotExist()
                compose.onNodeWithText("Calm").assertIsSelected().performClick() // the x
                waitFor(hasText("3 images"))

                // A category clears the mood, and the other way round.
                choose("Stormy")
                waitFor(hasText("1 image"))
                compose.onNodeWithText("Nature").performClick()
                waitFor(hasText("2 images"))
                compose.onNodeWithText("Nature").assertIsSelected()
                choose("Dark")
                waitFor(hasText("1 image"))
                compose.onNodeWithText("Ship").assertIsDisplayed()
            }
            open(item("Pond", ""), item("Tree", "")) { compose.onNodeWithText("Mood").assertDoesNotExist() }
        } finally {
            forgetCatalog()
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `not for me, undo and bring back`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            fun choose(entry: String) {
                compose.onNodeWithContentDescription("More").performClick()
                waitFor(hasText(entry))
                compose.onNodeWithText(entry).performClick()
            }
            // Today shows another picture at once; Undo brings the first one back.
            waitFor(hasText("Hills"))
            choose("Not for me")
            waitFor(hasText("Old Hills"))
            waitFor(hasText("Undo"))
            compose.onNodeWithText("Undo").performClick()
            waitFor(hasText("Hills"))

            // Both pictures stay in Explore. A hidden one offers the way back in its menu.
            choose("Not for me")
            waitFor(hasText("Old Hills"))
            // The message leaves by itself.
            compose.waitUntil(30_000) { compose.onAllNodes(hasText("Undo")).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasText("2 images"))
            compose.onNodeWithText("Hills").performClick()
            waitFor(hasContentDescription("More"))
            compose.onNodeWithContentDescription("More").performClick()
            waitFor(hasText("Bring back"))
            compose.onNodeWithText("About this image").performClick()
            waitFor(hasText("Credit line"))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Old Hills"))
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasContentDescription("Change wallpaper automatically, off"))
            compose.onNodeWithContentDescription("Change wallpaper automatically, off").performClick()
            waitFor(hasText("1 picture"))
            compose.onNodeWithText("Not for me").performClick()
            waitFor(hasContentDescription("Bring back Hills"))
            compose.onNodeWithContentDescription("Bring back Hills").performClick()
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("1 picture")).fetchSemanticsNodes().isEmpty() }
        }
        ActivityScenario.launch(MainActivity::class.java).use { waitFor(hasText("Hills")) }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `share a picture`() {
        val app = RuntimeEnvironment.getApplication()
        ActivityScenario.launch(MainActivity::class.java).use {
            fun share(): Intent {
                compose.onNodeWithContentDescription("More").performClick()
                waitFor(hasText("Share"))
                compose.onNodeWithText("Share").performClick()
                var menu: Intent? = null
                compose.waitUntil(30_000) {
                    compose.onAllNodes(hasText("Couldn't share", substring = true)).fetchSemanticsNodes().firstOrNull()
                        ?.let { throw AssertionError(it.config[SemanticsProperties.Text].joinToString()) }
                    shadowOf(app).nextStartedActivity?.also { menu = it } != null
                }
                assertEquals(Intent.ACTION_CHOOSER, menu!!.action)
                return menu!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
            }
            // Today
            waitFor(hasText("Hills"))
            val sent = share()
            assertEquals(
                "Hills\nA. Painter\nThe Met\n\nShared from VST Walls\n${AppLinks.RELEASES}", sent.getStringExtra(Intent.EXTRA_TEXT),
            )
            val file = sent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
            assertEquals("Hills.jpg", file.lastPathSegment!!.substringAfterLast('/'))
            val picture = app.contentResolver.openInputStream(file).use { BitmapFactory.decodeStream(it)!! }
            assertEquals("the whole picture", 600 to 900, picture.width to picture.height)

            // Explore, with a picture that has no artist and no year
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasText("2 images"))
            compose.onNodeWithText("Old Hills").performClick()
            waitFor(hasContentDescription("More"))
            assertTrue(share().getStringExtra(Intent.EXTRA_TEXT)!!.startsWith("Old Hills\nThe Met\n\n"))
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `matching pair`() {
        val app = RuntimeEnvironment.getApplication()
        val items = listOf("Rain" to "B. Printer (I)", "Snow" to "B. Printer (Dutch, 1800)", "Alone" to "C. Single").joinToString(",") { (title, artist) ->
            """{"id":"met-$title","title":"$title","creator":"$artist","source":"The Met","sourceUrl":"https://example.org","license":"CC0-1.0",
                "credit":"","image":"file://${app.filesDir}/picture.png","thumb":"file://${app.filesDir}/picture.png","width":2000,"height":3000}"""
        }
        File(app.filesDir, "catalog/catalog.json").writeText("""{"licenses":{},"items":[$items]}""")
        freshApp()
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText("Matching pair").assertDoesNotExist() // never on Today
                compose.onNodeWithText("Explore").performClick()
                waitFor(hasText("3 images"))
                compose.onNodeWithText("Alone").performClick()
                waitFor(hasContentDescription("Back"))
                compose.onNodeWithText("Matching pair").assertDoesNotExist()
                compose.onNodeWithContentDescription("Back").performClick()
                waitFor(hasText("3 images"))

                compose.onNodeWithText("Rain").performClick()
                waitFor(hasText("Matching pair"))
                compose.onNodeWithText("Matching pair").performClick()
                waitFor(hasText("Two works by B. Printer"))
                waitFor(hasContentDescription("Lock screen: Rain"))
                compose.onNodeWithContentDescription("Home screen: Snow").assertIsDisplayed()
                compose.onNodeWithText("Swap").assertIsDisplayed().performClick()
                waitFor(hasContentDescription("Lock screen: Snow"))
                compose.onNodeWithContentDescription("Home screen: Rain").performTouchInput { swipeLeft() }
                waitFor(hasText("Set both") and isEnabled())
                compose.onNodeWithText("Set both").assertIsDisplayed().performClick()
                waitFor(hasText("The pair is on your lock and home screens"))
                compose.onNodeWithText("Swap").assertDoesNotExist()
            }
        } finally {
            forgetCatalog()
        }
    }

    /** Otherwise new things in the catalog stay invisible in a test build, because the published one lacks them. */
    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `pair stress`() {
        val app = RuntimeEnvironment.getApplication()
        val items = listOf("Rain" to "B. Printer (I)", "Snow" to "B. Printer (Dutch, 1800)", "Alone" to "C. Single").joinToString(",") { (title, artist) ->
            """{"id":"met-$title","title":"$title","creator":"$artist","source":"The Met","sourceUrl":"https://example.org","license":"CC0-1.0",
                "credit":"","image":"file://${app.filesDir}/picture.png","thumb":"file://${app.filesDir}/picture.png","width":2000,"height":3000}"""
        }
        File(app.filesDir, "catalog/catalog.json").writeText("""{"licenses":{},"items":[$items]}""")
        val wrong = mutableListOf<String>()
        try {
            repeat(40) { round ->
                freshApp()
                coil.Coil.imageLoader(app).memoryCache?.clear()
                try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText("Matching pair").assertDoesNotExist() // never on Today
                compose.onNodeWithText("Explore").performClick()
                waitFor(hasText("3 images"))
                compose.onNodeWithText("Alone").performClick()
                waitFor(hasContentDescription("Back"))
                compose.onNodeWithText("Matching pair").assertDoesNotExist()
                compose.onNodeWithContentDescription("Back").performClick()
                waitFor(hasText("3 images"))

                compose.onNodeWithText("Rain").performClick()
                waitFor(hasText("Matching pair"))
                compose.onNodeWithText("Matching pair").performClick()
                waitFor(hasText("Two works by B. Printer"))
                waitFor(hasContentDescription("Lock screen: Rain"))
                compose.onNodeWithContentDescription("Home screen: Snow").assertIsDisplayed()
                compose.onNodeWithText("Swap").assertIsDisplayed().performClick()
                waitFor(hasContentDescription("Lock screen: Snow"))
                compose.onNodeWithContentDescription("Home screen: Rain").performTouchInput { swipeLeft() }
                waitFor(hasText("Set both") and isEnabled())
                compose.onNodeWithText("Set both").assertIsDisplayed().performClick()
                waitFor(hasText("The pair is on your lock and home screens"))
                compose.onNodeWithText("Swap").assertDoesNotExist()
            }

                } catch (e: AssertionError) {
                    val stacks = Thread.getAllStackTraces().filter { (th, st) -> st.any { "coil" in it.className || "walls" in it.className || "kotlinx" in it.className || "okio" in it.className } }
                        .map { (th, st) -> th.name + " " + th.state + "\n   " + st.take(22).joinToString("\n   ") }
                    wrong += "ROUND $round: ${e.message}\n" + stacks.joinToString("\n")
                }
            }
            if (wrong.isNotEmpty()) throw AssertionError("${wrong.size} of 40 went wrong\n" + wrong.take(2).joinToString("\n"))
            println("ALL 40 FINE")
        } finally {
            forgetCatalog()
        }
    }

    /** Otherwise new things in the catalog stay invisible in a test build, because the published one lacks them. */
    @Test
    fun `a test build ignores what an older build downloaded`() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("", BuildConfig.CATALOG_URL)
        fun origin() = runBlocking {
            forgetCatalog()
            CatalogRepository.get(app).load().origin
        }
        try {
            assertEquals("downloaded", origin())
            val info = shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName)
            info.lastUpdateTime = System.currentTimeMillis() + 60_000
            assertTrue(origin() != "downloaded")
        } finally {
            forgetCatalog()
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `story behind a picture`() {
        val app = RuntimeEnvironment.getApplication()
        fun item(title: String, more: String = "") =
            """{"id":"aic-$title","title":"$title","source":"Art Institute of Chicago","sourceUrl":"https://example.org","license":"CC0-1.0",
                "credit":"","image":"file://${app.filesDir}/picture.png","thumb":"file://${app.filesDir}/picture.png","width":2000,"height":3000$more}"""
        val story = "The painter walked here every morning. He never sold this one."
        fun catalog(vararg items: String) {
            File(app.filesDir, "catalog/catalog.json").writeText(
                """{"licenses":{"CC0-1.0":{"label":"CC0 1.0","url":"https://example.org"},
                    "CC-BY-4.0":{"label":"CC BY 4.0","url":"https://example.org/by","credit_required":true}},"items":[${items.joinToString(",")}]}""",
            )
            freshApp()
        }
        fun openFromExplore(title: String) {
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasText("2 images"))
            compose.onNodeWithText(title).performClick()
            waitFor(hasContentDescription("Back"))
        }
        try {
            // A favorite that was saved before its picture had a story.
            catalog(item("Walk"), item("Plain"))
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Set as wallpaper"))
                openFromExplore("Walk")
                compose.onNodeWithContentDescription("Add to favorites").performClick()
                waitFor(hasContentDescription("Remove from favorites"))
            }
            catalog(item("Walk", ""","story":"$story","storyLicense":"CC-BY-4.0","storyShortened":true"""), item("Plain"))
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText(story).assertDoesNotExist() // never on Today's card
                openFromExplore("Plain")
                compose.onNodeWithText(story).assertDoesNotExist()
                compose.onNodeWithContentDescription("Back").performClick()
                waitFor(hasText("2 images"))
                compose.onNodeWithText("Favorites").performClick()
                waitFor(hasText("1 image"))
                compose.onNodeWithText("Walk").performClick()
                waitFor(hasText(story))
                compose.onNodeWithText(story).assertIsDisplayed().performClick()
                waitFor(hasText("Source: Art Institute of Chicago, shortened \u00b7 CC BY 4.0"))
                waitFor(hasText("Credit line"))
            }
        } finally {
            runBlocking { FavoritesStore.get(app).remove("aic-Walk") } // the store stays in memory between tests
            forgetCatalog()
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `welcome shows only the first time`() {
        val welcome = Welcome(RuntimeEnvironment.getApplication())
        welcome.seen = false
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Start exploring"))
            compose.onNodeWithText("Set as wallpaper").assertDoesNotExist()
            compose.onNodeWithText("Start exploring").performClick()
            waitFor(hasText("Set as wallpaper"))
        }
        assertTrue(welcome.seen)
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Set as wallpaper"))
            compose.onNodeWithText("Start exploring").assertDoesNotExist()
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land")
    fun `welcome can be left on a phone turned sideways`() {
        Welcome(RuntimeEnvironment.getApplication()).seen = false
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Start exploring"))
            compose.onNodeWithText("Start exploring").performScrollTo().performClick()
            waitFor(hasText("Set as wallpaper"))
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `what's new shows once, to people who update`() {
        val versions = WhatsNew(RuntimeEnvironment.getApplication())
        versions.seen = 0 // as after 1.0.0
        val title = "What\u2019s new in ${BuildConfig.VERSION_NAME}"
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText(title))
            versions.highlights().forEach { line -> compose.onNodeWithText(line.title).assertExists() }
            compose.onNodeWithText("Got it").performClick()
            compose.waitUntil(5_000) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isEmpty() }
        }
        assertEquals(BuildConfig.VERSION_CODE, versions.seen)

        // A new user gets the welcome instead.
        versions.seen = 0
        Welcome(RuntimeEnvironment.getApplication()).seen = false
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor(hasText("Start exploring"))
            compose.onNodeWithText("Start exploring").performClick()
            waitFor(hasText("Set as wallpaper"))
            compose.onNodeWithText(title).assertDoesNotExist()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun updateState() = Updater::class.java.getDeclaredField("_state").apply { isAccessible = true }
        .get(Updater.get(RuntimeEnvironment.getApplication())) as MutableStateFlow<UpdateState>

    @Test @Config(qualifiers = "w411dp-h891dp-port")
    fun `a new version pops up once, then waits in Explore`() {
        val release = AppRelease(99999, "9.9.9", "", "", notes = "- **Big news:** text")
        updateState().value = UpdateState.Available(release)
        val title = "Version 9.9.9 is here"
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Big news"))
                compose.onNodeWithText("Update").assertIsDisplayed()
                compose.onNodeWithText("Later").performClick()
                compose.waitUntil(5_000) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isEmpty() }
                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText("Explore").performClick()
                waitFor(hasText(title, substring = true))
                compose.onNodeWithText(title, substring = true).performClick()
                waitFor(hasText("Big news"))
                updateState().value = UpdateState.Downloading(release, 0.43f)
                waitFor(hasText("Downloading, 43%"))
                updateState().value = UpdateState.Failed(release, "Something went wrong")
                waitFor(hasText("Download page"))
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                waitFor(hasText("Set as wallpaper"))
                compose.onNodeWithText(title).assertDoesNotExist()
            }
        } finally {
            updateState().value = UpdateState.None
        }
    }

    private fun walkThrough(sideways: Boolean) {
        ActivityScenario.launch(MainActivity::class.java).use { app ->
            fun back() {
                app.onActivity { it.onBackPressedDispatcher.onBackPressed() }
                compose.waitForIdle()
            }

            // Today
            waitFor(hasText("Set as wallpaper"))
            compose.onNodeWithText("Set as wallpaper").assertIsDisplayed()

            // Editor: the preview stays big enough to use, and every control can be reached
            compose.onNodeWithText("Set as wallpaper").performClick()
            waitFor(hasText("Adjust wallpaper"))
            val preview = compose.onNodeWithContentDescription("Wallpaper preview").getUnclippedBoundsInRoot().height
            assertTrue("preview is only $preview high", preview > 200.dp)
            listOf("Adjust", "Style", "Set wallpaper").forEach {
                val control = compose.onNodeWithText(it)
                if (sideways) control.performScrollTo() // only the sideways layout scrolls
                control.assertIsDisplayed()
            }
            back()
            compose.onNodeWithText("Set as wallpaper").assertIsDisplayed()

            // Explore, then Back to Today
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasContentDescription("About and credits"))
            back()
            waitFor(hasText("Set as wallpaper"))

            // Credits and a license text
            compose.onNodeWithText("Explore").performClick()
            waitFor(hasContentDescription("About and credits"))
            compose.onNodeWithContentDescription("About and credits").performClick()
            waitFor(hasText("VST Walls ${BuildConfig.VERSION_NAME}"))
            compose.onNodeWithText("Suggest a feature").assertIsDisplayed()
            compose.onNodeWithText(Credits.sources.first().name).assertIsDisplayed()
            if (!sideways) {
                compose.onNodeWithText("Space Grotesk font").performClick()
                waitFor(hasText("Back to credits"))
                compose.onNodeWithText("Back to credits").performClick()
                waitFor(hasText("Space Grotesk font"))
            }
        }
    }
}
