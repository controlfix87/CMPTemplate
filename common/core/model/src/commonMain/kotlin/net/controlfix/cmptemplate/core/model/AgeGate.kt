package net.controlfix.cmptemplate.core.model

// The age gate: which ads a user may see. Pure Kotlin (KMP commonMain), no clock, no Android.
// Rule: only a user who says they are at least the ads age (18; see [AgeOfMajority]) gets standard AdMob (consent form, personalised if consented). The screen asks ONE question, "are you
// N or older?" (N = [AgeOfMajority.forCountries] = 18); the exact age is never asked or stored. A user below N (or an old
// stored "prefer not to say") gets CHILD-SAFE AdMob only: child-directed + under-age-of-consent tags, max rating G, non-personalised, no consent form, no advertising
// ID. An install that has not answered yet: no SDK call at all (the blocking age screen is up). No exceptions, no
// override, no debug switch in release.

/** What the age screen recorded. Kept on the device only, never sent anywhere. */
sealed interface AgeAnswer {
    /** "[asked] or older", where [asked] is the age the screen named (the ads age of the device's countries then). */
    data class AtLeast(val asked: Int) : AgeAnswer

    /** "Younger than" the age the screen named. Final: it does not turn into an adult by itself. */
    data object Below : AgeAnswer

    /** LEGACY, read only (screens up to 2026-12-01 asked month and year): the screen never produces it any more.
     *  Birth month ([month] 1..12) and year; still ages into an adult by [AgeGate.isAdult]. */
    data class Born(val year: Int, val month: Int) : AgeAnswer

    /** LEGACY, read only ("Prefer not to say" no longer exists). Treated like a minor (child-safe ads). */
    data object Declined : AgeAnswer
}

/** Who the user is for ads, worked out again on every start. */
enum class AdAudience {
    /** Adult in every country the device points to: standard AdMob (consent rules as before). */
    ADULT,

    /** Under the age of majority: child-safe ads only. */
    MINOR,

    /** Stored "prefer not to say" from an older screen: same as [MINOR] for ads, counted apart. */
    NO_AGE,

    /** No answer stored yet (fresh install, or first start after the update): no ads SDK at all. */
    NOT_ANSWERED,
}

/** How the ads SDK may run for this process. Fixed once ads have started (the next start re-evaluates). */
enum class AdMode {
    /** No consent form, no MobileAds call, no ad request, no ad frame. */
    NONE,

    /** No consent form; RequestConfiguration child-directed TRUE, under-age-of-consent TRUE, max rating G, set before
     *  MobileAds.initialize; every request npa=1; banners only, one per screen, no mediation. */
    CHILD_SAFE,

    /** Adults: consent form (UMP) where required, then MobileAds; max rating T; tags unspecified. */
    STANDARD,
}

/** What the controller hands to the SDK port before MobileAds.initialize. */
data class AdConfig(val childDirected: Boolean, val maxRating: String) {
    companion object {
        /** Values of RequestConfiguration.MAX_AD_CONTENT_RATING_G / _T. */
        val CHILD = AdConfig(childDirected = true, maxRating = "G")
        val ADULT = AdConfig(childDirected = false, maxRating = "T")
    }
}

/** A calendar day, so this file needs no date library (the caller reads its own clock in the user's time zone). */
data class Day(val year: Int, val month: Int, val day: Int)

object AgeGate {
    /** Oldest age a legacy [AgeAnswer.Born] may claim. */
    const val MAX_AGE = 120

    /** The age the screen asks about: the ads age of the countries the device points to ([AgeOfMajority]). */
    fun askedAge(countries: Collection<String?>): Int = AgeOfMajority.forCountries(countries)

    /**
     * LEGACY [AgeAnswer.Born] only. Months are the finest unit the old screen asked for, so the user's birthday may be any day of the birth month.
     * Adult only from the 1st of the month AFTER the birth month, [majority] years later: someone born in
     * November 2008 is an adult (at 18) from 1 December 2026, never earlier. Errs to minor, never to adult.
     */
    fun isAdult(born: AgeAnswer.Born, today: Day, majority: Int): Boolean {
        if (born.month !in 1..12 || born.year > today.year || today.year - born.year > MAX_AGE) return false
        val adultFrom = born.year * 12 + (born.month - 1) + 1 + majority * 12 // month index of the first adult month
        return today.year * 12 + (today.month - 1) >= adultFrom
    }

