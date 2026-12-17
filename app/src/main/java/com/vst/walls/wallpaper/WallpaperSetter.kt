package com.vst.walls.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.vst.walls.data.CatalogItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

class WallpaperSetter(private val context: Context) {

    /** Downloads the full image and renders it with the user's edits, as large as the screen. Throws on failure. */
    suspend fun render(item: CatalogItem, edit: WallpaperEditState): Bitmap {
        val (screenW, screenH) = ScreenSize.get(context)
        val scene = loadScene(context, item.image, max(screenW, screenH) * 2, screenW, screenH)
        return withContext(Dispatchers.Default) { Renderer.render(scene, screenW, screenH, edit) }
    }

    /** Renders the picture and sets it as the wallpaper. Throws on failure. */
    suspend fun apply(item: CatalogItem, target: Target, edit: WallpaperEditState) = set(render(item, edit), target)

    /** Sets a finished wallpaper. Throws on failure. */
    suspend fun set(wallpaper: Bitmap, target: Target) {
        val flags = when (target) {
            Target.HOME -> WallpaperManager.FLAG_SYSTEM
            Target.LOCK -> WallpaperManager.FLAG_LOCK
            Target.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }
        withContext(Dispatchers.IO) {
            WallpaperManager.getInstance(context).setBitmap(wallpaper, null, true, flags)
        }
    }

    companion object {
        /** The image with everything needed to draw it, prepared off the main thread. */
        suspend fun loadScene(context: Context, url: String, maxSide: Int, screenW: Int, screenH: Int): SceneAssets {
            val image = loadBitmap(context, url, maxSide)
            return withContext(Dispatchers.Default) { SceneAssets.build(image, screenW, screenH) }
        }

        /** A software bitmap no larger than maxSide on its long side (never upscaled). */
        suspend fun loadBitmap(context: Context, url: String, maxSide: Int): Bitmap {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(maxSide)
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            check(result is SuccessResult) { "Could not download the image" }
            return result.drawable.toBitmap()
        }
    }
}
