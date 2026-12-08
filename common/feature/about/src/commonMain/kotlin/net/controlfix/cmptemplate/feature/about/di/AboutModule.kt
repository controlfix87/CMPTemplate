package net.controlfix.cmptemplate.feature.about.di

import net.controlfix.cmptemplate.feature.about.domain.NoSettingsFiles
import net.controlfix.cmptemplate.feature.about.domain.SettingsFiles
import net.controlfix.cmptemplate.feature.about.ui.BackupViewModel
import net.controlfix.cmptemplate.core.network.createHttpClient
import net.controlfix.cmptemplate.feature.about.domain.AboutRepository
import net.controlfix.cmptemplate.feature.about.data.RemoteAboutRepository
import net.controlfix.cmptemplate.feature.about.ControlFixLinks
import net.controlfix.cmptemplate.feature.about.report.HttpReportSender
import net.controlfix.cmptemplate.feature.about.report.ReportSender
import net.controlfix.cmptemplate.feature.about.report.diagnosticsModule
import net.controlfix.cmptemplate.feature.about.ui.AboutViewModel
import net.controlfix.cmptemplate.feature.about.ui.FeedbackViewModel
import io.ktor.client.HttpClient
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val ReportsClient = named("reportsClient")

/** Needs an [net.controlfix.cmptemplate.core.model.AppInfo] from the host app `dataStoreModule()` and `remoteConfigModule`. */
val featureAboutModule = module {
    // Android binds its file picker over this.
    single<SettingsFiles> { NoSettingsFiles }
    viewModelOf(::BackupViewModel)
    includes(diagnosticsModule())
    single<HttpClient>(ReportsClient) { createHttpClient(ControlFixLinks.REPORTS_BASE) } onClose { it?.close() }
    single<ReportSender> { HttpReportSender(get(ReportsClient), get(), get()) }
    single<AboutRepository> { RemoteAboutRepository(get(), get(), get(), clock = { kotlin.time.Clock.System.now().toEpochMilliseconds() }) }
    viewModelOf(::AboutViewModel)
    viewModel { FeedbackViewModel(get(), get(), get(), get()) }
}
