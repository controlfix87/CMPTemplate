package net.controlfix.cmptemplate.app.play

import net.controlfix.cmptemplate.core.model.UpdateState
import net.controlfix.cmptemplate.feature.update.domain.AppUpdater
import android.app.Activity
import android.content.Context
import android.os.Build
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Releases marked with this in-app update priority or higher (0 to 5) use Play's full-screen flow. */
private const val URGENT_PRIORITY = 4

/** Google Play has no update for an app it did not install (sideloaded or debug copies). */
fun Context.installedFromPlay(): Boolean = runCatching {
    @Suppress("DEPRECATION")
    val installer = if (Build.VERSION.SDK_INT >= 30) packageManager.getInstallSourceInfo(packageName).installingPackageName
    else packageManager.getInstallerPackageName(packageName)
    installer == "com.android.vending"
}.getOrDefault(false)

/**
 * Google Play In-App Updates. An ordinary update uses the flexible flow: it downloads while the app
 * is used and is installed only when the owner asks (installing restarts the app). An urgent one uses the immediate, full-screen flow. All calls come from the main thread.
 */
class PlayUpdater(
    private val manager: AppUpdateManager,
    private val fromPlay: () -> Boolean,
    private val listingUrl: String,
    private val openUrl: (String) -> Unit,
    private val flow: UpdateFlowLauncher,
) : AppUpdater {
    override val supported = true
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    override val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val listener = InstallStateUpdatedListener { s ->
        when (s.installStatus()) {
            InstallStatus.PENDING, InstallStatus.DOWNLOADING -> {
                val total = s.totalBytesToDownload()
                _state.value = UpdateState.Downloading(if (total > 0) s.bytesDownloaded().toFloat() / total else 0f)
            }
            InstallStatus.DOWNLOADED -> _state.value = UpdateState.Downloaded
            InstallStatus.CANCELED -> _state.value = UpdateState.Failed(cancelled = true)
            InstallStatus.FAILED -> _state.value = UpdateState.Failed(cancelled = false)
            else -> Unit
        }
    }

    init {
        manager.registerListener(listener)
    }

    override fun check(automatic: Boolean) {
        if (!automatic) _state.value = UpdateState.Checking
        query(automatic)
    }

    private fun query(automatic: Boolean) {
        if (!fromPlay()) {
            if (!automatic) _state.value = UpdateState.NotFromStore
            return
        }
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (pickUp(info)) return@addOnSuccessListener
                val type = typeFor(info)
                _state.value = when {
                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && type != null -> UpdateState.Available
                    automatic -> UpdateState.Idle
                    else -> UpdateState.UpToDate
                }
                // An urgent release is offered at once, without waiting for a tap.
                if (automatic && _state.value == UpdateState.Available && info.updatePriority() >= URGENT_PRIORITY && type == AppUpdateType.IMMEDIATE) {
                    start(info, type)
                }
            }
            // An automatic check stays silent and keeps what is already known.
            .addOnFailureListener { if (!automatic) _state.value = UpdateState.Failed(cancelled = false) }
    }

    /** An update already under way: downloaded, downloading, or an immediate one that was left. */
    private fun pickUp(info: AppUpdateInfo): Boolean = when {
        info.installStatus() == InstallStatus.DOWNLOADED -> { _state.value = UpdateState.Downloaded; true }
        // Accepted and waiting to start counts as downloading too: it must not be taken for an immediate update.
        info.installStatus() == InstallStatus.DOWNLOADING || info.installStatus() == InstallStatus.PENDING -> {
            if (_state.value !is UpdateState.Downloading) _state.value = UpdateState.Downloading(0f)
            true
        }
        info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> { _state.value = UpdateState.Available; start(info, AppUpdateType.IMMEDIATE); true }
        else -> false
    }

    override fun resume() {
        if (!fromPlay()) return
        manager.appUpdateInfo.addOnSuccessListener { pickUp(it) }
    }

    private fun typeFor(info: AppUpdateInfo): Int? {
        val order = if (info.updatePriority() >= URGENT_PRIORITY) listOf(AppUpdateType.IMMEDIATE, AppUpdateType.FLEXIBLE)
        else listOf(AppUpdateType.FLEXIBLE, AppUpdateType.IMMEDIATE)
        return order.firstOrNull { info.isUpdateTypeAllowed(it) }
    }

    override fun update() {
        // An AppUpdateInfo can start one flow only: ask for a new one every time.
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (pickUp(info)) return@addOnSuccessListener
                val type = typeFor(info)
                if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE || type == null) _state.value = UpdateState.UpToDate
                else if (!start(info, type)) openStore()
            }
            .addOnFailureListener { _state.value = UpdateState.Failed(cancelled = false) }
    }

    /** False when there is no activity to show Play's screen on. */
    private fun start(info: AppUpdateInfo, type: Int): Boolean {
        val started = flow.launch(
            onResult = { code -> if (code != Activity.RESULT_OK) _state.value = UpdateState.Failed(cancelled = code == Activity.RESULT_CANCELED) },
        ) { launcher ->
            runCatching { manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build()) }.getOrDefault(false)
        } ?: return false
        if (!started) _state.value = UpdateState.Failed(cancelled = false)
        return true
    }

    override fun restart() { manager.completeUpdate() }

    override fun openStore() = openUrl(listingUrl)
}
