package net.controlfix.cmptemplate.app

import androidx.lifecycle.SavedStateHandle
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleStore
import net.controlfix.cmptemplate.feature.example.domain.ExampleRepository
import net.controlfix.cmptemplate.feature.example.ui.ExampleViewModel
import net.controlfix.cmptemplate.core.datastore.InMemoryUserPreferences
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.feature.about.ui.AboutViewModel
import net.controlfix.cmptemplate.feature.about.ui.BackupViewModel
import net.controlfix.cmptemplate.feature.update.ui.UpdateViewModel
import net.controlfix.cmptemplate.feature.ads.ui.AdsViewModel
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.report.Diagnostics
import net.controlfix.cmptemplate.feature.about.report.NoDiagnostics
import net.controlfix.cmptemplate.feature.about.report.ReportSender
import net.controlfix.cmptemplate.feature.about.ui.FeedbackViewModel
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingViewModel // [onboarding]
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.koin.core.qualifier.named
import org.koin.dsl.koinApplication
import java.io.File
import kotlin.io.path.createTempDirectory
import org.koin.dsl.module

class KoinModulesTest {
    @Test fun `production composition resolves sample repository and view model`() {
        val app = koinApplication {
            modules(appModules + module { factory { SavedStateHandle() } })
        }
        try {
            assertNotNull(app.koin.get<ExampleRepository>())
            assertNotNull(app.koin.get<ExampleViewModel>())
        } finally { app.close() }
    }

    @Test fun `production composition resolves the locale manager`() {
        // The real Android LocaleStore needs a Context, which a plain JVM unit test cannot build.
        // Overriding that one seam keeps this a graph test rather than a Robolectric test, while
        // still proving localeModule() is actually in appModules and that LocaleManager resolves
        // through it -- the language never reaching the UI would otherwise fail only at runtime.
        val store = object : LocaleStore {
            var stored: String? = AppLocale.Russian.code
            override fun read(): String? = stored
            override fun write(code: String) { stored = code }
        }
        val app = koinApplication {
            modules(appModules + module { single<LocaleStore> { store } })
        }
        try {
            assertEquals(AppLocale.Russian, app.koin.get<LocaleManager>().locale.value)
        } finally { app.close() }
    }

    /** Host-only bindings replaced by fakes: the Context-backed settings path and language store, and AppInfo. */
    private val hostFakes = module {
        // Every DataStore file sits next to this one, so no Context is needed to build the graph.
        single(named("userPreferencesPath")) { File(createTempDirectory("koin").toFile(), "settings.preferences_pb").absolutePath }
        single<UserPreferencesRepository> { InMemoryUserPreferences() }
        single<LocaleStore> { object : LocaleStore { override fun read(): String? = null; override fun write(code: String) = Unit } }
        single<Diagnostics> { NoDiagnostics }
        single { AppInfo("net.controlfix.cmptemplate", "CMPTemplate", "1", "1", "test", "android") }
        factory { SavedStateHandle() }
    }

    @Test fun `production composition resolves app, about, feedback and onboarding view models`() {
        val app = koinApplication { modules(appModules + openGateFakes + hostFakes) }
        try {
            assertNotNull(app.koin.get<AppViewModel>())
            assertNotNull(app.koin.get<GateViewModel>())
            assertNotNull(app.koin.get<AdsViewModel>())
            assertNotNull(app.koin.get<UsageStatsViewModel>())
            assertNotNull(app.koin.get<UpdateViewModel>())
            assertNotNull(app.koin.get<BackupViewModel>())
            assertNotNull(app.koin.get<AboutViewModel>())
            assertNotNull(app.koin.get<ReportSender>())
            assertNotNull(app.koin.get<FeedbackViewModel>())
            assertNotNull(app.koin.get<OnboardingViewModel>()) // [onboarding]
        } finally { app.close() }
    }
}
