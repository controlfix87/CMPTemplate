package net.controlfix.cmptemplate.core.model

/** Whether this running copy is trusted. */
enum class GenuineVerdict { GENUINE, NOT_GENUINE }

/**
 * Decides [GenuineVerdict] from independent, scattered signals, none of which is a single stored
 * flag a patcher could flip inside a release build. Pure Kotlin: every input is a plain value the
 * Android layer already worked out (installer source, a build-time certificate pin, whether this
 * APK's own signing certificate matches it, and any explicit server refusal); this function only
 * combines them, so it is unit-testable with fakes and carries no Android imports.
 *
 * - Enforced only when [isReleaseBuild] is true. Debug and the owner's `internal` build type
 *   always pass: the exemption is decided by Gradle's build type at compile time (`BuildConfig.BUILD_TYPE`),
 *   never by a runtime setting the app could read back and a patched release build could toggle.
 * - [certificatePinned] / [certificateMatches]: the Play App Signing SHA-256 digest the owner puts
 *   into the release build (`signing.certs` Gradle property). Empty pin = not configured yet, never
 *   refuses anyone (see docs/security/HARDENING.md, owner step). A mismatch while a pin is set is
 *   unambiguous: this APK was not produced by Play App Signing, i.e. re-signed.
 * - [installerIsPlay]: Android's own record of which store installed/updated this app. False means
 *   sideloaded or from another store; the app ships only through Google Play.
 * - [serverRefusedGenuine]: an explicit "not genuine" verdict the ControlFix server returned after a
 *   Play Integrity check (`appRecognitionVerdict` UNRECOGNIZED_VERSION with a wrong or missing Play
 *   app-signing certificate). Defaults to false: no server signal (not wired, unreachable, or the
 *   tiered policy's lenient verdicts such as UNEVALUATED) never blocks by itself, only an explicit
 *   refusal does - the same tiered policy used for the "Remove ads" entitlement.
 *
 * None of these checks depends on network reachability (the two that run on every launch are both
 * fully local), so a legitimate user who is offline is never affected by this decision - see
 * docs/security/HARDENING.md "Grace policy".
 */
object GenuineInstallPolicy {
    fun decide(
        isReleaseBuild: Boolean,
        installerIsPlay: Boolean,
        certificatePinned: Boolean,
        certificateMatches: Boolean,
        serverRefusedGenuine: Boolean = false,
    ): GenuineVerdict = when {
        !isReleaseBuild -> GenuineVerdict.GENUINE
        certificatePinned && !certificateMatches -> GenuineVerdict.NOT_GENUINE
        !installerIsPlay -> GenuineVerdict.NOT_GENUINE
        serverRefusedGenuine -> GenuineVerdict.NOT_GENUINE
        else -> GenuineVerdict.GENUINE
    }
}
