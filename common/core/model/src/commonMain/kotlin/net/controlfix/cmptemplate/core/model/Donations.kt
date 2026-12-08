package net.controlfix.cmptemplate.core.model

/**
 * An ad-removal purchase, not a donation: Google Play Billing consumable one-time products to the owner's Play
 * account, verified and then consumed by the ControlFix server so the same amount can be bought again at any time
 * (a normal, repeatable payment; Play keeps no record of it afterwards, so there is nothing to restore on a new
 * phone). A verified purchase turns ads off for good on this phone, at every ad level; buying again afterwards is
 * only extra support, never required. Only these fixed amounts: no custom amount, no PayPal and no outside payment
 * link (Play's payments policy).
 */
data class DonationProduct(val id: String, val usd: Int)

object DonationProducts {
    /** Created in Play Console as consumable in-app products; the price shown is always Play's own, localized. */
    val ALL = listOf(
        DonationProduct("donate_1", 1),
        DonationProduct("donate_2", 2),
        DonationProduct("donate_3", 3),
        DonationProduct("donate_5", 5),
    )

    private val IDS = ALL.map { it.id }.toSet()

    fun isDonation(productId: String): Boolean = productId in IDS

    /** The donation among a purchase's products, if it is one of ours. */
    fun of(products: List<String>): String? = products.firstOrNull(::isDonation)
}

/** What the chooser tells the user about the last donation attempt. */
enum class DonationStatus {
    /** Nothing to say. */
    IDLE,

    /** Thank you: the purchase went through and was consumed. */
    THANKS,

    /** Paid later (cash, slow card): "thank you when it completes". */
    PENDING,

    /** The user closed Play's sheet. */
    CANCELLED,

    /** Play cannot sell it here and now (no Play, product not set up, billing unavailable). */
    UNAVAILABLE,

    /** Play could not be reached (offline, service busy). */
    OFFLINE,

    /** CMPTemplate could not get a Play Integrity token, so the server could not verify (and consume) the donation: none was started. */
    VERIFY_FAILED,
}

/** Play's answer to a purchase, as plain values (the billing library's own types stay in the ads module). */
object DonationOutcome {
    // BillingClient.BillingResponseCode values.
    const val OK = 0
    const val USER_CANCELED = 1
    const val SERVICE_UNAVAILABLE = 2
    const val BILLING_UNAVAILABLE = 3
    const val ITEM_UNAVAILABLE = 4
    const val ERROR = 6
    const val ITEM_ALREADY_OWNED = 7
    const val NETWORK_ERROR = 12
    const val SERVICE_DISCONNECTED = -1
    const val FEATURE_NOT_SUPPORTED = -2
    const val SERVICE_TIMEOUT = -3

    // Purchase.PurchaseState values.
    const val STATE_PURCHASED = 1
    const val STATE_PENDING = 2

    /** The status for a billing response [code] with no purchase attached. */
    fun forResponse(code: Int): DonationStatus = when (code) {
        USER_CANCELED -> DonationStatus.CANCELLED
        SERVICE_UNAVAILABLE, NETWORK_ERROR, SERVICE_DISCONNECTED, SERVICE_TIMEOUT -> DonationStatus.OFFLINE
        OK -> DonationStatus.IDLE
        // Unavailable billing or product, a developer error, a feature this Play does not have, anything else.
        else -> DonationStatus.UNAVAILABLE
    }

    /** The status for a purchase in [state]: only PURCHASED is thanked; pending waits. */
    fun forPurchaseState(state: Int): DonationStatus = when (state) {
        STATE_PURCHASED -> DonationStatus.THANKS
        STATE_PENDING -> DonationStatus.PENDING
        else -> DonationStatus.IDLE
    }

    /** Play still has this amount as bought a moment ago, not yet consumed by the server: look the purchase up again. */
    fun alreadyOwned(code: Int): Boolean = code == ITEM_ALREADY_OWNED
}
