package net.controlfix.cmptemplate.feature.update.di

import kotlin.time.Clock
import net.controlfix.cmptemplate.feature.update.data.RemoteMinVersionRepository
import net.controlfix.cmptemplate.feature.update.domain.MinVersionRepository
import net.controlfix.cmptemplate.feature.update.domain.AppUpdater
import net.controlfix.cmptemplate.feature.update.domain.InstallCheck
import net.controlfix.cmptemplate.feature.update.domain.NoUpdater
import net.controlfix.cmptemplate.feature.update.domain.TrustedInstall
import net.controlfix.cmptemplate.feature.update.ui.UpdateViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Needs the host's `AppInfo`, `dataStoreModule()` and `remoteConfigModule`. */
val featureUpdateModule = module {
    // Android binds Google Play's updater and the Play-only install check over these.
    single<AppUpdater> { NoUpdater }
    single<InstallCheck> { TrustedInstall }
    viewModelOf(::UpdateViewModel)
    single<MinVersionRepository> { RemoteMinVersionRepository(get(), get(), get(), clock = { Clock.System.now().toEpochMilliseconds() }) }
}
