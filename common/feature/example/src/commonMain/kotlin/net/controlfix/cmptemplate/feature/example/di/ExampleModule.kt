package net.controlfix.cmptemplate.feature.example.di

import net.controlfix.cmptemplate.feature.example.data.DemoExampleRepository
import net.controlfix.cmptemplate.feature.example.domain.ExampleRepository
import net.controlfix.cmptemplate.feature.example.ui.ExampleViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureExampleModule = module {
    single<ExampleRepository> { DemoExampleRepository() }
    viewModel { ExampleViewModel(get(), get()) }
}
