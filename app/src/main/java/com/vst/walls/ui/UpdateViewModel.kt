package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.update.UpdateState
import com.vst.walls.update.Updater
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val updater = Updater.get(app)
    val state: StateFlow<UpdateState> = updater.state

    init { viewModelScope.launch { updater.check() } }

    fun update() { viewModelScope.launch { updater.update() } }
}
