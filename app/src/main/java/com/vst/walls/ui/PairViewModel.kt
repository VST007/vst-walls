package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.MatchingPairs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Knows which pictures belong together. Null until the catalog is loaded; without it there is just no pair to choose. */
class PairViewModel(app: Application) : AndroidViewModel(app) {
    private val _pairs = MutableStateFlow<MatchingPairs?>(null)
    val pairs: StateFlow<MatchingPairs?> = _pairs

    init {
        viewModelScope.launch {
            runCatching {
                val items = CatalogRepository.get(app).load().catalog.items
                _pairs.value = withContext(Dispatchers.Default) { MatchingPairs(items) }
            }
        }
    }
}
