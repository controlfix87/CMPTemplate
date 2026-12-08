package net.controlfix.cmptemplate.feature.ads.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AdFreeState
import net.controlfix.cmptemplate.core.model.AgeAnswer
import net.controlfix.cmptemplate.core.model.PromoBanner

/** Every ISO 3166-1 alpha-2 code the device gives (SIM, network, locales). Never IP geolocation. */
fun interface CountrySignals {
    fun countries(): Set<String>
}

/** The age screen's answer, kept on the device only. The first answer is final. */
interface AgeRepository {
    /** null = not answered yet: show the age screen before anything else. */
    val answer: Flow<AgeAnswer?>
    val audience: Flow<AdAudience>

    /** The age the screen asks about now ("are you N or older?"). */
    fun askedAge(): Int

    /** True if this answer was stored, false if one already existed (it is kept). */
    suspend fun save(answer: AgeAnswer): Boolean
}

/**
 * What the config server says about the ad places: the owner's banners live now, the places the owner removed
 * ([removed]) and the places where AdMob may fill an empty one ([admob]). Nothing known = nothing shown.
 */
data class AdPlacements(
    val banners: List<PromoBanner> = emptyList(),
    val removed: Set<String> = emptySet(),
    val admob: Set<String> = emptySet(),
)

interface BannerRepository {
    /** The cached answer, re-evaluated when a banner's period starts or ends. */
    val placements: Flow<AdPlacements>

    /** Registers the app's places, asks for banners and sends pending counters, each only when due. Silent on failure. */
    suspend fun refresh()
}

/** Ad removal: bought in the store, or granted by the owner (VIP). */
interface AdFreeRepository {
    val state: StateFlow<AdFreeState>

    /** Fires once, right when a purchase or grant just turned ads off. */
    val unlocked: Flow<Unit>

    /** At start and on every return to the app. */
    fun onResume()
    fun buy(productId: String)

    /** The chooser was closed: its message was seen. */
    fun clearNotice()
}

/** No store (iOS and desktop): nothing to sell. */
object NoPurchases : AdFreeRepository {
    override val state: StateFlow<AdFreeState> = MutableStateFlow(AdFreeState())
    override val unlocked: Flow<Unit> = emptyFlow()
    override fun onResume() = Unit
    override fun buy(productId: String) = Unit
    override fun clearNotice() = Unit
}
