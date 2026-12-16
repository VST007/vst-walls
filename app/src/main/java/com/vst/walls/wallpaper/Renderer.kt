package com.vst.walls.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws the wallpaper. The editor preview and the final wallpaper both use drawScene(), drawFocus(), drawVignette() and drawDim(). */
object Renderer {
    private const val SMALL_WIDTH = 180
    private const val GLOW_WIDTH = 360

    fun matrix(imageW: Int, imageH: Int, outW: Int, outH: Int, e: WallpaperEditState): Matrix {
        val p = WallpaperTransform.placement(imageW, imageH, outW, outH, e)
        return Matrix().apply {
            setTranslate(-imageW / 2f, -imageH / 2f)
            postScale(p.scale, p.scale)
            postRotate(p.rotation)
            postTranslate(p.centerX, p.centerY)
        }
    }

    /** Steps 1 and 2 of the render order: the fit background, the image, then saturation and contrast. */
    fun drawScene(canvas: Canvas, scene: SceneAssets, outW: Int, outH: Int, e: WallpaperEditState) {
        val start = canvas.save()
        startTone(canvas, outW, outH, e)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val image = scene.image
        val matrix = matrix(image.width, image.height, outW, outH, e)
        when (e.fitMode) {
            FitMode.CROP, FitMode.BLURRED -> {
                canvas.drawBitmap(scene.softBackground, null, Rect(0, 0, outW, outH), paint)
                canvas.drawColor(Color.argb(90, 0, 0, 0))
                canvas.drawBitmap(image, matrix, paint)
            }
            FitMode.GRADIENT -> {
                canvas.drawColor(Color.BLACK)
                drawFaded(canvas, image, matrix, Fade.isVertical(image.width, image.height, outW, outH), paint)
            }
        }
        canvas.restoreToCount(start)
    }

    /** Everything drawn until the canvas is restored gets the user's saturation and contrast. */
    private fun startTone(canvas: Canvas, outW: Int, outH: Int, e: WallpaperEditState) {
        if (Tone.isNeutral(e.contrast, e.saturation)) return
        val tone = Paint().apply { colorFilter = ColorMatrixColorFilter(Tone.matrix(e.contrast, e.saturation)) }
        canvas.saveLayer(0f, 0f, outW.toFloat(), outH.toFloat(), tone)
    }

