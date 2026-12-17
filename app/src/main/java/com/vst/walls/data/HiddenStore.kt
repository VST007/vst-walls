package com.vst.walls.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

@Serializable
private data class HiddenFile(val version: Int = 1, val pictures: List<CatalogItem> = emptyList())

/**
 * The pictures marked "Not for me", newest first, in one JSON file. They never come up by themselves (Today and
 * auto-rotation), but stay in Explore. Holds whole catalog entries, so the list can show them without the catalog.
 */
class HiddenStore(private val file: File) {
    private val lock = Mutex()

    private val _pictures = MutableStateFlow<List<CatalogItem>?>(null)

    /** Null until load() has read the file. */
    val pictures: StateFlow<List<CatalogItem>?> = _pictures

    suspend fun load(): List<CatalogItem> = lock.withLock { loaded() }

    suspend fun hide(item: CatalogItem) = change { list -> listOf(item) + list.filter { it.id != item.id } }

    suspend fun bringBack(id: String) = change { list -> list.filter { it.id != id } }

    private suspend fun change(edit: (List<CatalogItem>) -> List<CatalogItem>) = lock.withLock {
        val next = edit(loaded())
        withContext(Dispatchers.IO) { write(next) }
        _pictures.value = next
    }

    private suspend fun loaded(): List<CatalogItem> =
        _pictures.value ?: withContext(Dispatchers.IO) { read() }.also { _pictures.value = it }

    private fun read(): List<CatalogItem> = when {
        !file.exists() -> emptyList()
        else -> try {
            json.decodeFromString(HiddenFile.serializer(), file.readText()).pictures
        } catch (e: IllegalArgumentException) { // also covers SerializationException
            emptyList() // the pictures can simply be hidden again
        }
    }

    /** Writes next to the real file and then swaps, so a crash never leaves half a file. */
    private fun write(list: List<CatalogItem>) {
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.outputStream().use {
            it.write(json.encodeToString(HiddenFile.serializer(), HiddenFile(pictures = list)).toByteArray())
            it.fd.sync()
        }
        if (!temp.renameTo(file)) throw IOException("Could not save the hidden pictures")
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile private var instance: HiddenStore? = null

        /** One store for the screens and the background worker. */
        fun get(context: Context): HiddenStore = instance ?: synchronized(this) {
            instance ?: HiddenStore(File(context.applicationContext.filesDir, "hidden.json")).also { instance = it }
        }
    }
}
