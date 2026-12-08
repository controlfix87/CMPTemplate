package net.controlfix.cmptemplate.app.billing

import android.app.Activity
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AgeGate
import net.controlfix.cmptemplate.core.model.DonationOutcome
import net.controlfix.cmptemplate.core.model.DonationProduct
import net.controlfix.cmptemplate.core.model.DonationProducts
import net.controlfix.cmptemplate.core.model.DonationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.IsoFields

/** LOADING: not known yet. SUPPORTER: a donation the server verified (a lease is held); everyone else is FREE. */
enum class Tier { LOADING, FREE, SUPPORTER }

data class Entitlement(
    val tier: Tier = Tier.LOADING,
    /** Play's localized price of each donation it offers here (`donate_1` .. `donate_5`). */
    val prices: Map<String, String> = emptyMap(),
    val pending: Boolean = false,
    /** What the donation chooser tells the user about the last attempt. */
    val notice: DonationStatus = DonationStatus.IDLE,
) {
    val supporter: Boolean get() = tier == Tier.SUPPORTER

    /** The amounts the chooser lists: the fixed ones Play has a price for. */
    val offered: List<DonationProduct> get() = DonationProducts.ALL.filter { it.id in prices }
}

/** What is kept on the phone: the server's lease, the day of the last usage ping, and the last VIP check. */
interface EntitlementStore {
    suspend fun lease(): String?
    suspend fun setLease(lease: String?)
    suspend fun lastPingDay(): String?
    suspend fun setLastPingDay(day: String)
    suspend fun lastVipCheckMs(): Long
    suspend fun setLastVipCheckMs(ms: Long)
}

/**
 * Who is a Supporter: a one-time ad-removal purchase (`donate_1` .. `donate_5`, a consumable Play product) the server
 * verified with Google and Play Integrity, then consumed itself so the same amount can be bought again right away - a
 * normal, repeatable payment, never required more than once. Because Play forgets a consumed purchase at once,
 * Supporter status is carried only by the signed lease the server hands back, cached on the phone: it works offline,
 * it is NOT re-derived from what Play currently reports (a purchase Play no longer shows, because it was just
 * consumed, must not drop it), and the server issues it with no real expiry, so once granted it lasts for good on
 * this phone: a later pending or refused purchase never removes it. A Supporter's
 * ads are off everywhere, whatever ad level is chosen in Settings; buying again afterwards is only extra support, not
 * needed to keep ads off. Only runs while the app is open.
 *
 * The same Supporter status can also be hand-granted without a purchase ("VIP"): once a day (sooner on the first
 * try), while not already a Supporter, this install's own id ([installId], shown in About/Settings for the user to
 * send the owner) is sent with a fresh Play Integrity token; the server answers only if the owner added that id to
 * its list. Granted or not, nothing is ever asked of the user and no error is shown either way.
 */
