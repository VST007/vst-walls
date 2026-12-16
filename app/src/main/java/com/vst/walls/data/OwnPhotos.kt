package com.vst.walls.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.util.UUID

private const val OWN_PHOTO_ID = "own-"

/** A picture from the user's phone: it has no museum, license or credit. */
val CatalogItem.isOwnPhoto: Boolean get() = id.startsWith(OWN_PHOTO_ID)

/**
 * The user's own photos. Android lets the app read a picked photo only for a while, so a photo
 * that becomes a favorite is copied here. The copies never leave the phone.
 */
class OwnPhotos(private val dir: File, private val open: (String) -> InputStream?) {

    /** Returns the item pointing to its copy in this folder, making the copy if needed. */
    fun keep(item: CatalogItem): CatalogItem {
        val copy = File(dir, item.id)
        if (!copy.exists()) {
            dir.mkdirs()
            val temp = File(dir, item.id + ".tmp")
            val input = open(item.image) ?: throw IOException("Could not read the photo")
            input.use { from -> temp.outputStream().use { from.copyTo(it) } }
            if (!temp.renameTo(copy)) throw IOException("Could not save the photo")
        }
        val address = copy.toURI().toString()
        return item.copy(image = address, thumb = address)
    }

    /** Deletes every copy that doesn't belong to one of these items. */
    fun deleteAllExcept(ids: Set<String>) {
        dir.listFiles()?.forEach { if (it.name !in ids) it.delete() }
    }

    companion object {
        fun get(context: Context): OwnPhotos {
            val app = context.applicationContext
            return OwnPhotos(File(app.filesDir, "photos")) { app.contentResolver.openInputStream(Uri.parse(it)) }
        }

        fun item(address: String, width: Int, height: Int) = CatalogItem(
            id = OWN_PHOTO_ID + UUID.randomUUID(),
            title = "Your photo",
            source = "", sourceUrl = "", license = "", credit = "",
            image = address, thumb = address,
            width = width, height = height,
            aspect = if (width > 0 && height > 0) width.toFloat() / height else 0f,
        )

        /** The item for a photo that was just picked. Reads only its size. */
        fun describe(context: Context, uri: Uri): CatalogItem {
            val (width, height) = runCatching { uprightSize(context, uri) }.getOrDefault(0 to 0)
            return item(uri.toString(), width, height)
        }

        /** The copy that a saved own photo points to. */
        fun fileOf(item: CatalogItem): File? = runCatching { File(URI(item.image)) }.getOrNull()

        private fun uprightSize(context: Context, uri: Uri): Pair<Int, Int> {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val width = bounds.outWidth.coerceAtLeast(0)
            val height = bounds.outHeight.coerceAtLeast(0)
            // Phones often store portrait photos lying on their side, with a note to turn them.
            val orientation = runCatching {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
            val onItsSide = orientation in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270
            return if (onItsSide) height to width else width to height
        }
    }
}
