package com.vst.walls.data

import android.content.Context
import com.vst.walls.wallpaper.ScreenSize
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.isOldStartingFade
import com.vst.walls.wallpaper.startingLook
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

/** A saved picture with its look. Holds the whole catalog entry, so it survives the picture leaving the catalog. */
@Serializable
data class Favorite(
    val item: CatalogItem,
    val edit: WallpaperEditState,
    /** When it was added, in milliseconds since 1970. Changing the look keeps the date. */
    val addedAt: Long,
)

/** Version 1 (up to 1.1.0) can hold looks that the app chose by itself, see isOldStartingFade. */
@Serializable
private data class FavoritesFile(val version: Int = 2, val favorites: List<Favorite> = emptyList())

/**
 * The user's favorites, newest first, in one JSON file.
 * @param isOldDefault true for a look in an old file that nobody chose; it becomes today's starting look.
 */
class FavoritesStore(
    private val file: File,
    private val isOldDefault: (Favorite) -> Boolean = { false },
) {
    private val lock = Mutex()
    private val damaged = File(file.path + ".damaged")

    private val _favorites = MutableStateFlow<List<Favorite>?>(null)

    /** Null until load() has read the file. */
    val favorites: StateFlow<List<Favorite>?> = _favorites

    /** True if the file once couldn't be read. Its photos are then kept, in case it can be repaired. */
    val wasDamaged: Boolean get() = damaged.exists()

    suspend fun load(): List<Favorite> = lock.withLock { loaded() }

    /** Adds the picture, or changes the look of one that is already saved. */
    suspend fun save(item: CatalogItem, edit: WallpaperEditState, now: Long = System.currentTimeMillis()) = change { list ->
        val old = list.find { it.item.id == item.id }
        if (old == null) list + Favorite(item, edit, now)
        else list.map { if (it === old) old.copy(edit = edit) else it }
    }

    /** Puts back a removed favorite, with its old look and place. */
    suspend fun restore(favorite: Favorite) = change { list ->
        list.filter { it.item.id != favorite.item.id } + favorite
    }

    suspend fun remove(id: String) = change { list -> list.filter { it.item.id != id } }

    private suspend fun change(edit: (List<Favorite>) -> List<Favorite>) = lock.withLock {
        val next = edit(loaded()).sortedByDescending { it.addedAt }
        withContext(Dispatchers.IO) { write(next) }
        _favorites.value = next
    }

    private suspend fun loaded(): List<Favorite> =
        _favorites.value ?: withContext(Dispatchers.IO) { read() }.also { _favorites.value = it }

    private fun read(): List<Favorite> {
        if (!file.exists()) return emptyList()
        val saved = try {
            json.decodeFromString(FavoritesFile.serializer(), file.readText()).let { old ->
                if (old.version > 1) old.favorites
                else old.favorites.map { if (isOldDefault(it)) it.copy(edit = startingLook()) else it }
            }
        } catch (e: IllegalArgumentException) { // also covers SerializationException
            // Keep the unreadable file: the next save would otherwise overwrite it.
            file.renameTo(damaged)
            return emptyList()
        }
        // Own photos are not part of Android's backup, so after a restore their files are gone.
        return saved.filter { !it.item.isOwnPhoto || OwnPhotos.fileOf(it.item)?.exists() == true }
    }

    /** Writes next to the real file and then swaps, so a crash never leaves half a file. */
    private fun write(list: List<Favorite>) {
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.outputStream().use {
            it.write(json.encodeToString(FavoritesFile.serializer(), FavoritesFile(favorites = list)).toByteArray())
            it.fd.sync()
        }
        if (!temp.renameTo(file)) throw IOException("Could not save the favorites")
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true // an unknown filter or fit becomes the default
            encodeDefaults = true
        }

        @Volatile private var instance: FavoritesStore? = null

        /** One store for the screens and the background worker. */
        fun get(context: Context): FavoritesStore = instance ?: synchronized(this) {
            instance ?: FavoritesStore(File(context.applicationContext.filesDir, "favorites.json")) {
                val (screenW, screenH) = ScreenSize.get(context.applicationContext)
                isOldStartingFade(it.item, it.edit, screenW, screenH)
            }.also { instance = it }
        }
    }
}
