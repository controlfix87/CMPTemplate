package net.controlfix.cmptemplate.core.model

// Minimum app version (skill app-min-version). Pure Kotlin (KMP commonMain OK).
// The owner sets one minimum per app in the ControlFix-RemoteConfig admin UI; below it the app shows only the
// blocking "Update required" screen, right after the splash. Every doubt lets the user in: no minimum, an unreadable
// minimum or an unreadable own version never block (a wrong block locks out paying users; a missed one costs nothing).

/** Dotted numeric versions, the same rule as the server (MIN_VER_RE): 1 to 4 parts of at most 6 digits. */
object AppVersion {
    private val CORE = Regex("""^\d{1,6}(\.\d{1,6}){0,3}""")
    private val EXACT = Regex("""^\d{1,6}(\.\d{1,6}){0,3}$""")

    /** The numeric start of a versionName: "1.4.2-debug" -> "1.4.2", "2.10 (beta)" -> "2.10", "dev" -> null. */
    fun core(versionName: String): String? = CORE.find(versionName.trim())?.value

    /** True only for exactly "1", "1.4", "1.4.2", "1.4.2.7" (what the server stores). */
    fun isValid(version: String): Boolean = EXACT.matches(version)

    /** Numeric, part by part; missing parts are 0 ("1.10" > "1.9", "1.4" == "1.4.0"). Both must be [isValid]. */
    fun compare(a: String, b: String): Int {
        val x = a.split('.').map(String::toInt)
        val y = b.split('.').map(String::toInt)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }
}

sealed interface VersionGate {
    /** Use the app as usual. */
    data object Allowed : VersionGate

    /** Show only the "Update required" screen. [current] is the numeric core of the installed version. */
    data class Blocked(val current: String, val minVersion: String) : VersionGate
}

object MinVersionGate {
    /** [versionName] = BuildConfig.VERSION_NAME (suffixes are ignored); [minVersion] = the owner's minimum, or null. */
    fun decide(versionName: String, minVersion: String?): VersionGate {
        if (minVersion == null || !AppVersion.isValid(minVersion)) return VersionGate.Allowed
        val current = AppVersion.core(versionName) ?: return VersionGate.Allowed
        return if (AppVersion.compare(current, minVersion) < 0) VersionGate.Blocked(current, minVersion) else VersionGate.Allowed
    }
}
