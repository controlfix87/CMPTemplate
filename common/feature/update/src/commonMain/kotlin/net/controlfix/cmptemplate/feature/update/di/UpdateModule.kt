package net.controlfix.cmptemplate.feature.update.di

import kotlinx.datetime.Clock
import net.controlfix.cmptemplate.feature.update.data.RemoteMinVersionRepository
import net.controlfix.cmptemplate.feature.update.domain.MinVersionRepository
import org.koin.dsl.module

/** Needs the host's `AppInfo`, `dataStoreModule()` and `remoteConfigModule`. */
val featureUpdateModule = module {
    single<MinVersionRepository> { RemoteMinVersionRepository(get(), get(), get(), clock = { Clock.System.now().toEpochMilliseconds() }) }
}
