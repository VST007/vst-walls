package com.vst.walls.wallpaper

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi

/** Puts a finished wallpaper into the phone's gallery. From Android 10 on this needs no permission; older phones don't get the button. */
object GallerySaver {
    val available: Boolean get() = Build.VERSION.SDK_INT >= 29

    @RequiresApi(29)
    fun save(context: Context, picture: Bitmap, title: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName(title))
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/VST Walls")
            put(MediaStore.Images.Media.IS_PENDING, 1) // the gallery sees only whole pictures
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)) { "No access to the gallery" }
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { check(picture.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    /** "Café & Night: #2" -> "Café Night 2.jpg". If the name is taken, Android adds a number. */
    internal fun fileName(title: String): String =
        title.replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim().take(60).trim().ifEmpty { "VST Walls" } + ".jpg"
}
