package net.controlfix.cmptemplate.app.play

import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import net.controlfix.cmptemplate.app.BuildConfig
import net.controlfix.cmptemplate.app.billing.AndroidAdFreeRepository
import net.controlfix.cmptemplate.app.billing.DataStoreEntitlementStore
import net.controlfix.cmptemplate.app.billing.DataStoreGenuineStore
import net.controlfix.cmptemplate.app.billing.DataStoreInstallIdentifier
import net.controlfix.cmptemplate.app.billing.Entitlements
import net.controlfix.cmptemplate.app.billing.GenuineCheck
import net.controlfix.cmptemplate.app.billing.GoogleIntegrity
import net.controlfix.cmptemplate.app.billing.GooglePlayStore
import net.controlfix.cmptemplate.app.billing.HttpEntitlementServer
import net.controlfix.cmptemplate.app.billing.entitlementStore
import net.controlfix.cmptemplate.app.billing.genuineStore
import net.controlfix.cmptemplate.app.billing.signedByUs
import net.controlfix.cmptemplate.core.common.Analytics
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.feature.about.domain.SettingsFiles
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.update.domain.AppUpdater
import net.controlfix.cmptemplate.feature.update.domain.InstallCheck
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

private val PlayScope = named("playScope")

/**
 * Everything that comes from Google Play (and Firebase), replacing the shared "not on this platform" defaults:
 * purchases that remove ads, the Play-only check, in-app updates, the file picker and opt-in statistics.
 */
fun playModule(context: Context): Module = module {
    val release = BuildConfig.BUILD_TYPE == "release"
    val appId = context.packageName.removeSuffix(".debug")
    val certificates = BuildConfig.SIGNING_CERTS.split(",").map { it.trim().trimEnd('=') }.filter { it.isNotEmpty() }
    // Main thread: Google Play's screens are started from here. Network and storage move off it themselves.
    single(PlayScope) { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    single { CurrentActivity() }
    single { GoogleIntegrity(context) }
    single { HttpEntitlementServer(appId) }

    single {
        val scope = get<CoroutineScope>(PlayScope)
        val server = get<HttpEntitlementServer>()
        val audience = get<AgeRepository>().audience.stateIn(scope, SharingStarted.Eagerly, AdAudience.NOT_ANSWERED)
        val shareStats = get<UserPreferencesRepository>().settings.map { it.shareStats }.stateIn(scope, SharingStarted.Eagerly, false)
        val genuine = lazy { !release || signedByUs(context, certificates) }
        val installId = DataStoreInstallIdentifier(context.entitlementStore)
        Entitlements(
            play = GooglePlayStore(context),
            server = server,
            integrity = get<GoogleIntegrity>(),
            store = DataStoreEntitlementStore(context.entitlementStore),
            scope = scope,
            appId = appId,
            version = { BuildConfig.VERSION_NAME },
            genuine = { genuine.value },
            licenceKey = BuildConfig.PLAY_LICENCE_KEY,
            countUsers = { release && shareStats.value },
            audience = { audience.value },
            installId = { installId.get() },
        )
    }
    single<AdFreeRepository> { AndroidAdFreeRepository(get(), get(), get(PlayScope)) }

    single {
        val server = get<HttpEntitlementServer>()
        GenuineCheck(
            server = server,
            genuineServer = server,
            integrity = get<GoogleIntegrity>(),
            store = DataStoreGenuineStore(context.genuineStore),
            scope = get(PlayScope),
            enabled = { BuildConfig.PLAY_ONLY },
        )
    }
    single<InstallCheck> {
        PlayInstallCheck(
            context = context,
            check = get(),
            activity = get(),
            integrity = get(),
            enforced = BuildConfig.PLAY_ONLY,
            installedFromPlay = context::installedFromPlay,
            certificatePinned = certificates.isNotEmpty(),
            certificateMatches = { signedByUs(context, certificates) },
            scope = get(PlayScope),
        )
    }

    single { UpdateFlowLauncher() }
    single<AppUpdater> {
        PlayUpdater(
            manager = AppUpdateManagerFactory.create(context),
            fromPlay = context::installedFromPlay,
            listingUrl = context.playListingUrl(),
            openUrl = context::openUrl,
            flow = get(),
        )
    }

    single { AndroidSettingsFiles(context) }
    single<SettingsFiles> { get<AndroidSettingsFiles>() }
    single<Analytics> { FirebaseUsageAnalytics(context) }
}
