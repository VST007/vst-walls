package com.vst.walls

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ActivityScenario
import com.vst.walls.data.Credits
import com.vst.walls.ui.Welcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Walks through the whole app on a simulated phone, a phone turned sideways and a tablet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AppScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** A fresh downloaded catalog, so the test needs no internet. */
    @Before fun setUp() {
        Welcome(RuntimeEnvironment.getApplication()).seen = true
        val file = File(RuntimeEnvironment.getApplication().filesDir, "picture.png")
        val pixels = IntArray(600 * 900) { i -> Color.rgb(60 + i / 900 / 4, 200 - i / 600 / 8, 90 + i % 600 / 8) }
        file.outputStream().use {
            Bitmap.createBitmap(pixels, 600, 900, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val picture = "file://${file.path}"
        val dir = File(RuntimeEnvironment.getApplication().filesDir, "catalog").apply { mkdirs() }
        File(dir, "catalog.json").writeText(
            """{"licenses":{"CC0-1.0":{"label":"CC0 1.0","url":"https://example.org"}},"items":[{"id":"met-1",
            "title":"Hills","creator":"A. Painter","source":"The Met","sourceUrl":"https://example.org","license":"CC0-1.0",
            "credit":"The Met, CC0","image":"$picture","thumb":"$picture","width":2000,"height":3000,"released":"${LocalDate.now()}"},{"id":"met-2","title":"Old Hills","source":"The Met",
            "sourceUrl":"https://example.org","license":"CC0-1.0","credit":"","image":"$picture","thumb":"$picture","fit":"blur"}]}""",
        )
    }

    private fun waitFor(what: SemanticsMatcher) =
        compose.waitUntil(30_000) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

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
