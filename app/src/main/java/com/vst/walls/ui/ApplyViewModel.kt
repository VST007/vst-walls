package com.vst.walls.ui

import android.app.Application
import android.content.Intent
import androidx.annotation.RequiresApi
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogItem
import com.vst.walls.wallpaper.GallerySaver
import com.vst.walls.wallpaper.PictureSharer
import com.vst.walls.wallpaper.Target
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperSetter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sets wallpapers for every screen, one at a time, and reports how it went. */
class ApplyViewModel(app: Application) : AndroidViewModel(app) {
    private val setter = WallpaperSetter(app)

    private val _applying = MutableStateFlow(false)
    val applying: StateFlow<Boolean> = _applying

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun apply(item: CatalogItem, target: Target, edit: WallpaperEditState) {
        if (_applying.value) return
        _applying.value = true
        viewModelScope.launch {
            val result = runCatching { setter.apply(item, target, edit) }
            _applying.value = false
            _message.value = result.fold(
                onSuccess = {
                    when (target) {
                        Target.HOME -> "Set on the home screen"
                        Target.LOCK -> "Set on the lock screen"
                        Target.BOTH -> "Set on home and lock screens"
                    }
                },
                onFailure = { "Couldn't set the wallpaper: ${it.message}" },
            )
        }
    }

    /** One picture on the lock screen and one on the home screen. Both are ready before the first is set. */
    fun applyPair(lock: PlacedPicture, home: PlacedPicture) {
        if (_applying.value) return
        _applying.value = true
        viewModelScope.launch {
            var lockIsSet = false
            val result = runCatching {
                val lockWallpaper = setter.render(lock.item, lock.edit)
                val homeWallpaper = setter.render(home.item, home.edit)
                setter.set(lockWallpaper, Target.LOCK)
                lockIsSet = true
                setter.set(homeWallpaper, Target.HOME)
            }
            _applying.value = false
            _message.value = result.fold(
                onSuccess = { "The pair is on your lock and home screens" },
                onFailure = {
                    if (lockIsSet) "The lock screen is set, but the home screen didn't work: ${it.message}"
                    else "Couldn't set the pair: ${it.message}"
                },
            )
        }
    }

    /** Saves exactly what would be set as the wallpaper. */
    @RequiresApi(29)
    fun save(item: CatalogItem, edit: WallpaperEditState) {
        if (_applying.value) return
        _applying.value = true
        viewModelScope.launch {
            val result = runCatching {
                val picture = setter.render(item, edit)
                withContext(Dispatchers.IO) { GallerySaver.save(getApplication(), picture, item.title) }
            }
            _applying.value = false
            _message.value = if (result.isSuccess) "Saved to your gallery" else "Couldn't save the picture: ${result.exceptionOrNull()?.message}"
        }
    }

    /** Gets the picture ready, then hands it over for Android's share menu. */
    fun share(item: CatalogItem, onReady: (Intent) -> Unit) {
        if (_applying.value) return
        _applying.value = true
        viewModelScope.launch {
            val result = runCatching { PictureSharer.prepare(getApplication(), item) }
            _applying.value = false
            result.onSuccess(onReady).onFailure { _message.value = "Couldn't share the picture: ${it.message}" }
        }
    }

    fun messageShown() { _message.value = null }
}
