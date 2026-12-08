package net.controlfix.cmptemplate.app

import android.app.Application
import net.controlfix.cmptemplate.app.backup.ActivityHolder
import net.controlfix.cmptemplate.app.backup.AndroidBiometricVault
import net.controlfix.cmptemplate.app.backup.AndroidDriveAuth
import net.controlfix.cmptemplate.app.backup.SettingsBackupContributor
import net.controlfix.cmptemplate.feature.backup.di.driveBackupModule
import net.controlfix.cmptemplate.feature.backup.domain.BackupContributor
import net.controlfix.cmptemplate.feature.backup.domain.BackupCrypto
import net.controlfix.cmptemplate.feature.backup.domain.BiometricVault
import net.controlfix.cmptemplate.feature.backup.domain.DriveAuth
import net.controlfix.cmptemplate.feature.backup.domain.JcaBackupCrypto
import org.koin.dsl.bind
import android.content.Context
import android.content.res.Configuration
import net.controlfix.cmptemplate.app.ads.AdMobNetwork
import net.controlfix.cmptemplate.app.ads.AdsController
import net.controlfix.cmptemplate.app.ads.AdsSdk
import net.controlfix.cmptemplate.app.ads.GoogleAdsSdk
import net.controlfix.cmptemplate.app.play.CurrentActivity
import net.controlfix.cmptemplate.app.play.playModule
import net.controlfix.cmptemplate.core.designsystem.i18n.AndroidAppLocale
import net.controlfix.cmptemplate.feature.ads.domain.CountrySignals
import net.controlfix.cmptemplate.feature.ads.ui.AdNetwork
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.report.CrashRecorder
import org.koin.dsl.module
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

/**
 * The locale overrides here are not boilerplate -- they are the fix for a specific, well-hidden bug.
 *
 * Android re-derives the process-global `Locale.getDefault()` (which Compose Multiplatform resolves
 * every `stringResource()` from) out of the **Application** context's configuration, on process bind
 * and on every configuration update the process receives. An app that forces its language only on
 * the Activity leaves this context on the *device* language, so rotations, dark-mode toggles and
 * background configuration updates silently reset the app to it -- and because Compose re-reads the
 * locale on every recomposition, the wrong language surfaces later, on whatever screen happens to
 * compose next. See `AndroidAppLocale` for the full layering.
 */
class CMPTemplateApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AndroidAppLocale.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        // First, so a crash anywhere below is recorded and offered in the report screen next launch.
        CrashRecorder.install(this)
        AndroidAppLocale.apply(this, AndroidAppLocale.savedCode(this))
        val koin = startKoin {
            androidContext(this@CMPTemplateApplication)
            modules(appModules + androidHostModule(this@CMPTemplateApplication))
        }.koin
        registerActivityLifecycleCallbacks(koin.get<CurrentActivity>())
    }

    /**
     * Process-level configuration changes reach the Application even when no Activity is resumed.
     * Patch before `super` so anything else listening already sees the corrected locale.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        AndroidAppLocale.patch(newConfig, this)
        super.onConfigurationChanged(newConfig)
    }
}

/** What the shared code needs from this host: who the build is (reports file tickets under [AppInfo.id]). */
fun androidHostModule(context: Context) = module {
    includes(playModule(context))
    single {
        AppInfo(
            id = context.packageName,
            name = context.getString(R.string.app_name),
            version = BuildConfig.VERSION_NAME,
            code = BuildConfig.VERSION_CODE.toString(),
            flavor = "android/" + BuildConfig.BUILD_TYPE,
            platform = "android",
        )
    }
    // AdMob and the device's countries, replacing the shared defaults (no ad network, no country signal).
    single<CountrySignals> { AndroidCountrySignals(context) }
    single<AdsSdk> { GoogleAdsSdk(testDevice = BuildConfig.DEBUG) }
    single { AdsController(get()) }
    single<AdNetwork> { AdMobNetwork(get(), BuildConfig.ADMOB_UNIT) }
    // Google Drive encrypted backup (skills/drive-backup).
    single(createdAtStart = true) { ActivityHolder(context.applicationContext as Application) }
    single<BackupCrypto> { JcaBackupCrypto() }
    single<BiometricVault> { AndroidBiometricVault(context, get()) }
    single { AndroidDriveAuth(context) } bind DriveAuth::class
    single { SettingsBackupContributor(get(), get(), get()) } bind BackupContributor::class
    includes(driveBackupModule())
}
