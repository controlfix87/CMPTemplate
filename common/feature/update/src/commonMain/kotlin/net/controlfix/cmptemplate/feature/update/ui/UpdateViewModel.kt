package net.controlfix.cmptemplate.feature.update.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.model.UpdateState
import net.controlfix.cmptemplate.feature.update.domain.AppUpdater

data class UpdateUiState(val supported: Boolean = false, val update: UpdateState = UpdateState.Idle, val autoCheck: Boolean = true)

class UpdateViewModel(private val updater: AppUpdater, private val preferences: UserPreferencesRepository) : ViewModel() {
    val state: StateFlow<UpdateUiState> = combine(updater.state, preferences.settings) { update, settings ->
        UpdateUiState(updater.supported, update, settings.autoCheckUpdates)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UpdateUiState(updater.supported))

    private var checked = false

    /** Once per start the automatic check (if the user left it on); on every return, what is already under way. */
    fun onResume() {
        updater.resume()
        if (checked) return
        checked = true
        viewModelScope.launch { if (preferences.settings.first().autoCheckUpdates) updater.check(automatic = true) }
    }

    fun setAutoCheck(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoCheckUpdates(enabled) }
    }

    fun check() = updater.check()
    fun update() = updater.update()
    fun restart() = updater.restart()
    fun openStore() = updater.openStore()
}
