package net.controlfix.cmptemplate.feature.update.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import net.controlfix.cmptemplate.core.model.UpdateState

/** The store's own updater (Google Play In-App Updates on Android). */
interface AppUpdater {
    /** False hides the Updates card and banner. */
    val supported: Boolean
    val state: StateFlow<UpdateState>

    /** [automatic] checks (app start) stay quiet when there is nothing to offer. */
    fun check(automatic: Boolean = false)

    /** Every time the app comes to the front: finds a finished download or an urgent update left half done. */
    fun resume()
    fun update()

    /** Installs the downloaded update; the app restarts. */
    fun restart()
    fun openStore()
}

/** No store updater (iOS and desktop). */
object NoUpdater : AppUpdater {
    override val supported = false
    override val state: StateFlow<UpdateState> = MutableStateFlow(UpdateState.Idle)
    override fun check(automatic: Boolean) = Unit
    override fun resume() = Unit
    override fun update() = Unit
    override fun restart() = Unit
    override fun openStore() = Unit
}
