package com.vst.walls.wallpaper

import com.vst.walls.data.CatalogItem

/** How every picture first appears: unchanged, filling the screen. */
fun startingLook() = WallpaperEditState(fitMode = FitMode.CROP)

/**
 * Up to 1.1.0, pictures that cropping would make soft started in Gradient fade, and a heart saved that too.
 * True if [look] is exactly that: the app's old choice, not the user's.
 */
fun isOldStartingFade(item: CatalogItem, look: WallpaperEditState, screenW: Int, screenH: Int): Boolean {
    val soft = item.width > 0 && item.height > 0 && CropMath.cropTooSoft(item.width, item.height, screenW, screenH)
    return (item.fit == "blur" || soft) && look == WallpaperEditState(fitMode = FitMode.GRADIENT)
}
