package net.controlfix.cmptemplate.core.model

/** How many ads the user wants, chosen in Settings (all three are free). The age gate and the server still apply. */
enum class AdLevel {
    /** Every ad place the app declares. */
    NORMAL,

    /** Only the bottom places ([AdVisibility.FEW_PLACES]). */
    FEW,

    /** No ad anywhere, so no ad SDK and no consent form either. */
    OFF,
    ;

    companion object {
        val DEFAULT = NORMAL

        fun fromSaved(name: String?): AdLevel = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** Which places show. The one place for every ad-level check. */
object AdVisibility {
    /** What "Few" keeps: set this to the app's main places. */
    val FEW_PLACES = BannerLocations.ONE_PER_SCREEN

    /** A purchase or VIP grant ([adFree]) wins over the chosen [level]. */
    fun shows(level: AdLevel, adFree: Boolean, location: String): Boolean = !adFree && when (level) {
        AdLevel.NORMAL -> true
        AdLevel.FEW -> location in FEW_PLACES
        AdLevel.OFF -> false
    }
}
