package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.HiddenStore
import com.vst.walls.widget.TodayWidget
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** "Not for me", and bringing pictures back. */
class HiddenViewModel(app: Application) : AndroidViewModel(app) {
    private val store = HiddenStore.get(app)

    /** Newest first. */
    val pictures: StateFlow<List<CatalogItem>> = store.pictures
        .map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch { runCatching { store.load() } }
        // Now, and whenever a picture is hidden or brought back: the widget shows the same picture as Today.
        viewModelScope.launch { store.pictures.filterNotNull().collect { runCatching { TodayWidget.refresh(app) } } }
    }

    /** True once it's saved. */
    suspend fun hide(item: CatalogItem): Boolean = runCatching { store.hide(item) }.isSuccess

    fun bringBack(id: String) {
        viewModelScope.launch { runCatching { store.bringBack(id) } }
    }
}
