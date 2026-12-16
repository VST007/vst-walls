package com.vst.walls

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RenderEffect
import android.media.ImageReader
import com.vst.walls.wallpaper.DuotoneColors
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.FilterShaders
import com.vst.walls.wallpaper.FocusZone
import com.vst.walls.wallpaper.GpuExport
import com.vst.walls.wallpaper.PreviewEffects
import com.vst.walls.wallpaper.Renderer
import com.vst.walls.wallpaper.RibbedGlass
import com.vst.walls.wallpaper.SceneAnalysis
import com.vst.walls.wallpaper.SceneAssets
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Draws with real Android graphics code: what the editor shows must be what gets saved. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RendererTest {
    private val outW = 540
    private val outH = 1200

    /** A soft, colorful, wide picture, the same at any size. */
    private fun picture(w: Int, h: Int = w * 3 / 4): Bitmap {
        val px = IntArray(w * h) { i ->
            val x = (i % w).toFloat() / w
            val y = (i / w).toFloat() / h
            Color.rgb((60 + 160 * x).toInt(), (200 - 120 * y).toInt(), (90 + 80 * x * y).toInt())
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun scene(image: Bitmap) =
        SceneAssets.build(image, outW, outH)

    /** What the editor draws on a phone before Android 12. */
    private fun preview(scene: SceneAssets, w: Int, h: Int, e: WallpaperEditState): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            if (e.selectedFilter == WallpaperFilter.RIBBED_GLASS) {
                RibbedGlass.draw(canvas, w, h) { Renderer.drawSimplePreview(canvas, scene, w, h, e) }
            } else {
                Renderer.drawSimplePreview(canvas, scene, w, h, e)
            }
            if (e.selectedFilter == WallpaperFilter.FILM_GRAIN) Renderer.drawGrain(canvas, w, h)
            Renderer.drawFocus(canvas, scene, w, h, e)
            Renderer.drawVignette(canvas, w, h, e)
            Renderer.drawDim(Canvas(it), w, h, e)
        }

    private fun assertSameLook(name: String, small: Bitmap, full: Bitmap, limit: Double = 2.0) {
        val shrunk = Bitmap.createScaledBitmap(full, small.width, small.height, true)
        var total = 0L
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val a = small.getPixel(x, y)
            val b = shrunk.getPixel(x, y)
            total += abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))
        }
        val average = total / (3.0 * small.width * small.height)
        assertTrue("$name: preview and wallpaper differ by $average of 255", average < limit)
    }

    @Test
    fun previewMatchesTheWallpaperInEveryFit() {
        val small = scene(picture(800))
        val full = scene(picture(1600))
        FitMode.entries.forEach { fit ->
            listOf(
                WallpaperEditState(fitMode = fit),
                WallpaperEditState(
                    fitMode = fit, zoom = 1.3f, rotation = 20f, offsetX = 0.1f, offsetY = -0.05f,
                    dim = 0.3f, contrast = 1.3f, saturation = 0.4f,
                ),
            ).forEach { e ->
                assertSameLook("$e", preview(small, 180, 400, e), Renderer.render(full, outW, outH, e))
            }
        }
    }

    @Test
    fun gradientFadesToPureBlackOnlyTowardsTheBars() {
        val out = Renderer.render(scene(picture(1600)), outW, outH, WallpaperEditState(fitMode = FitMode.GRADIENT))
        val plain = Renderer.render(scene(picture(1600)), outW, outH, WallpaperEditState(fitMode = FitMode.BLURRED))
        // The picture is 405 px tall, from y = 397.5 to 802.5.
        assertEquals(Color.BLACK, out.getPixel(270, 100))
        assertTrue(Color.green(out.getPixel(270, 400)) < 10)
        assertTrue(Color.green(out.getPixel(270, 434)) in 60..130)           // halfway through the fade
        assertTrue(abs(Color.green(out.getPixel(270, 600)) - Color.green(plain.getPixel(270, 600))) <= 1)
        assertTrue(abs(Color.green(out.getPixel(2, 600)) - Color.green(plain.getPixel(2, 600))) <= 1) // sides don't fade
    }

    @Test
    fun dimIsAppliedLastOverTheBlur() {
        val s = scene(picture(1600))
        val plain = Renderer.render(s, outW, outH, WallpaperEditState(blur = 0.5f))
        val dimmed = Renderer.render(s, outW, outH, WallpaperEditState(blur = 0.5f, dim = 0.5f))
        val a = plain.getPixel(270, 600)
        val b = dimmed.getPixel(270, 600)
        assertEquals(Color.green(a) / 2f, Color.green(b).toFloat(), 2f)
        assertEquals(255, Color.alpha(b))
    }

    @Test
    fun previewMatchesTheWallpaperInEveryFilterWithFocus() {
        val small = scene(picture(800))
        val full = scene(picture(1600))
        WallpaperFilter.entries.forEach { filter ->
            FitMode.entries.forEach { fit ->
                val e = WallpaperEditState(
                    fitMode = fit, zoom = 1.2f, rotation = 15f, dim = 0.2f, saturation = 1.4f, selectedFilter = filter,
                    focusEnabled = true, focusX = 0.6f, focusY = 0.4f, focusSize = 0.2f,
                )
                // Single grains can't match at two sizes, so the limit is wider there.
                val limit = if (filter == WallpaperFilter.FILM_GRAIN) 8.0 else 2.0
                assertSameLook("$e", preview(small, 180, 400, e), Renderer.render(full, outW, outH, e, gpu = false), limit)
            }
        }
    }

    /** Runs an effect the way GpuExport does. Simulated Android can't do its last step, the copy out of GPU memory. */
    private fun onGpu(src: Bitmap, effect: RenderEffect): Bitmap =
        ImageReader.newInstance(src.width, src.height, PixelFormat.RGBA_8888, 1).use { reader ->
            GpuExport.drawInto(reader, src, effect).use { image ->
                val plane = image.planes[0]
                val px = IntArray(src.width * src.height) { i ->
                    val at = i / src.width * plane.rowStride + i % src.width * plane.pixelStride
                    fun byte(n: Int) = plane.buffer.get(at + n).toInt() and 255
                    Color.argb(byte(3), byte(2), byte(1), byte(0)) // simulated Android stores blue first
                }
                Bitmap.createBitmap(px, src.width, src.height, Bitmap.Config.ARGB_8888)
            }
        }

    @Test @Config(sdk = [35]) // the simulated Android 14 is too old for shaders
    fun shadersLookLikeTheSimpleFilters() {
        val s = scene(picture(1600))
        val src = Renderer.render(s, outW, outH, WallpaperEditState())
        listOf(WallpaperFilter.OLED_NOIR, WallpaperFilter.DUOTONE, WallpaperFilter.FILM_GRAIN).forEach { filter ->
            // The export's shader alone, then the preview's blur and shader together.
            val sharp = WallpaperEditState(selectedFilter = filter)
val limit = if (filter == WallpaperFilter.OLED_NOIR) 8.0 else 5.0 // the shaders are curves, the simple versions straight lines
            assertSameLook(
                "$filter", onGpu(src, FilterShaders().effect(filter, DuotoneColors.MIDNIGHT, outW)!!), Renderer.render(s, outW, outH, sharp, gpu = false), limit,
            )
            val soft = sharp.copy(blur = 0.5f)
            assertSameLook(
                "$filter with blur", onGpu(src, PreviewEffects().create(soft, outW, outW.toFloat(), outH.toFloat())!!),
                Renderer.render(s, outW, outH, soft, gpu = false), limit,
            )
        }
    }

    /** Catches swapped color channels, in the shader or in onGpu(). */
    @Test @Config(sdk = [35])
    fun duotoneGoesFromBlueShadowsToWarmHighlights() {
        val duotone = FilterShaders().effect(WallpaperFilter.DUOTONE, DuotoneColors.MIDNIGHT, 64)!!
        fun of(color: Int) =
            onGpu(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }, duotone).getPixel(32, 32)
        assertTrue(Color.blue(of(Color.BLACK)) > Color.red(of(Color.BLACK)) + 30)
        assertTrue(Color.red(of(Color.WHITE)) > Color.blue(of(Color.WHITE)) + 30)
    }

    @Test @Config(sdk = [35])
    fun noirShaderMakesPureBlack() {
        val dark = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(16, 17, 20)) }
        val noir = FilterShaders().effect(WallpaperFilter.OLED_NOIR, DuotoneColors.MIDNIGHT, 64)!!
        assertEquals(Color.BLACK, onGpu(dark, noir).getPixel(32, 32))
    }

    @Test
    fun noirTurnsNearBlackIntoPureBlackAndDropsColor() {
        val dark = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(16, 17, 20)) }
        val noir = WallpaperEditState(selectedFilter = WallpaperFilter.OLED_NOIR)
        assertEquals(Color.BLACK, Renderer.render(scene(dark), outW, outH, noir).getPixel(270, 600))
        val c = Renderer.render(scene(picture(800)), outW, outH, noir).getPixel(270, 600)
        assertEquals(Color.red(c), Color.blue(c))
    }

    @Test
    fun grainKeepsPureBlackAndTheBrightness() {
        val grain = WallpaperEditState(fitMode = FitMode.GRADIENT, selectedFilter = WallpaperFilter.FILM_GRAIN)
        val out = Renderer.render(scene(picture(1600)), outW, outH, grain)
        val plain = Renderer.render(scene(picture(1600)), outW, outH, grain.copy(selectedFilter = WallpaperFilter.ORIGINAL))
        assertEquals(Color.BLACK, out.getPixel(270, 100))
        fun greens(b: Bitmap) = (100 until 440).flatMap { x -> (550 until 650).map { y -> Color.green(b.getPixel(x, y)) } }
        assertEquals(greens(plain).average(), greens(out).average(), 1.5)
        assertTrue("no grain", greens(plain).zip(greens(out)).map { (a, b) -> abs(a - b) }.average() > 4)
    }

    @Test
    fun focusIsSharpAndUnfilteredInsideAndLeavesTheRestAlone() {
        val s = scene(picture(1600))
        val filtered = WallpaperEditState(selectedFilter = WallpaperFilter.OLED_NOIR, blur = 0.5f)
        val focused = FocusZone.turnOn(filtered, 1600, 1200, outW, outH)
        val original = Renderer.render(s, outW, outH, WallpaperEditState())
        val out = Renderer.render(s, outW, outH, focused)
        assertEquals(original.getPixel(270, 600), out.getPixel(270, 600))
        assertEquals(Renderer.render(s, outW, outH, filtered).getPixel(270, 100), out.getPixel(270, 100))
    }

    @Test
    fun focusNeverCoversTheBackground() {
        // Pinched out, so the soft background shows above the picture, and a circle that reaches over its edge.
        val e = WallpaperEditState(zoom = 0.3f, blur = 0.3f)
        val focused = e.copy(focusEnabled = true, focusX = 0.5f, focusY = 0f, focusSize = 1f)
        val s = scene(picture(1600))
        // The picture is 360 px tall, from y = 420 to 780.
        assertEquals(Renderer.render(s, outW, outH, e).getPixel(270, 400), Renderer.render(s, outW, outH, focused).getPixel(270, 400))
    }

    // ---- Vignette, progressive blur, Duotone colors, ribbed glass and glow

    /** Bright lights on a dark, striped background: shows what a smooth picture would hide. */
    private fun night(w: Int): Bitmap {
        val h = w * 3 / 4
        val px = IntArray(w * h) { i ->
            val x = (i % w).toFloat() / w
            val y = (i / w).toFloat() / h
            val light = (x * 12 % 1 - 0.5f).let { it * it } + (y * 9 % 1 - 0.5f).let { it * it } < 0.04f
            if (light) Color.rgb(250, 235, 200) else Color.rgb(20, 30, (40 + 60 * y).toInt())
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private val everyFilterWithBoth = WallpaperFilter.entries.map {
        WallpaperEditState(selectedFilter = it, vignette = true, progressiveBlur = true, duotoneColors = DuotoneColors.PLUM)
    }

    @Test
    fun simplePreviewMatchesTheWallpaperWithVignetteAndProgressiveBlurInEveryFilter() {
        everyFilterWithBoth.forEach { e ->
            val limit = if (e.selectedFilter == WallpaperFilter.FILM_GRAIN) 8.0 else 2.5
            assertSameLook("$e", preview(scene(picture(800)), 180, 400, e), Renderer.render(scene(picture(1600)), outW, outH, e, gpu = false), limit)
        }
    }

    /** The live preview of Android 12 and newer against the finished wallpaper, with a picture full of edges. */
    @Test @Config(sdk = [35])
    fun livePreviewMatchesTheWallpaperForEveryNewEffect() {
        val s = scene(night(1600))
        val plain = WallpaperEditState()
        listOf(
            plain.copy(progressiveBlur = true),
            plain.copy(progressiveBlur = true, blur = 0.3f),
            plain.copy(selectedFilter = WallpaperFilter.GLOW),
            plain.copy(selectedFilter = WallpaperFilter.GLOW, progressiveBlur = true, blur = 0.2f),
            plain.copy(selectedFilter = WallpaperFilter.DUOTONE, duotoneColors = DuotoneColors.OCEAN, progressiveBlur = true),
            plain.copy(selectedFilter = WallpaperFilter.RIBBED_GLASS, progressiveBlur = true),
        ).forEach { e ->
            val drawn = Renderer.render(s, outW, outH, plain)
            val effects = PreviewEffects().create(e, outW, outW.toFloat(), outH.toFloat())!!
            var live = onGpu(drawn, effects)
            if (e.selectedFilter == WallpaperFilter.RIBBED_GLASS) {
                val inside = live
                live = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(live)
                RibbedGlass.draw(canvas, outW, outH) { canvas.drawBitmap(inside, 0f, 0f, null) }
            }
            val limit = when {
                e.selectedFilter == WallpaperFilter.DUOTONE -> 8.0 // curve against straight line
                e.blur > 0f -> 4.0 // the Blur slider's own small difference (0.7 to 0.9 here) comes on top
                else -> 2.5
            }
            assertSameLook("$e", live, Renderer.render(s, outW, outH, e, gpu = false), limit)
        }
    }

    private fun difference(a: Bitmap, b: Bitmap, rows: IntRange, columns: IntRange = 0 until outW) =
        rows.step(3).flatMap { y ->
            columns.step(3).map { x -> abs(Color.green(a.getPixel(x, y)) - Color.green(b.getPixel(x, y))) }
        }.average()

    @Test
    fun everyNewEffectShowsAndOnlyWhereItShould() {
        val s = scene(night(1600))
        val plain = WallpaperEditState()
        fun render(e: WallpaperEditState) = Renderer.render(s, outW, outH, e, gpu = false)
        val original = render(plain)

        val vignette = render(plain.copy(vignette = true))
        assertEquals("the middle stays", original.getPixel(270, 600), vignette.getPixel(270, 600))
        assertTrue(Color.blue(vignette.getPixel(2, 2)) < 0.45 * Color.blue(original.getPixel(2, 2)))

        val soft = render(plain.copy(progressiveBlur = true))
        assertEquals("the top stays sharp", 0.0, difference(original, soft, 0 until 355), 0.0)
        val (middle, bottom) = difference(original, soft, 480 until 600) to difference(original, soft, 1080 until 1200)
        assertTrue("softer toward the bottom: $middle, $bottom", middle > 1 && bottom > 2 * middle)

        val ribs = render(plain.copy(selectedFilter = WallpaperFilter.RIBBED_GLASS))
        assertTrue(difference(original, ribs, 0 until outH) > 8)

        val glow = render(plain.copy(selectedFilter = WallpaperFilter.GLOW))
        var brighter = 0
        for (y in 0 until outH step 5) for (x in 0 until outW step 5) {
            val (a, b) = Color.green(original.getPixel(x, y)) to Color.green(glow.getPixel(x, y))
            assertTrue("glow never darkens", b >= a - 1)
            if (b > a + 8) brighter++
        }
        assertTrue("only $brighter points glow", brighter > 1000)
        val dark = scene(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(90, 60, 30)) })
        assertEquals(
            "a dark picture has nothing to glow", Renderer.render(dark, outW, outH, plain).getPixel(270, 600),
            Renderer.render(dark, outW, outH, plain.copy(selectedFilter = WallpaperFilter.GLOW)).getPixel(270, 600),
        )
    }

    @Test
    fun vignetteIsAlsoOverTheFocusAndDimIsLast() {
        val s = scene(picture(1600))
        val e = FocusZone.turnOn(WallpaperEditState(), 1600, 1200, outW, outH).copy(focusSize = 1f)
        val without = Renderer.render(s, outW, outH, e).getPixel(5, 600)
        val with = Renderer.render(s, outW, outH, e.copy(vignette = true)).getPixel(5, 600)
        assertTrue(Color.green(with) < 0.9 * Color.green(without))
    }

    @Test
    fun ribsCoverTheWholeWidthAndNeverLookOutsideThePicture() {
        listOf(64, 180, 393, 540, 1080, 1440).forEach { w ->
            assertEquals(0, RibbedGlass.left(0, w))
            assertEquals(w, RibbedGlass.left(RibbedGlass.RIBS, w))
            for (rib in 0 until RibbedGlass.RIBS) {
                val width = RibbedGlass.left(rib + 1, w) - RibbedGlass.left(rib, w)
                assertTrue(RibbedGlass.source(rib, w) in 0f..(w - RibbedGlass.SQUEEZE * width))
            }
        }
        val out = Renderer.render(
            scene(picture(1600)), outW, outH, WallpaperEditState(selectedFilter = WallpaperFilter.RIBBED_GLASS),
        )
        for (x in 0 until outW) assertEquals("column $x", 255, Color.alpha(out.getPixel(x, 600)))
    }

    /** Black and white become exactly the pair's two colors, in the shader and in the simple version. */
    @Test @Config(sdk = [35])
    fun everyDuotonePairHasItsColors() {
        val shaders = FilterShaders()
        DuotoneColors.entries.forEach { pair ->
            mapOf(Color.BLACK to pair.dark, Color.WHITE to pair.light).forEach { (from, to) ->
                val flat = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(from) }
                val e = WallpaperEditState(selectedFilter = WallpaperFilter.DUOTONE, duotoneColors = pair)
                listOf(
                    onGpu(flat, shaders.effect(WallpaperFilter.DUOTONE, pair, 64)!!).getPixel(32, 32),
                    Renderer.render(scene(flat), outW, outH, e, gpu = false).getPixel(270, 600),
                ).forEach {
                    assertEquals("$pair red", to[0] * 255, Color.red(it).toFloat(), 2f)
                    assertEquals("$pair green", to[1] * 255, Color.green(it).toFloat(), 2f)
                    assertEquals("$pair blue", to[2] * 255, Color.blue(it).toFloat(), 2f)
                }
            }
        }
    }

    @Test
    fun clockTextIsDarkOnlyOnABrightPicture() {
        fun plain(color: Int) = scene(Bitmap.createBitmap(90, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(color) })
        fun dark(color: Int, e: WallpaperEditState = WallpaperEditState()) =
            SceneAnalysis.needsDarkText(plain(color), outW, outH, e)
        assertTrue(dark(Color.rgb(240, 235, 220)))
        assertFalse(dark(Color.rgb(40, 60, 90)))
        assertFalse("dim counts too", dark(Color.rgb(240, 235, 220), WallpaperEditState(dim = 0.6f)))
    }
}
