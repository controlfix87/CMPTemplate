package net.controlfix.cmptemplate.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.core.model.AgeAnswer
import net.controlfix.cmptemplate.core.model.VersionGate
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.update.domain.InstallCheck
import net.controlfix.cmptemplate.feature.update.domain.MinVersionRepository

/** What stands between the splash and the app, in this order: a genuine install, the minimum version, the age screen. */
sealed interface GateState {
    /** The cached answers are not read yet (local files only, never the network). */
    data object Loading : GateState
    data object NotGenuine : GateState
    data class UpdateRequired(val current: String, val minimum: String) : GateState
    data class AskAge(val askedAge: Int) : GateState
    data object Open : GateState
}

class GateViewModel(
    private val minVersion: MinVersionRepository,
    private val age: AgeRepository,
    private val install: InstallCheck,
) : ViewModel() {
    val state: StateFlow<GateState> = combine(minVersion.gate, age.answer, install.genuine) { gate, answer, genuine ->
        when {
            !genuine -> GateState.NotGenuine
            gate == null -> GateState.Loading
            gate is VersionGate.Blocked -> GateState.UpdateRequired(gate.current, gate.minVersion)
            answer == null -> GateState.AskAge(age.askedAge())
            else -> GateState.Open
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GateState.Loading)

    init {
        viewModelScope.launch { minVersion.load() }
    }

    /** At start and on every return to the app. A fresh block switches the screen at once. */
    fun onResume() {
        install.refresh()
        viewModelScope.launch {
            minVersion.load()
            minVersion.refreshIfStale()
        }
    }

    fun getGenuine() = install.getGenuine()

    fun onAge(answer: AgeAnswer) {
        viewModelScope.launch { age.save(answer) }
    }
}
