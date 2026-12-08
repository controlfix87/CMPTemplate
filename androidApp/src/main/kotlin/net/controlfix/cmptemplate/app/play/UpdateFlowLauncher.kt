package net.controlfix.cmptemplate.app.play

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest

/**
 * The visible activity's launcher for Google Play's update screens (In-App Updates needs one). A Koin
 * singleton, attached and detached by [MainActivity]; the result code goes to the callback given to [launch].
 */
class UpdateFlowLauncher {
    @Volatile private var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
    @Volatile private var pending: ((Int) -> Unit)? = null

    fun attach(launcher: ActivityResultLauncher<IntentSenderRequest>) { this.launcher = launcher }

    fun detach(launcher: ActivityResultLauncher<IntentSenderRequest>) { if (this.launcher === launcher) this.launcher = null }

    /** The activity's result callback. */
    fun onResult(resultCode: Int) { pending?.invoke(resultCode) }

    /** Runs [start] with the attached launcher; [onResult] receives the dialog's result code. Null when no activity is showing. */
    fun <T> launch(onResult: (Int) -> Unit, start: (ActivityResultLauncher<IntentSenderRequest>) -> T): T? {
        val l = launcher ?: return null
        pending = onResult
        return start(l)
    }
}
