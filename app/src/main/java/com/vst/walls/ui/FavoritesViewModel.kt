package com.vst.walls.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.Favorite
import com.vst.walls.data.FavoritesStore
import com.vst.walls.data.OwnPhotos
import com.vst.walls.data.isOwnPhoto
import com.vst.walls.wallpaper.ScreenSize
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.startingLook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The hearts, and opening the user's own photos. */
class FavoritesViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = FavoritesStore.get(app)
    private val photos = OwnPhotos.get(app)
    private val lock = Mutex() // one change at a time, so cleaning up never meets a photo being saved
    private var lastRemoved: Favorite? = null

    /** The saved look of every favorite, by item id. */
    val looks: StateFlow<Map<String, WallpaperEditState>> = store.favorites
        .map { list -> list.orEmpty().associate { it.item.id to it.edit } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    fun messageShown() { _message.value = null }

    init { change("Could not read your favorites") { store.load() } }

    /** The heart on an artwork: saves it as it first appears, or removes it. */
    fun toggle(item: CatalogItem) = change("Could not change your favorites") {
        if (item.id in looks.value) {
            drop(item.id)
        } else {
            val removed = lastRemoved
            // Tapped by accident? A second tap brings back the look that was saved.
            if (removed?.item?.id == item.id) {
                store.restore(removed)
            } else {
                val (screenW, screenH) = ScreenSize.get(app)
                add(item, startingLook(item, screenW, screenH))
            }
        }
    }

    /** The heart in the editor: saves this look, or removes the favorite if this look is already saved. */
    fun saveLook(item: CatalogItem, look: WallpaperEditState) = change("Could not change your favorites") {
        if (looks.value[item.id] == look) drop(item.id) else add(item, look)
    }

    /** Deletes the copies of own photos that are no longer favorites. Call it only when no picture is open. */
    fun deleteUnusedPhotos() = change(null) {
        val ids = store.load().map { it.item.id }.toSet()
        if (!store.wasDamaged) withContext(Dispatchers.IO) { photos.deleteAllExcept(ids) }
    }

    fun openPhoto(uri: Uri, onReady: (CatalogItem) -> Unit) {
        viewModelScope.launch { onReady(withContext(Dispatchers.IO) { OwnPhotos.describe(app, uri) }) }
    }

    private suspend fun add(item: CatalogItem, look: WallpaperEditState) {
        val kept = if (item.isOwnPhoto) withContext(Dispatchers.IO) { photos.keep(item) } else item
        store.save(kept, look)
    }

    private suspend fun drop(id: String) {
        lastRemoved = store.load().find { it.item.id == id }
        store.remove(id)
    }

    private fun change(problem: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                lock.withLock { block() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (problem != null) _message.value = problem
            }
        }
    }
}
