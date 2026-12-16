package com.vst.walls.wallpaper

import com.vst.walls.data.CatalogItem

/** How a picture first appears: unchanged, cropped to the screen, or whole if cropping would make it too soft. */
fun startingLook(item: CatalogItem, screenW: Int, screenH: Int): WallpaperEditState {
    val soft = item.width > 0 && item.height > 0 && CropMath.cropTooSoft(item.width, item.height, screenW, screenH)
    return WallpaperEditState(fitMode = if (item.fit == "blur" || soft) FitMode.GRADIENT else FitMode.CROP)
}
