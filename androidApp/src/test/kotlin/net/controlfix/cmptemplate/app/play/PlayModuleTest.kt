package net.controlfix.cmptemplate.app.play

import androidx.test.ext.junit.runners.AndroidJUnit4
import net.controlfix.cmptemplate.app.androidHostModule
import net.controlfix.cmptemplate.app.appModules
import net.controlfix.cmptemplate.app.billing.AndroidAdFreeRepository
import net.controlfix.cmptemplate.core.common.Analytics
import net.controlfix.cmptemplate.feature.about.domain.SettingsFiles
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository
import net.controlfix.cmptemplate.feature.update.domain.AppUpdater
import net.controlfix.cmptemplate.feature.update.domain.InstallCheck
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The Android host replaces every "not on this platform" default, and its graph resolves. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = android.app.Application::class)
class PlayModuleTest {
    @Test fun theHostBindsGooglePlayInPlaceOfTheDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val app = koinApplication {
            androidContext(context)
            modules(appModules + androidHostModule(context))
        }
        try {
            assertTrue(app.koin.get<AdFreeRepository>() is AndroidAdFreeRepository)
            assertTrue(app.koin.get<InstallCheck>() is PlayInstallCheck)
            assertTrue(app.koin.get<AppUpdater>() is PlayUpdater)
            assertTrue(app.koin.get<SettingsFiles>() is AndroidSettingsFiles)
            assertTrue(app.koin.get<Analytics>() is FirebaseUsageAnalytics)
            // A debug build is never Play-only, and has no analytics without google-services.json.
            assertTrue(app.koin.get<InstallCheck>().genuine.value)
        } finally {
            app.close()
        }
    }
}
