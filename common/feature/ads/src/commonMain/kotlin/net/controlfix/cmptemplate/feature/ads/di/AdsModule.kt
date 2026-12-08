package net.controlfix.cmptemplate.feature.ads.di

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import net.controlfix.cmptemplate.core.common.DefaultDispatcherProvider
import net.controlfix.cmptemplate.core.datastore.AdsStore
import net.controlfix.cmptemplate.core.datastore.AgeGateStore
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.model.Day
import net.controlfix.cmptemplate.core.network.RemoteConfigClient
import net.controlfix.cmptemplate.feature.ads.data.BannerAnalytics
import net.controlfix.cmptemplate.feature.ads.data.DataStoreAgeRepository
import net.controlfix.cmptemplate.feature.ads.data.RemoteBannerRepository
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository
import net.controlfix.cmptemplate.feature.ads.domain.NoPurchases
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.ads.domain.BannerRepository
import net.controlfix.cmptemplate.feature.ads.domain.CountrySignals
import net.controlfix.cmptemplate.feature.ads.ui.AdNetwork
import net.controlfix.cmptemplate.feature.ads.ui.AdsViewModel
import net.controlfix.cmptemplate.feature.ads.ui.NoAdNetwork
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.dsl.onClose

private val AdsScope = named("adsScope")

private fun now() = Clock.System.now().toEpochMilliseconds()

/**
 * Needs the host's `AppInfo`, `dataStoreModule()`, `localeModule()` and `remoteConfigModule`. A host with an ad
 * network binds its own [AdNetwork] (Android: AdMob) and may bind [CountrySignals] after this module.
 */
val featureAdsModule = module {
    single(AdsScope) { CoroutineScope(SupervisorJob() + DefaultDispatcherProvider.default) } onClose { it?.cancel() }
    single<CountrySignals> { CountrySignals { emptySet() } }
    single<AdNetwork> { NoAdNetwork }
    single<AdFreeRepository> { NoPurchases }
    single<AgeRepository> {
        DataStoreAgeRepository(get(AgeGateStore), get(), today = {
            val d = Clock.System.todayIn(TimeZone.currentSystemDefault())
            Day(d.year, d.monthNumber, d.dayOfMonth)
        })
    }
    single {
        val client = get<RemoteConfigClient>()
        BannerAnalytics(get(AdsStore), get(AdsScope), now = ::now, send = { client.post("v1/events", it) })
    } bind BannerStats::class
    single<BannerRepository> {
        val locale = get<LocaleManager>()
        RemoteBannerRepository(get(), get(), get(AdsStore), get(), { locale.locale.value.code }, get(), clock = ::now)
    }
    viewModelOf(::AdsViewModel)
}
