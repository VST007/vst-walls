package com.vst.walls.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import java.util.Random
import kotlin.math.min
import kotlin.math.roundToInt

/** The looks of the Style tab. Each has a GPU shader (Android 13+) and a simpler version for every phone. */
object Filters {
    /** OLED Noir: everything up to this brightness becomes pure black. */
    const val NOIR_BLACK = 0.08f

    /** Duotone: midnight blue shadows, warm paper highlights. Red, green, blue from 0 to 1. */
    val DUOTONE_DARK = floatArrayOf(0.06f, 0.08f, 0.22f)
    val DUOTONE_LIGHT = floatArrayOf(1f, 0.91f, 0.74f)

    private const val LUMA = "half3(${Tone.RED}, ${Tone.GREEN}, ${Tone.BLUE})"

    const val NOIR_SHADER = """
        uniform shader content;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            half x = saturate((dot(c.rgb, $LUMA) - $NOIR_BLACK) / (1.0 - $NOIR_BLACK));
            return half4(half3(mix(x, x * x * (3.0 - 2.0 * x), 0.5)), c.a);
        }
    """

    const val DUOTONE_SHADER = """
        uniform shader content;
        uniform float3 dark;
        uniform float3 light;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            half x = saturate(dot(c.rgb, $LUMA));
            return half4(half3(mix(dark, light, float(mix(x, x * x * (3.0 - 2.0 * x), 0.4)))), c.a);
        }
    """

    /** The "overlay" blend: strongest in the mid-tones, and pure black stays pure black. Same as Renderer.drawGrain(). */
    const val GRAIN_SHADER = """
        uniform shader content;
        uniform shader grain;
        uniform float strength;
        half4 main(float2 p) {
            half4 c = content.eval(p);
            half3 g = half3(grain.eval(p).r);
            half3 low = 2.0 * c.rgb * g;
            half3 high = 1.0 - 2.0 * (1.0 - c.rgb) * (1.0 - g);
            return half4(mix(c.rgb, mix(low, high, step(half3(0.5), c.rgb)), half(strength)), c.a);
        }
    """

    /** The straight-line version of a filter's colors, 0..255 like Tone.matrix(). Null if it changes no colors. */
    fun colorMatrix(filter: WallpaperFilter): FloatArray? = when (filter) {
        WallpaperFilter.ORIGINAL, WallpaperFilter.FILM_GRAIN -> null
        WallpaperFilter.OLED_NOIR -> greyTo(floatArrayOf(-0.15f, -0.15f, -0.15f), floatArrayOf(1.1f, 1.1f, 1.1f))
        WallpaperFilter.DUOTONE -> greyTo(DUOTONE_DARK, DUOTONE_LIGHT)
    }

    /** Black becomes [dark], white becomes [light], and every brightness in between lies on a line. */
    private fun greyTo(dark: FloatArray, light: FloatArray) = FloatArray(20) { i ->
        val row = i / 5
        when {
            row == 3 -> if (i == 18) 1f else 0f
            i % 5 == 4 -> dark[row] * 255
            i % 5 == 3 -> 0f
            else -> (light[row] - dark[row]) * floatArrayOf(Tone.RED, Tone.GREEN, Tone.BLUE)[i % 5]
        }
    }
}

/** One fixed tile of film grain, sized relative to the output width so a preview and a wallpaper match. */
object Grain {
    private const val TILE = 512
    private const val CELLS_PER_WIDTH = 540f
    private const val AMOUNT = 0.075 // standard deviation, 0..1

    private val tile: Bitmap by lazy {
        val random = Random(7) // fixed seed: the same grain every time
        val px = IntArray(TILE * TILE) {
            val v = ((0.5 + AMOUNT * random.nextGaussian()) * 255).roundToInt().coerceIn(0, 255)
            Color.rgb(v, v, v)
        }
        Bitmap.createBitmap(px, TILE, TILE, Bitmap.Config.ARGB_8888)
    }

    fun shader(outW: Int) = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
        val cell = outW / CELLS_PER_WIDTH
        setLocalMatrix(Matrix().apply { setScale(cell, cell) })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) filterMode = BitmapShader.FILTER_MODE_LINEAR
    }

    /** A small preview can't show grain finer than its pixels. Weaker grain is what the shrunk wallpaper would show. */
    fun strength(outW: Int): Float = min(1f, outW / CELLS_PER_WIDTH)
}

/** The GPU filters. Keep one per screen, so the shaders are compiled once. Not safe to share between threads. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class FilterShaders {
    private val noir by lazy { RuntimeShader(Filters.NOIR_SHADER) }
    private val duotone by lazy {
        RuntimeShader(Filters.DUOTONE_SHADER).apply {
            setFloatUniform("dark", Filters.DUOTONE_DARK)
            setFloatUniform("light", Filters.DUOTONE_LIGHT)
        }
    }
    private val grain by lazy { RuntimeShader(Filters.GRAIN_SHADER) }
    private var grainWidth = 0

    fun effect(filter: WallpaperFilter, outW: Int): RenderEffect? = when (filter) {
        WallpaperFilter.ORIGINAL -> null
        WallpaperFilter.OLED_NOIR -> noir
        WallpaperFilter.DUOTONE -> duotone
        WallpaperFilter.FILM_GRAIN -> grain.also {
            if (grainWidth != outW) {
                it.setInputShader("grain", Grain.shader(outW))
                it.setFloatUniform("strength", Grain.strength(outW))
                grainWidth = outW
            }
        }
    }?.let { RenderEffect.createRuntimeShaderEffect(it, "content") }
}

/** Steps 3 and 4 of the render order for the live preview: blur, then the filter. */
@RequiresApi(Build.VERSION_CODES.S)
class PreviewEffects {
    private val shaders = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) FilterShaders() else null

    fun create(e: WallpaperEditState, screenW: Int, previewW: Float): RenderEffect? {
        val radius = WallpaperTransform.previewBlurRadius(e.blur, screenW, previewW)
        val blur = if (radius > 0f) RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP) else null
        val filter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            shaders?.effect(e.selectedFilter, previewW.toInt())
        } else {
            Filters.colorMatrix(e.selectedFilter)
                ?.let { RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(it)) }
        }
        return if (blur != null && filter != null) RenderEffect.createChainEffect(filter, blur) else filter ?: blur
    }
}