    /** [answer] null = the age screen has not been answered yet. [countries] = every ISO 3166-1 code the device gives. */
    fun audience(answer: AgeAnswer?, today: Day, countries: Collection<String?>): AdAudience = when (answer) {
        null -> AdAudience.NOT_ANSWERED
        AgeAnswer.Declined -> AdAudience.NO_AGE
        AgeAnswer.Below -> AdAudience.MINOR
        // Adult only while the device's ads age is not higher than the age that was asked (a move to a country with
        // a higher age, or a SIM from one, turns "18 or older" into child-safe again).
        is AgeAnswer.AtLeast -> if (AgeOfMajority.forCountries(countries) <= answer.asked) AdAudience.ADULT else AdAudience.MINOR
        is AgeAnswer.Born -> if (isAdult(answer, today, AgeOfMajority.forCountries(countries))) AdAudience.ADULT else AdAudience.MINOR
    }

    /** Owner's choice (2026-11-29): minors get child-safe AdMob. false = minors and no-age users get no AdMob at all. */
    const val MINORS_GET_CHILD_SAFE_ADS = true

    /** The one switch for AdMob, its consent form (UMP) and every ad request. */
    fun adMode(audience: AdAudience): AdMode = when (audience) {
        AdAudience.ADULT -> AdMode.STANDARD
        AdAudience.MINOR, AdAudience.NO_AGE -> if (MINORS_GET_CHILD_SAFE_ADS) AdMode.CHILD_SAFE else AdMode.NONE
        AdAudience.NOT_ANSWERED -> AdMode.NONE
    }

    /** SDK configuration for a mode; null = do not touch the SDK. */
    fun adConfig(mode: AdMode): AdConfig? = when (mode) {
        AdMode.NONE -> null
        AdMode.CHILD_SAFE -> AdConfig.CHILD
        AdMode.STANDARD -> AdConfig.ADULT
    }

    /** The consent form (UMP) runs for adults only. */
    fun consentFormAllowed(mode: AdMode): Boolean = mode == AdMode.STANDARD

    /**
     * The owner's own banners (remote-banners) for minors and users without an age: only when the app enables
     * [ownBannersForNonAdults] AND the banner itself is marked for all ages by the owner (`allAges` in the banners
     * answer; the server allows that mark only with a Google Play listing link or none). Adults see every owner banner.
     */
    fun ownBannerAllowed(audience: AdAudience, ownBannersForNonAdults: Boolean, bannerForAllAges: Boolean, link: String? = null): Boolean =
        audience == AdAudience.ADULT || (ownBannersForNonAdults && bannerForAllAges && (link.isNullOrEmpty() || PLAY_LISTING.matches(link)))

    /** The only link a banner shown to a non-adult may have (same rule as the server). */
    val PLAY_LISTING = Regex("^https://play\\.google\\.com/store/apps/details\\?id=[A-Za-z0-9._]{1,150}(&[A-Za-z0-9=._-]{1,100})?$")

    /** "Remove ads" and "Ad privacy choices" are offered to adults only (no purchases pushed at minors). */
    fun removeAdsOffered(audience: AdAudience): Boolean = audience == AdAudience.ADULT

    /** Tier of the anonymous daily `/v1/ping`: minor and no-age win over a purchase; null = send nothing yet. */
    fun pingTier(audience: AdAudience, adFree: Boolean): String? = when (audience) {
        AdAudience.MINOR -> "minor"
        AdAudience.NO_AGE -> "noage"
        AdAudience.ADULT -> if (adFree) "adfree" else "ads"
        AdAudience.NOT_ANSWERED -> null
    }
}

/**
 * The ads age per country: 18 everywhere (owner's decision 2026-12-02). Every ads rule that matters here (Google's own
 * policy for under-18s, EU DSA Art. 28, UK AADC, US state laws, Brazil, India) draws the line at 18; this is about ads,
 * not alcohol, so the 19-21 "age of majority" of a few countries and states is NOT used. The table is kept as the one
 * place to add a country ONLY if a law about ads or personal data really needs a higher age there; it is empty now.
 * Several country signals (SIM, network, locale): the highest of them. Sources: remote-banners/references/minors-and-ads.md.
 */
object AgeOfMajority {
    const val DEFAULT = 18

    /** Countries with a higher ads age than [DEFAULT]. Empty on purpose. */
    val NOT_18: Map<String, Int> = emptyMap()

    val UNKNOWN_COUNTRY: Int = (NOT_18.values + DEFAULT).max()

    private val ISO = Regex("^[A-Za-z]{2}$")

    fun forCountry(code: String?): Int? = code?.trim()?.takeIf(ISO::matches)?.uppercase()?.let { NOT_18[it] ?: DEFAULT }

    fun forCountries(codes: Collection<String?>): Int = codes.mapNotNull(::forCountry).maxOrNull() ?: UNKNOWN_COUNTRY
}
