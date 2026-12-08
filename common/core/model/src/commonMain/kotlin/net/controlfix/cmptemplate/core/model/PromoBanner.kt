package net.controlfix.cmptemplate.core.model

/** One place in the app where the owner may show a banner. [key] is `[a-z0-9._-]{1,40}`, [label] at most 60 characters. */
data class BannerLocation(val key: String, val label: String)

/**
 * The one declared list of ad places; it is registered with the ControlFix server. AdMob is the default at each one;
 * the owner can approve a place and assign banners to it, or remove it from the app. EDIT per app: one place per screen or sheet that
 * shows an ad, never the main screen, a lock or sign-in screen, the age screen, onboarding or "Update required".
 */
object BannerLocations {
    const val SETTINGS_TOP = "settings.top"
    const val SETTINGS_BOTTOM = "settings.bottom"
    const val DETAIL_BOTTOM = "detail.bottom"
    const val ABOUT = "about"

    val ALL = listOf(
        BannerLocation(SETTINGS_TOP, "Settings, top"),
        BannerLocation(SETTINGS_BOTTOM, "Settings, bottom"),
        BannerLocation(DETAIL_BOTTOM, "Item detail, bottom"),
        BannerLocation(ABOUT, "About sheet"),
    )

    /** The places a child-safe user sees: one per screen, none on About. */
    val ONE_PER_SCREEN = setOf(SETTINGS_BOTTOM, DETAIL_BOTTOM)

    val KEY_REGEX = Regex("[a-z0-9._-]{1,40}")
    const val MAX_LABEL = 60
    const val MAX_KEYS = 50

    /** Older servers answered `placement` with underscores (settings_top); the same places as today's keys. */
    fun fromLegacy(placement: String): String? = placement.replace('_', '.').takeIf { key -> ALL.any { it.key == key } }
}

/**
 * One of the owner's own banners, chosen per app on the ControlFix server. [color] is "#RRGGBB" or "#RRGGBBAA".
 * It is shown in its period [fromMs, untilMs) (epoch ms, null = open); outside of it the place shows AdMob.
 */
data class PromoBanner(
    val id: String,
    val location: String,
    val title: String,
    val text: String,
    val image: String?,
    val link: String?,
    val color: String?,
    val fromMs: Long? = null,
    val untilMs: Long? = null,
    /** The owner marked it "Suitable for all ages"; only such a banner may reach a minor. */
    val allAges: Boolean = false,
) {
    fun isLiveAt(nowMs: Long): Boolean = (fromMs == null || fromMs <= nowMs) && (untilMs == null || nowMs < untilMs)
}

/** Which owner ads are live at a moment, and when that changes next (an ad starts or ends). */
object PromoSchedule {
    /** The live ads, at most one per location: the first live one in the server's order. */
    fun activeAt(all: List<PromoBanner>, nowMs: Long): List<PromoBanner> =
        all.filter { it.isLiveAt(nowMs) }.distinctBy { it.location }

    /** The next moment after [nowMs] at which an ad starts or ends, or null when nothing changes any more. */
    fun nextChange(all: List<PromoBanner>, nowMs: Long): Long? =
        all.flatMap { listOfNotNull(it.fromMs, it.untilMs) }.filter { it > nowMs }.minOrNull()
}

/** What was last sent to the server: the list and version as one string, and when we last tried. */
data class RegistrationState(val sent: String = "", val attemptAtMs: Long = 0)

/** Decides when the location list is sent again: only when it or the app version changed, at most once a day. */
object LocationRegistration {
    const val MIN_GAP_MS = 24 * 60 * 60 * 1000L

    /** The list and version as one comparable string; the order of [locations] does not matter. */
    fun fingerprint(version: String, locations: List<BannerLocation>): String =
        version + "\n" + locations.sortedBy { it.key }.joinToString("\n") { it.key + "|" + it.label }

    fun isDue(fingerprint: String, state: RegistrationState, nowMs: Long): Boolean =
        fingerprint != state.sent && (state.attemptAtMs <= 0 || nowMs - state.attemptAtMs >= MIN_GAP_MS || nowMs < state.attemptAtMs)

    /** True when [locations] fit what the server accepts (at most 50, valid keys, labels 1..60). */
    fun isValid(locations: List<BannerLocation>): Boolean =
        locations.size in 1..BannerLocations.MAX_KEYS &&
            locations.all { BannerLocations.KEY_REGEX.matches(it.key) && it.label.length in 1..BannerLocations.MAX_LABEL } &&
            locations.map { it.key }.toSet().size == locations.size
}
