package com.cmptemplate.feature.about.di

import com.cmptemplate.core.network.RemoteConfig
import com.cmptemplate.core.network.RemoteConfigClient
import com.cmptemplate.core.network.createHttpClient
import com.cmptemplate.feature.about.domain.AboutRepository
import com.cmptemplate.feature.about.data.RemoteAboutRepository
import com.cmptemplate.feature.about.ControlFixLinks
import com.cmptemplate.feature.about.report.HttpReportSender
import com.cmptemplate.feature.about.report.ReportSender
import com.cmptemplate.feature.about.report.diagnosticsModule
import com.cmptemplate.feature.about.ui.AboutViewModel
import com.cmptemplate.feature.about.ui.FeedbackViewModel
import io.ktor.client.HttpClient
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val ReportsClient = named("reportsClient")
private val RemoteConfigHttp = named("remoteConfigClient")

/** Needs an [com.cmptemplate.core.model.AppInfo] from the host app and `dataStoreModule()`. */
val featureAboutModule = module {
    includes(diagnosticsModule())
    single<HttpClient>(ReportsClient) { createHttpClient(ControlFixLinks.REPORTS_BASE) } onClose { it?.close() }
    single<ReportSender> { HttpReportSender(get(ReportsClient), get(), get()) }
    // ControlFix RemoteConfig (public, read-only): the About sheet's content. Banners/min-version reuse this client.
    single<HttpClient>(RemoteConfigHttp) { createHttpClient(RemoteConfig.BASE_URL) } onClose { it?.close() }
    single { RemoteConfigClient(get(RemoteConfigHttp)) }
    single<AboutRepository> { RemoteAboutRepository(get(), get(), get(), clock = { kotlinx.datetime.Clock.System.now().toEpochMilliseconds() }) }
    viewModelOf(::AboutViewModel)
    viewModel { FeedbackViewModel(get(), get(), get(), get()) }
}
