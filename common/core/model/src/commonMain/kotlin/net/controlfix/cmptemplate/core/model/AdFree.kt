package net.controlfix.cmptemplate.core.model

/** Where ad removal stands on this install. */
data class AdFreeState(
    /** This platform can sell ad removal (Android with Google Play). False hides every purchase control. */
    val supported: Boolean = false,
    /** Not known yet: draw no ad, so a Supporter never sees one flash by. */
    val loading: Boolean = false,
    /** A purchase or an owner's VIP grant the server verified: ads are off for good. */
    val supporter: Boolean = false,
    /** Google Play's localized price of each product it offers here. */
    val prices: Map<String, String> = emptyMap(),
    val pending: Boolean = false,
    /** What the chooser says about the last attempt. */
    val notice: DonationStatus = DonationStatus.IDLE,
    /** This install's own id, shown in About to send the owner for VIP access. Empty = not shown. */
    val installId: String = "",
) {
    val offered: List<DonationProduct> get() = DonationProducts.ALL.filter { it.id in prices }
}
