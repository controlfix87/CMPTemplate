package net.controlfix.cmptemplate.app.billing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.app.play.CurrentActivity
import net.controlfix.cmptemplate.core.model.AdFreeState
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository

/** The shared ads code's view of [Entitlements]. */
class AndroidAdFreeRepository(
    private val entitlements: Entitlements,
    private val activity: CurrentActivity,
    scope: CoroutineScope,
) : AdFreeRepository {
    private val installId = MutableStateFlow("")

    init {
        scope.launch { installId.value = entitlements.installIdentifier() }
    }

    override val state: StateFlow<AdFreeState> = combine(entitlements.state, installId) { entitlement, id ->
        AdFreeState(
            supported = true,
            loading = entitlement.tier == Tier.LOADING,
            supporter = entitlement.supporter,
            prices = entitlement.prices,
            pending = entitlement.pending,
            notice = entitlement.notice,
            installId = id,
        )
    }.stateIn(scope, SharingStarted.Eagerly, AdFreeState(supported = true, loading = true))

    override val unlocked: Flow<Unit> = entitlements.unlocked

    override fun onResume() = entitlements.onAppOpened()

    override fun buy(productId: String) {
        activity.get()?.let { entitlements.donate(it, productId) }
    }

    override fun clearNotice() = entitlements.clearNotice()
}
