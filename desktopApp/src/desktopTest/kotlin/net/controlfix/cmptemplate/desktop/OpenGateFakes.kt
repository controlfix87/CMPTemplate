package net.controlfix.cmptemplate.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AgeAnswer
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.model.PromoBanner
import net.controlfix.cmptemplate.core.model.VersionGate
import net.controlfix.cmptemplate.feature.ads.domain.AdPlacements
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.ads.domain.BannerRepository
import net.controlfix.cmptemplate.feature.update.domain.MinVersionRepository
import org.koin.dsl.module

/** The app already past its gates, with no server: version allowed, an adult, no ads. */
val openGateFakes = module {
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
