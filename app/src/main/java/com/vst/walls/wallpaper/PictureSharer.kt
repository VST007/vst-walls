package com.vst.walls.wallpaper

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.vst.walls.data.AppLinks
import com.vst.walls.data.CatalogItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Prepares a picture for Android's share menu: the whole picture, without edits, and a few words about it. */
object PictureSharer {
    private const val MAX_SIDE = 3000
    private const val KEEP_MILLIS = 24 * 60 * 60 * 1000L

    /** Throws if the picture can't be downloaded or written. */
    suspend fun prepare(context: Context, item: CatalogItem): Intent {
        val folder = File(context.cacheDir, "shared")
        val file = File(folder, "${item.id}/${GallerySaver.fileName(item.title)}")
        val ready = withContext(Dispatchers.IO) {
            // Not right after sharing: the other app may still be reading the last one.
            folder.listFiles()?.filter { it != file.parentFile && it.lastModified() < System.currentTimeMillis() - KEEP_MILLIS }
                ?.forEach { it.deleteRecursively() }
            file.exists()
        }
        if (!ready) {
            val picture = WallpaperSetter.loadBitmap(context, item.image, MAX_SIDE)
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                val unfinished = File(folder, "${item.id}/unfinished")
                unfinished.outputStream().use { check(picture.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
                check(unfinished.renameTo(file)) { "No space to prepare the picture" }
            }
        }
        return intent(item, FileProvider.getUriForFile(context, "${context.packageName}.shared", file))
    }

    private fun intent(item: CatalogItem, picture: Uri) = Intent(Intent.ACTION_SEND)
        .setType("image/jpeg")
        .putExtra(Intent.EXTRA_STREAM, picture)
        .putExtra(Intent.EXTRA_TEXT, text(item))
        .putExtra(Intent.EXTRA_SUBJECT, item.title)
        .putExtra(Intent.EXTRA_TITLE, item.title)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = ClipData.newRawUri(item.title, picture) } // for the small picture in the share menu

    internal fun text(item: CatalogItem): String {
        val maker = listOf(item.creator, item.year).filter { it.isNotBlank() }.joinToString(", ")
        val about = listOf(item.title, maker, item.source).filter { it.isNotBlank() }.joinToString("\n")
        return "$about\n\nShared from VST Walls\n${AppLinks.RELEASES}"
    }
}
