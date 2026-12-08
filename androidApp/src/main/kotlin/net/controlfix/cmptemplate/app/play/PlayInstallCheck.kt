package net.controlfix.cmptemplate.app.play

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import net.controlfix.cmptemplate.app.billing.GenuineCheck
import net.controlfix.cmptemplate.app.billing.GoogleIntegrity
import net.controlfix.cmptemplate.core.model.GenuineInstallPolicy
import net.controlfix.cmptemplate.core.model.GenuineVerdict
import net.controlfix.cmptemplate.feature.update.domain.InstallCheck

/** The Play listing of this app, for the store buttons. */
fun Context.playListingUrl(): String = "https://play.google.com/store/apps/details?id=" + packageName.removeSuffix(".debug")

fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/**
 * Play only: where [enforced] (release builds), the app runs only when Google Play installed it, its certificate
 * matches the pin, and the server has not refused it. The two local checks need no network.
 */
class PlayInstallCheck(
    private val context: Context,
    private val check: GenuineCheck,
    private val activity: CurrentActivity,
    private val integrity: GoogleIntegrity,
    private val enforced: Boolean,
    private val installedFromPlay: () -> Boolean,
    private val certificatePinned: Boolean,
    private val certificateMatches: () -> Boolean,
    scope: CoroutineScope,
) : InstallCheck {
    private val localInstaller by lazy { installedFromPlay() }
    private val localCertificate by lazy { certificateMatches() }

    private fun genuine(serverRefused: Boolean) = !enforced || GenuineInstallPolicy.decide(
        isReleaseBuild = true,
        installerIsPlay = localInstaller,
        certificatePinned = certificatePinned,
        certificateMatches = localCertificate,
        serverRefusedGenuine = serverRefused,
    ) == GenuineVerdict.GENUINE

    override val genuine: StateFlow<Boolean> =
        check.refused.map { genuine(it) }.stateIn(scope, SharingStarted.Eagerly, genuine(check.refused.value))

    override fun refresh() = check.refreshIfDue()

    /** Play's own "get the licensed app" dialog; where Play cannot show it, the store listing. */
    override fun getGenuine() {
        val toStore = { context.openUrl(context.playListingUrl()) }
        val current = activity.get() ?: return toStore()
        integrity.showLicensedDialog(current, onUnavailable = toStore)
    }
}
