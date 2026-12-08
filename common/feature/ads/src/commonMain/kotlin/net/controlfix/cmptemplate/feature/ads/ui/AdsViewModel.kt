package net.controlfix.cmptemplate.feature.ads.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AdFreeState
import net.controlfix.cmptemplate.core.model.AdLevel
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository
import net.controlfix.cmptemplate.feature.ads.domain.AdPlacements
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.ads.domain.BannerRepository

data class AdsState(
    val audience: AdAudience = AdAudience.NOT_ANSWERED,
    val placements: AdPlacements = AdPlacements(),
    val level: AdLevel = AdLevel.DEFAULT,
    val adFree: AdFreeState = AdFreeState(),
)

class AdsViewModel(
    age: AgeRepository,
    private val banners: BannerRepository,
    private val purchases: AdFreeRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    val state: StateFlow<AdsState> = combine(age.audience, banners.placements, preferences.settings, purchases.state) { audience, placements, settings, adFree ->
        AdsState(audience, placements, settings.adLevel, adFree)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdsState())

    /** A purchase or VIP grant was just verified. */
    val unlocked: Flow<Unit> = purchases.unlocked

    /** At start and on every return, only once the app is open (version allowed, age answered). */
    fun refresh() {
        purchases.onResume()
        viewModelScope.launch { banners.refresh() }
    }

    fun setLevel(level: AdLevel) {
        viewModelScope.launch { preferences.setAdLevel(level) }
    }

    fun buy(productId: String) = purchases.buy(productId)

    fun clearNotice() = purchases.clearNotice()
}
