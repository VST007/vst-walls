package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.CatalogRepository
import com.vst.walls.data.DailyPick
import com.vst.walls.data.HiddenStore
import com.vst.walls.data.LicenseInfo
import com.vst.walls.widget.TodayWidget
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
        val storyLicense: LicenseInfo? = null,
    ) : TodayState
}

class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CatalogRepository.get(app)
    private val hidden = HiddenStore.get(app)

    private val _state = MutableStateFlow<TodayState>(TodayState.Loading)
    val state: StateFlow<TodayState> = _state

    init {
        // Again whenever a picture is hidden or brought back.
        viewModelScope.launch {
            runCatching { hidden.load() }
            hidden.pictures.collect { if (it != null) refresh() }
        }
    }

    fun load() {
        _state.value = TodayState.Loading
        viewModelScope.launch { refresh() }
    }

    /** The app can stay open past midnight. Then the next look at it shows the new day's picture, as the widget already does. */
    fun checkDay() {
        val shown = (_state.value as? TodayState.Ready)?.date ?: return
        if (shown == LocalDate.now()) return
        viewModelScope.launch {
            refresh()
            runCatching { TodayWidget.refresh(getApplication<Application>()) }
        }
    }

    private suspend fun refresh() {
        _state.value = runCatching {
            val data = repo.load()
            val today = LocalDate.now()
            val item = DailyPick.today(today, data.catalog, data.daily, hidden.load().mapTo(HashSet()) { it.id })
            when {
                item != null -> TodayState.Ready(today, item, data.catalog.licenses[item.license], data.catalog.licenses[item.storyLicense])
                data.catalog.items.isEmpty() ->
                    TodayState.Empty("The catalog is empty. Build the app with the GitHub Actions workflow so it can bundle one.")
                else -> TodayState.Empty("No pictures left for today. Bring some back with the clock icon in Explore.")
            }
        }.getOrElse { TodayState.Empty("Could not load the catalog: ${it.message}") }
    }
}
