package net.controlfix.cmptemplate.feature.example.data

import net.controlfix.cmptemplate.core.common.AppResult
import net.controlfix.cmptemplate.core.common.DataError
import net.controlfix.cmptemplate.core.common.EmptyResult
import net.controlfix.cmptemplate.core.model.ExampleItem
import net.controlfix.cmptemplate.feature.example.domain.ExampleRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Offline sample data. Replace this binding when adding the first real feature. */
class DemoExampleRepository : ExampleRepository {
    private val items = MutableStateFlow(List(30) { index ->
        ExampleItem(id = (index + 1).toString(), title = "Sample ${index + 1}")
    })
    override fun observeItems() = items.asStateFlow()
    override suspend fun refresh(): EmptyResult<DataError.Remote> = AppResult.Success(Unit)
}
