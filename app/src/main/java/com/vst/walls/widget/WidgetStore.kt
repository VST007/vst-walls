package com.vst.walls.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.vst.walls.data.CatalogItem
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

class WidgetPicture(val item: CatalogItem, val bitmap: Bitmap)

/** The widget's last picture, so it can be drawn again without internet, for example after a restart. Never backed up. */
class WidgetStore(context: Context) {
    private val dir = File(context.noBackupFilesDir, "widget")
    private val entry = File(dir, "today.json")
    private val image = File(dir, "today.jpg")

    fun load(): WidgetPicture? = runCatching {
        val item = json.decodeFromString(CatalogItem.serializer(), entry.readText())
        BitmapFactory.decodeFile(image.path)?.let { WidgetPicture(item, it) }
    }.getOrNull()

    /** The entry goes first and comes back last, so a crash halfway never puts a title under the wrong picture. */
    fun save(picture: WidgetPicture) {
        dir.mkdirs()
        entry.delete()
        image.outputStream().use {
            if (!picture.bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) throw IOException("Could not save the widget's picture")
        }
        val temp = File(dir, "today.tmp")
        temp.writeText(json.encodeToString(CatalogItem.serializer(), picture.item))
        if (!temp.renameTo(entry)) throw IOException("Could not save the widget's picture")
    }

    fun clear() {
        dir.deleteRecursively()
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
