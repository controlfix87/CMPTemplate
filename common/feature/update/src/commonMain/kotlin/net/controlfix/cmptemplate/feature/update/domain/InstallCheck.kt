package net.controlfix.cmptemplate.feature.update.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether this copy may run at all (Android release builds: only a genuine Google Play install). */
interface InstallCheck {
    val genuine: StateFlow<Boolean>

    /** At start and on every return. Offline or no answer never turns a genuine copy away. */
    fun refresh()

    /** The button of the blocking screen: take the user to the genuine app. */
    fun getGenuine()
}

/** Platforms with nothing to check. */
object TrustedInstall : InstallCheck {
    override val genuine: StateFlow<Boolean> = MutableStateFlow(true)
    override fun refresh() = Unit
    override fun getGenuine() = Unit
}
