package com.vst.walls.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vst.walls.update.UpdateCheck
import com.vst.walls.update.UpdateState
import com.vst.walls.update.Updater
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val updater = Updater.get(app)
    val state: StateFlow<UpdateState> = updater.state

    init { viewModelScope.launch { updater.check() } }

    /** For the button in the About sheet. */
    suspend fun checkNow(): UpdateCheck = updater.check(again = true)

    fun update() { viewModelScope.launch { updater.update() } }
}