    /**
     * Step 5 of the render order: the picture again, sharp and unfiltered, only inside the focus circle.
     * Leaves out the fit background, so that stays soft everywhere.
     */
    fun drawFocus(canvas: Canvas, scene: SceneAssets, outW: Int, outH: Int, e: WallpaperEditState) {
        if (!e.focusEnabled) return
        val image = scene.image
        val w = image.width.toFloat()
        val h = image.height.toFloat()
        val matrix = matrix(image.width, image.height, outW, outH, e)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val mask = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                e.focusX * w, e.focusY * h, FocusZone.radius(image.width, image.height, e) * FocusZone.OUTER,
                black(FocusZone.opacities), FocusZone.positions, Shader.TileMode.CLAMP,
            )
        }
        val layer = canvas.saveLayer(0f, 0f, outW.toFloat(), outH.toFloat(), null)
        val toned = canvas.save()
        startTone(canvas, outW, outH, e)
        if (e.fitMode == FitMode.GRADIENT) {
            // The faded edges need the same black behind them as in drawScene().
            canvas.save()
            canvas.concat(matrix)
            canvas.drawRect(0f, 0f, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
            canvas.restore()
            drawFaded(canvas, image, matrix, Fade.isVertical(image.width, image.height, outW, outH), paint)
        } else {
            canvas.drawBitmap(image, matrix, paint)
        }
        canvas.restoreToCount(toned)
        canvas.concat(matrix)
        // Larger than the image, so the mask also covers its smoothed edges.
        canvas.drawRect(-w, -h, 2 * w, 2 * h, mask)
        canvas.restoreToCount(layer)
    }

    private fun black(opacities: FloatArray) =
        IntArray(opacities.size) { Color.argb((opacities[it] * 255).roundToInt(), 0, 0, 0) }

    /** Drawn in image space, so the fade follows the image's zoom and rotation. */
    private fun drawFaded(canvas: Canvas, image: Bitmap, matrix: Matrix, vertical: Boolean, paint: Paint) {
        val w = image.width.toFloat()
        val h = image.height.toFloat()
        val mask = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(
                0f, 0f, if (vertical) 0f else w, if (vertical) h else 0f,
                black(Fade.opacities), Fade.positions, Shader.TileMode.CLAMP,
            )
        }
        val layer = canvas.saveLayer(null, null)
        canvas.concat(matrix)
        canvas.drawBitmap(image, 0f, 0f, paint)
        // Larger than the image, so the mask has no edge of its own along the sides that don't fade.
        canvas.drawRect(-w, -h, 2 * w, 2 * h, mask)
        canvas.restoreToCount(layer)
    }

    /** Step 6 of the render order. Over the focus too, so a circle near an edge doesn't leave a bright hole. */
    fun drawVignette(canvas: Canvas, outW: Int, outH: Int, e: WallpaperEditState) {
        if (!e.vignette) return
        val paint = Paint(Paint.DITHER_FLAG).apply { shader = Vignette.shader(outW, outH) }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
    }

    /** The last step of the render order: black over everything. */
    fun drawDim(canvas: Canvas, outW: Int, outH: Int, e: WallpaperEditState) {
        if (e.dim <= 0f) return
        val black = Paint().apply { color = Color.argb((e.dim * 255).roundToInt(), 0, 0, 0) }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), black)
    }

    /**
     * The finished wallpaper at full screen size: scene, tone, blur, filter, focus, vignette, dim.
     * @param gpu false = always use the simpler filters that work on every phone.
     */
    fun render(scene: SceneAssets, outW: Int, outH: Int, e: WallpaperEditState, gpu: Boolean = true): Bitmap {
        val sharp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        drawScene(Canvas(sharp), scene.stretchedTo(outW, outH), outW, outH, e)
        val soft = WallpaperTransform.blurPlan(e.blur, outW)?.let { blurWhole(sharp, it) } ?: sharp
        if (e.progressiveBlur) drawSoftBottom(Canvas(soft), soft, outW, outH)
        val out = filtered(soft, e.selectedFilter, e.duotoneColors, gpu)
        val canvas = Canvas(out)
        drawFocus(canvas, scene, outW, outH, e)
        drawVignette(canvas, outW, outH, e)
        drawDim(canvas, outW, outH, e)
        return out
    }

    /** Step 4 of the render order. The result can be drawn on. */
    private fun filtered(b: Bitmap, filter: WallpaperFilter, colors: DuotoneColors, gpu: Boolean): Bitmap {
        if (filter == WallpaperFilter.ORIGINAL) return b
        if (filter == WallpaperFilter.GLOW) return b.also { drawGlow(Canvas(it), it, it.width, it.height) }
        if (filter == WallpaperFilter.RIBBED_GLASS) {
            return Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also {
                val glass = Canvas(it)
                val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                RibbedGlass.draw(glass, b.width, b.height) { glass.drawBitmap(b, 0f, 0f, paint) }
            }
        }
        if (gpu && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GpuExport.filter(b, filter, colors)?.let { return it }
        }
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        withFilterColors(canvas, b.width, b.height, filter, colors) { canvas.drawBitmap(b, 0f, 0f, null) }
        if (filter == WallpaperFilter.FILM_GRAIN) drawGrain(canvas, b.width, b.height)
        return out
    }

    /** The filter's colors without a GPU shader, on everything that [draw] draws. */
    inline fun withFilterColors(
        canvas: Canvas, outW: Int, outH: Int, filter: WallpaperFilter, colors: DuotoneColors, draw: () -> Unit,
    ) {
        val start = canvas.save()
        Filters.colorMatrix(filter, colors)?.let {
            val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(it) }
            canvas.saveLayer(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
        }
        draw()
        canvas.restoreToCount(start)
    }

    /** Film grain without a GPU shader. Draws over what is already on the canvas. */
    fun drawGrain(canvas: Canvas, outW: Int, outH: Int) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            shader = Grain.shader(outW)
            alpha = (Grain.strength(outW) * 255).roundToInt()
            xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
    }

    /**
     * Steps 1 to 4 for a live preview on phones before Android 12, which have no RenderEffect: the Blur slider doesn't
     * show there. Without grain and ribbed glass, which the editor draws over and around it on newer phones too.
     */
    fun drawSimplePreview(canvas: Canvas, scene: SceneAssets, outW: Int, outH: Int, e: WallpaperEditState) {
        val glows = e.selectedFilter == WallpaperFilter.GLOW
        // Small is enough: it is only shown blurred.
        val small = if (!glows && !e.progressiveBlur) null else {
            val w = min(outW, SMALL_WIDTH)
            val h = max(1, w * outH / outW)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { drawScene(Canvas(it), scene, w, h, e) }
        }
        withFilterColors(canvas, outW, outH, e.selectedFilter, e.duotoneColors) {
            drawScene(canvas, scene, outW, outH, e)
            if (small != null && e.progressiveBlur) drawSoftBottom(canvas, small, outW, outH)
        }
        if (small != null && glows) drawGlow(canvas, small, outW, outH)
    }

    /** Progressive blur without RenderEffect. [picture]: what is already on the canvas, at any size. */
    private fun drawSoftBottom(canvas: Canvas, picture: Bitmap, outW: Int, outH: Int) {
        val (w, h) = outW.toFloat() to outH.toFloat()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        // All blurred before the first is drawn: [picture] can be the canvas's own bitmap.
        ProgressiveBlur.layers
            .mapNotNull { layer -> WallpaperTransform.blurPlan(layer.blur, picture.width)?.let { layer to blurSmall(picture, it) } }
            .forEach { (layer, soft) ->
                val start = canvas.saveLayer(0f, 0f, w, h, null)
                canvas.drawBitmap(soft, null, Rect(0, 0, outW, outH), paint)
                val mask = Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = layer.mask(outH)
                }
                canvas.drawRect(0f, 0f, w, h, mask)
                canvas.restoreToCount(start)
            }
    }

    /** Glow without RenderEffect. [picture]: what is already on the canvas, at any size. */
    private fun drawGlow(canvas: Canvas, picture: Bitmap, outW: Int, outH: Int) {
        // Shrunk first, about as small as the preview, so fine stars glow as much there as in the wallpaper.
        val small = shrunk(picture, GLOW_WIDTH)
        val plan = WallpaperTransform.blurPlan(Glow.BLUR, small.width) ?: return
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
        canvas.drawBitmap(blurSmall(small, plan, Glow.brightParts()), null, Rect(0, 0, outW, outH), paint)
    }

    /** Halves the size as often as needed, so every pixel counts. */
    private fun shrunk(b: Bitmap, width: Int): Bitmap {
        var small = b
        while (small.width > width) {
            val w = max(width, small.width / 2)
            small = Bitmap.createScaledBitmap(small, w, max(1, b.height * w / b.width), true)
        }
        return small
    }

    /** [b] at the plan's reduced size and blurred, with the colors changed by [matrix] before the blur. */
    private fun blurSmall(b: Bitmap, plan: BlurPlan, matrix: FloatArray? = null): Bitmap {
        val scaled = Bitmap.createScaledBitmap(b, max(1, b.width / plan.factor), max(1, b.height / plan.factor), true)
        val small = scaled.copy(Bitmap.Config.ARGB_8888, true)
        if (matrix != null) {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(matrix)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
            }
            Canvas(small).drawBitmap(scaled, 0f, 0f, paint)
        }
        Blur.blurBitmap(small, plan.radius)
        return small
    }

    /** Blurs at a reduced size for speed, then scales back up. The result can be drawn on. */
    private fun blurWhole(b: Bitmap, plan: BlurPlan): Bitmap {
        val small = blurSmall(b, plan)
        val full = Bitmap.createScaledBitmap(small, b.width, b.height, true)
        return if (full.isMutable) full else full.copy(Bitmap.Config.ARGB_8888, true)
    }
}

object ScreenSize {
    /** The phone's full screen in portrait, in pixels. */
    @Suppress("DEPRECATION") // getRealSize works on every Android version and with an application context
    fun get(context: Context): Pair<Int, Int> {
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val p = Point().also { display.getRealSize(it) }
        return min(p.x, p.y) to max(p.x, p.y)
    }
}
