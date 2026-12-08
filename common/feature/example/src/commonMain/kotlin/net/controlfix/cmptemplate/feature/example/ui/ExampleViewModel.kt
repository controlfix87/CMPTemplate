package net.controlfix.cmptemplate.feature.example.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import net.controlfix.cmptemplate.core.common.DataError
import net.controlfix.cmptemplate.core.common.onFailure
import net.controlfix.cmptemplate.feature.example.domain.ExampleRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ExampleViewModel(
    private val repository: ExampleRepository,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val isLoading = MutableStateFlow(true)
    private val error = MutableStateFlow<DataError.Remote?>(null)
    private val query = savedStateHandle.getStateFlow("query", "")
    private val selected = savedStateHandle.getStateFlow<String?>("selected", null)
    private var initialLoadStarted = false
    private var refreshJob: Job? = null

    val state = combine(repository.observeItems(), isLoading, error, query, selected) { items, loading, err, filter, sel ->
        ExampleState(items.filter { it.title.contains(filter, ignoreCase = true) }, loading, err, filter, sel)
    }.onStart {
        if (!initialLoadStarted) {
            initialLoadStarted = true
            refresh()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExampleState(query = query.value, selectedId = selected.value))

    fun onAction(action: ExampleAction) {
        when (action) {
            ExampleAction.Retry -> refresh()
            is ExampleAction.QueryChanged -> savedStateHandle["query"] = action.query
            is ExampleAction.Select -> savedStateHandle["selected"] = action.id
        }
    }

    private fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            isLoading.value = true
            error.value = null
            try {
                repository.refresh().onFailure { error.value = it }
            } finally {
                isLoading.value = false
            }
        }
    }
}
