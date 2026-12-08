package net.controlfix.cmptemplate.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AgeAnswer
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.model.PromoBanner
import net.controlfix.cmptemplate.core.model.VersionGate
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository
import net.controlfix.cmptemplate.feature.ads.domain.AdPlacements
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.ads.domain.BannerRepository
import net.controlfix.cmptemplate.feature.ads.domain.NoPurchases
import net.controlfix.cmptemplate.feature.ads.ui.AdNetwork
import net.controlfix.cmptemplate.feature.ads.ui.NoAdNetwork
import net.controlfix.cmptemplate.feature.update.domain.AppUpdater
import net.controlfix.cmptemplate.feature.update.domain.InstallCheck
import net.controlfix.cmptemplate.feature.update.domain.NoUpdater
import net.controlfix.cmptemplate.feature.update.domain.TrustedInstall
import net.controlfix.cmptemplate.feature.update.domain.MinVersionRepository
import org.koin.dsl.module

/** The app already past its gates, with no server or store: version allowed, an adult, no ads, nothing from Play. */
val openGateFakes = module {
    single<AdFreeRepository> { NoPurchases }
    // An adult with no server answer gets the ad network, so tests need one that never starts Google's SDK.
    single<AdNetwork> { NoAdNetwork }
    single<AppUpdater> { NoUpdater }
    single<InstallCheck> { TrustedInstall }
    single<MinVersionRepository> {
        object : MinVersionRepository {
            override val gate = MutableStateFlow<VersionGate?>(VersionGate.Allowed)
            override suspend fun load() = Unit
            override suspend fun refreshIfStale() = Unit
        }
    }
    single<AgeRepository> {
        object : AgeRepository {
            override val answer = MutableStateFlow<AgeAnswer?>(AgeAnswer.AtLeast(18))
            override val audience = MutableStateFlow(AdAudience.ADULT)
            override fun askedAge() = 18
            override suspend fun save(answer: AgeAnswer) = false
        }
    }
    single<BannerRepository> {
        object : BannerRepository {
            override val placements = flowOf(AdPlacements())
            override suspend fun refresh() = Unit
        }
    }
    single<BannerStats> {
        object : BannerStats {
            override fun recordView(banner: PromoBanner) = Unit
            override fun recordTap(banner: PromoBanner) = Unit
        }
    }
}