class Entitlements(
    private val play: PlayStore,
    private val server: EntitlementServer,
    private val integrity: Integrity,
    private val store: EntitlementStore,
    private val scope: CoroutineScope,
    private val appId: String,
    private val version: () -> String,
    /** False for an app signed by someone else: it never counts as Supporter. */
    private val genuine: () -> Boolean = { true },
    private val licenceKey: String = "",
    private val leaseKey: String = LeaseVerifier.PUBLIC_KEY,
    /** Off for builds that are not releases, and while "Share anonymous usage stats" is off. */
    private val countUsers: () -> Boolean = { true },
    /** From the age screen: the ping counts minors and users without an age apart; nothing before it is answered. */
    private val audience: () -> AdAudience,
    /** This install's own id (About/Settings show it, to send the owner for VIP ad-free access). */
    private val installId: suspend () -> String = { "" },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(Entitlement())
    val state: StateFlow<Entitlement> = _state.asStateFlow()
    private val lock = Mutex()

    /** Fires once right when a purchase or a VIP grant the server just verified turns ads off: a good moment to celebrate. */
    private val _unlocked = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val unlocked: SharedFlow<Unit> = _unlocked.asSharedFlow()

    /** A purchase was started here: its result is thanked (or reported) in the chooser. */
    @Volatile
    private var awaiting = false

    init {
        play.onChanged = { scope.launch { refresh(force = true) } }
        play.onFailed = { code ->
            awaiting = false
            if (DonationOutcome.alreadyOwned(code)) scope.launch { refresh(force = true) } else notice(DonationOutcome.forResponse(code))
        }
    }

    /** Each time the app comes to the front. */
    fun onAppOpened() {
        scope.launch {
            refresh()
            countOpen()
        }
    }

    suspend fun refresh(force: Boolean = false) = lock.withLock {
        val held = heldLease()
        // Known at once from the lease, so ads do not wait for Google Play to answer.
        if (_state.value.tier == Tier.LOADING) set(if (held != null) Tier.SUPPORTER else Tier.FREE)
        when (val purchase = play.purchase()) {
            // Neither tells us anything new: Play may simply have already consumed a donation this app itself asked
            // it to consume a moment ago. Supporter status is not re-derived from this; only the lease's own
            // validity (held != null) and the Refused branch below can end it.
            PlayPurchase.Unknown, PlayPurchase.None -> set(if (held != null) Tier.SUPPORTER else Tier.FREE)
            PlayPurchase.Pending -> {
                keepOrFree(held, pending = true)
                if (awaiting) {
                    awaiting = false
                    notice(DonationStatus.PENDING)
                }
            }
            is PlayPurchase.Purchased -> {
                if (awaiting) {
                    awaiting = false
                    notice(DonationStatus.THANKS)
                }
                if (!genuine() || !PlayPurchaseSignature.valid(purchase.json, purchase.signature, licenceKey)) {
                    drop()
                } else if (held != null && !force && now() - held.issuedAtMs < RENEW_AFTER_MS) {
                    set(Tier.SUPPORTER)
                } else {
                    verify(purchase.token, purchase.productId, held)
                }
            }
        }
        if (_state.value.tier != Tier.SUPPORTER) maybeCheckVip(force)
        val prices = play.prices()
        _state.update { it.copy(prices = prices) }
    }

    /** At most once a day (sooner on the very first try), unless already a Supporter: ask the server for a VIP grant. */
    private suspend fun maybeCheckVip(force: Boolean) {
        if (!genuine()) return
        val last = store.lastVipCheckMs()
        if (!force && now() - last < VIP_RETRY_MS) return
        store.setLastVipCheckMs(now())
        val challenge = server.challenge() ?: return
        val token = integrity.token(challenge) ?: return
        val result = server.vip(installId(), token, challenge)
        if (result is VerifyResult.Granted) {
            val fresh = LeaseVerifier.read(result.lease, appId, PRODUCTS + "vip", leaseKey)?.takeIf { now() < it.expiresAtMs }
            if (fresh != null) {
                store.setLease(result.lease)
                set(Tier.SUPPORTER)
                _unlocked.tryEmit(Unit)
            }
        }
    }

    /** Shown in About/Settings for the user to copy and send the owner. */
    suspend fun installIdentifier(): String = installId()

    private suspend fun verify(purchaseToken: String, productId: String, held: Lease?) {
        val challenge = server.challenge()
        val token = challenge?.let { integrity.token(it) }
        val result = if (challenge == null || token == null) VerifyResult.Unreachable else server.verify(purchaseToken, productId, token, challenge)
        when (result) {
            is VerifyResult.Granted -> {
                val fresh = LeaseVerifier.read(result.lease, appId, PRODUCTS, leaseKey)?.takeIf { now() < it.expiresAtMs }
                if (fresh != null) {
                    store.setLease(result.lease)
                    set(Tier.SUPPORTER)
                    _unlocked.tryEmit(Unit)
                } else {
                    set(if (held != null) Tier.SUPPORTER else Tier.FREE)
                }
            }
            // A refused or pending new purchase takes nothing already granted away.
            VerifyResult.Refused -> keepOrFree(held)
            VerifyResult.Pending -> keepOrFree(held, pending = true)
            VerifyResult.Unreachable -> set(if (held != null) Tier.SUPPORTER else Tier.FREE)
        }
    }

    /** The lease on the phone, while it is genuine, signed for this app and not expired for longer than the offline grace. */
    private suspend fun heldLease(): Lease? {
        if (!genuine()) return null
        val lease = LeaseVerifier.read(store.lease(), appId, PRODUCTS + "vip", leaseKey) ?: return null
        return lease.takeIf { now() < it.expiresAtMs + OFFLINE_GRACE_MS }
    }

    private suspend fun keepOrFree(held: Lease?, pending: Boolean = false) {
        if (held != null) set(Tier.SUPPORTER, pending) else drop(pending)
    }

    private suspend fun drop(pending: Boolean = false) {
        store.setLease(null)
        set(Tier.FREE, pending)
    }

    private fun set(tier: Tier, pending: Boolean = false) {
        _state.update { it.copy(tier = tier, pending = pending) }
    }

    /**
     * A donation amount's button: always open to tapping, including an amount already given before (a normal,
     * repeatable payment). Nothing is sold while the server could not verify it (offline: "not available").
     */
    fun donate(activity: Activity, productId: String) {
        scope.launch {
            notice(DonationStatus.IDLE)
            if (!DonationProducts.isDonation(productId)) return@launch
            if (!genuine()) {
                notice(DonationStatus.UNAVAILABLE)
                return@launch
            }
            // No donation starts unless a Play Integrity token can be made now: without it the server could not verify
            // (and consume) the purchase, and Google Play would refund it after three days.
            val challenge = server.challenge()
            if (challenge == null) {
                notice(DonationStatus.UNAVAILABLE)
                return@launch
            }
            if (integrity.token(challenge) == null) {
                notice(DonationStatus.VERIFY_FAILED)
                return@launch
            }
            awaiting = true
            val code = play.buy(activity, productId)
            if (code != DonationOutcome.OK) {
                awaiting = false
                // Play still has a moment-ago donation of this same amount, not yet consumed: check again shortly.
                if (DonationOutcome.alreadyOwned(code)) refresh(force = true) else notice(DonationOutcome.forResponse(code))
            }
        }
    }

    /** The chooser was closed: its message was seen. */
    fun clearNotice() = notice(DonationStatus.IDLE)

    private fun notice(notice: DonationStatus) = _state.update { it.copy(notice = notice) }

    /** At most one anonymous count per UTC day, with whether it is the first of this week and of this month. */
    suspend fun countOpen() = lock.withLock {
        if (!countUsers() || _state.value.tier == Tier.LOADING) return@withLock
        // Minor and no age win over a donation; not answered yet = no ping at all (and the day stays open).
        val supporter = _state.value.tier == Tier.SUPPORTER
        val tier = AgeGate.pingTier(audience(), supporter) ?: return@withLock
        val today = Instant.ofEpochMilli(now()).atZone(ZoneOffset.UTC).toLocalDate()
        val last = store.lastPingDay()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (last == today) return@withLock
        val firstWeek = last == null || last.get(IsoFields.WEEK_BASED_YEAR) != today.get(IsoFields.WEEK_BASED_YEAR) ||
            last.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) != today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        val firstMonth = last == null || last.year != today.year || last.month != today.month
        val lease = if (tier == TIER_SUPPORTER) store.lease() else null
        if (server.ping(version(), tier, firstWeek, firstMonth, lease)) store.setLastPingDay(today.toString())
    }

    companion object {
        /** The four consumable one-time products in Play Console (owner: US$1, 2, 3, 5). */
        val PRODUCTS: Set<String> = DonationProducts.ALL.mapTo(LinkedHashSet()) { it.id }
        const val RENEW_AFTER_MS = 24 * 60 * 60 * 1000L
        const val VIP_RETRY_MS = 24 * 60 * 60 * 1000L

        /**
         * The server issues a Supporter lease with no real expiry (it lasts for good), so this only guards the rare
         * lease that somehow does carry an expiry (e.g. an old format): it is still honoured for this long past it
         * while offline, then the user is not a Supporter until a fresh one is granted.
         */
        const val OFFLINE_GRACE_MS = 7 * 24 * 60 * 60 * 1000L

        /** The tier name the server's ping route knows for a Supporter (wire format, unchanged). */
        private const val TIER_SUPPORTER = "adfree"
    }
}
