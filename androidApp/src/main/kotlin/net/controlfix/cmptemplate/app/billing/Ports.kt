package net.controlfix.cmptemplate.app.billing

import android.app.Activity

/** What Play says about this account's donations (consumable one-time products `donate_1` .. `donate_5`). */
sealed interface PlayPurchase {
    /** Play could not be asked (offline, no Play, error): nothing is known. */
    data object Unknown : PlayPurchase
    data object None : PlayPurchase
    /** Paid later (cash, slow card): grants nothing yet. */
    data object Pending : PlayPurchase
    /** [productId]: the donation the server verifies, then consumes so it can be bought again. */
    data class Purchased(val token: String, val json: String, val signature: String, val productId: String) : PlayPurchase
}

/** Google Play Billing, behind an interface so tests never touch the store. */
interface PlayStore {
    suspend fun purchase(): PlayPurchase

    /** The localized price of each donation Play offers here (a product that is not set up is missing); empty when none or unknown. */
    suspend fun prices(): Map<String, String>

    /** Opens Play's purchase sheet for [productId]; the billing response code of the launch (0 = the sheet is up). The result arrives through [onChanged] or [onFailed]. */
    suspend fun buy(activity: Activity, productId: String): Int

    /** Called when Play reports a change of purchases (also a pending one that completed). */
    var onChanged: () -> Unit

    /** Called when a purchase attempt ended with a billing response code other than OK (cancelled, unavailable, offline). */
    var onFailed: (Int) -> Unit
}

sealed interface VerifyResult {
    data class Granted(val lease: String) : VerifyResult
    /** The server checked and says no (not purchased, refunded, or not the genuine app). */
    data object Refused : VerifyResult
    data object Pending : VerifyResult
    /** No answer: offline, server error, not set up, rate limited. */
    data object Unreachable : VerifyResult
}

/** The ControlFix server's entitlement routes. */
interface EntitlementServer {
    /** A single-use challenge for Play Integrity; null while the server cannot verify purchases. */
    suspend fun challenge(): String?
    /** [productId]: the purchased donation (one of `donate_1`, `donate_2`, `donate_3`, `donate_5`). */
    suspend fun verify(purchaseToken: String, productId: String, integrityToken: String, challenge: String): VerifyResult
    /** [identifier]: this install's own id, shown to the user to send the owner. Granted = a Supporter lease, no purchase. */
    suspend fun vip(identifier: String, integrityToken: String, challenge: String): VerifyResult
    /** One anonymous "opened today" count; [tier] ads | adfree | minor | noage (`AgeGate.pingTier`); true when accepted. */
    suspend fun ping(version: String, tier: String, firstWeek: Boolean, firstMonth: Boolean, lease: String?): Boolean
}

/** A Play Integrity token for [challenge], or null when this phone cannot make one. */
fun interface Integrity {
    suspend fun token(challenge: String): String?
}
