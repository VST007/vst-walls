package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.ExploreFilter
import com.vst.walls.data.ExploreQuery
import com.vst.walls.data.FavoritesStore
import com.vst.walls.data.LicenseInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface ExploreState {
    data object Loading : ExploreState
    data class Empty(val message: String) : ExploreState
    data class Ready(
        val query: ExploreQuery,
        val results: List<CatalogItem>,
        val collections: List<String>,
        val colors: List<String>,
        val moods: List<String>,
        val licenses: Map<String, LicenseInfo>,
    ) : ExploreState
}

class ExploreViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CatalogRepository.get(app)
    private var filter: ExploreFilter? = null
    private var favoriteItems: List<CatalogItem> = emptyList()

    /** Tiles that already had their entrance. Kept here, so coming back from a picture doesn't replay them. */
    val seenTiles = HashSet<String>()
    private var favorites = ExploreFilter(emptyList())
    private var catalogItems: Map<String, CatalogItem> = emptyMap()

    private val _state = MutableStateFlow<ExploreState>(ExploreState.Loading)
    val state: StateFlow<ExploreState> = _state

    init {
        load()
        viewModelScope.launch {
            FavoritesStore.get(app).favorites.collect { list ->
                favoriteItems = list.orEmpty().map { it.item }
                refreshFavorites()
                val query = (_state.value as? ExploreState.Ready)?.query
                if (query?.collection == ExploreQuery.FAVORITES) search(query)
            }
        }
    }

    /** A favorite keeps its entry from the day it was saved. The catalog's own entry may know more by now, such as its story. */
    private fun refreshFavorites() {
        favorites = ExploreFilter(favoriteItems.map { catalogItems[it.id] ?: it })
    }

    fun load() {
        _state.value = ExploreState.Loading
        viewModelScope.launch {
            _state.value = runCatching {
                val data = repo.load()
                val catalog = data.catalog
                val nature = data.nature.items
                if (catalog.items.isEmpty()) {
                    ExploreState.Empty("The catalog is empty.")
                } else {
                    val f = ExploreFilter(catalog.items, nature = nature).also { filter = it }
                    catalogItems = (catalog.items + nature).associateBy { it.id }
                    refreshFavorites()
                    val query = ExploreQuery()
                    val chips = listOfNotNull(
                        ExploreQuery.FAVORITES, ExploreQuery.NEW.takeIf { f.hasNew }, ExploreQuery.NATURE.takeIf { f.hasNature },
                    ) + f.collections
                    ExploreState.Ready(query, f.apply(query), chips, f.colors, f.moods, catalog.licenses + data.nature.licenses)
                }
            }.getOrElse { ExploreState.Empty("Could not load the catalog: ${it.message}") }
        }
    }

    /** Filtering the whole catalog takes a few milliseconds at most, so it runs directly on each keystroke. */
    fun search(query: ExploreQuery) {
        val ready = _state.value as? ExploreState.Ready ?: return
        val results = if (query.collection == ExploreQuery.FAVORITES) {
            favorites.apply(query.copy(collection = null))
        } else {
            (filter ?: return).apply(query)
        }
        _state.value = ready.copy(query = query, results = results)
    }
}
