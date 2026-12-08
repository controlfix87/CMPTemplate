package net.controlfix.cmptemplate.core.model

/** Light/dark choice; [SYSTEM] follows the device until the user picks one. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The user's app-wide settings, as stored by `:common:core:datastore`. */
data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboardingDone: Boolean = false,
    val adLevel: AdLevel = AdLevel.DEFAULT,
    /** Ask the store for a newer version when the app opens. */
    val autoCheckUpdates: Boolean = true,
    /** Anonymous usage statistics: off until the user turns them on, and never for a minor. */
    val shareStats: Boolean = false,
)
