package net.controlfix.cmptemplate.feature.example.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import net.controlfix.cmptemplate.feature.example.ui.ExampleRoot
import net.controlfix.cmptemplate.feature.example.ui.ExampleDetailRoot

fun EntryProviderScope<NavKey>.exampleEntries(onDetail: (String) -> Unit, onBack: () -> Unit, onAbout: () -> Unit = {}) {
    entry<ExampleRoute.List> { ExampleRoot(onNavigateToDetail = onDetail, onAbout = onAbout) }
    entry<ExampleRoute.Detail> { key -> ExampleDetailRoot(key.itemId, onBack, onDetail, onAbout) }
}
