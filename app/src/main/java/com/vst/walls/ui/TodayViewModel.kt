package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.DailyPick
import com.vst.walls.data.LicenseInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface TodayState {
    data object Loading : TodayState
    data class Empty(val message: String) : TodayState
    data class Ready(
        val date: LocalDate,
        val item: CatalogItem,
        val license: LicenseInfo?,
    ) : TodayState
}

class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CatalogRepository.get(app)

    private val _state = MutableStateFlow<TodayState>(TodayState.Loading)
    val state: StateFlow<TodayState> = _state

    init { load() }

    fun load() {
        _state.value = TodayState.Loading
        viewModelScope.launch {
            _state.value = runCatching {
                val data = repo.load()
                val today = LocalDate.now()
                val item = DailyPick.today(today, data.catalog, data.daily)
                if (item == null) {
                    TodayState.Empty("The catalog is empty. Build the app with the GitHub Actions workflow so it can bundle one.")
                } else {
                    TodayState.Ready(today, item, data.catalog.licenses[item.license])
                }
            }.getOrElse { TodayState.Empty("Could not load the catalog: ${it.message}") }
        }
    }
}
