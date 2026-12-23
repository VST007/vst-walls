package com.vst.walls.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.annotation.FontRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.vst.walls.R
import com.vst.walls.data.CatalogItem
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How to lay a picture over a widget so that it fills it: the scale, and where its left and top edges go. */
data class Cover(val scale: Float, val left: Float, val top: Float) {
    companion object {
        /** Keeps the same part of the picture in view as the Today tab does. */
        fun of(pictureW: Int, pictureH: Int, w: Int, h: Int, focusX: Float, focusY: Float): Cover {
            val scale = max(w / pictureW.toFloat(), h / pictureH.toFloat())
            return Cover(scale, (w - pictureW * scale) * focusX, (h - pictureH * scale) * focusY)
        }
    }
}

/** Draws the parts of the widget. The words are a picture too, because Android ignores an app's own fonts in a widget. */
object WidgetPainter {
    /** Below this height, in dp, there is only room for the title. */
    private const val ROOM_FOR_ARTIST = 100
    private const val MARGIN = 16

    /** Android refuses widgets with very large pictures. */
    private const val MAX_PIXELS = 1_500_000f

    /** @param width in dp, like [height]. */
    fun picture(context: Context, picture: WidgetPicture, width: Int, height: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val shrink = min(1f, sqrt(MAX_PIXELS / (width * density * height * density)))
        val w = (width * density * shrink).roundToInt().coerceAtLeast(1)
        val h = (height * density * shrink).roundToInt().coerceAtLeast(1)
        val cover = Cover.of(picture.bitmap.width, picture.bitmap.height, w, h, picture.item.focusX, picture.item.focusY)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        paint.shader = BitmapShader(picture.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(cover.scale, cover.scale)
                postTranslate(cover.left, cover.top)
            })
        }
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // From Android 12 on, the system rounds the corners of the whole widget.
        val radius = if (Build.VERSION.SDK_INT >= 31) 0f else context.resources.getDimension(R.dimen.widget_radius) * shrink
        Canvas(result).drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, paint)
        return result
    }

    /** The title in Space Grotesk, and under it the artist and year if there is room. */
    fun text(context: Context, item: CatalogItem, width: Int, height: Int): Bitmap {
        val metrics = context.resources.displayMetrics
        val w = ((width - 2 * MARGIN) * metrics.density).roundToInt().coerceAtLeast(1)
        fun paint(@FontRes font: Int, weight: Int, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, font)
            fontVariationSettings = "'wght' $weight"
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, metrics)
            this.color = color
        }
        fun lines(text: String, paint: TextPaint, max: Int) = StaticLayout.Builder.obtain(text, 0, text.length, paint, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
            .setMaxLines(max).setEllipsize(TextUtils.TruncateAt.END).build()

        val room = showsArtist(height)
        val title = lines(item.title, paint(R.font.space_grotesk, 600, 17f, Paper.toArgb()), if (room) 2 else 1)
        val byline = byline(item).takeIf { room && it.isNotEmpty() }
            ?.let { lines(it, paint(R.font.inter, 400, 13f, Muted.toArgb()), 1) }
        val gap = if (byline == null) 0 else (3 * metrics.density).roundToInt()
        val result = Bitmap.createBitmap(w, (title.height + gap + (byline?.height ?: 0)).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        result.density = metrics.densityDpi
        val canvas = Canvas(result)
        title.draw(canvas)
        canvas.translate(0f, (title.height + gap).toFloat())
        byline?.draw(canvas)
        return result
    }

    fun showsArtist(height: Int): Boolean = height >= ROOM_FOR_ARTIST

    fun byline(item: CatalogItem): String = listOf(item.creator, item.year).filter { it.isNotBlank() }.joinToString(", ")

    /** For people who have their screen read to them. */
    fun description(item: CatalogItem): String =
        "Today: " + listOf(item.title, byline(item)).filter { it.isNotBlank() }.joinToString(", ")
}
