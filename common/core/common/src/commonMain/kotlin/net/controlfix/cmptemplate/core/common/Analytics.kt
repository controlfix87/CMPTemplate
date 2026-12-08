package net.controlfix.cmptemplate.core.common

/**
 * Anonymous usage statistics. Collection is off until the app turns it on, and it is on only for an adult (age
 * screen) who switched "Share anonymous usage statistics" on. Never send names, content or anything typed.
 */
interface Analytics {
    /** False when this build has nowhere to send them. */
    val available: Boolean
    fun setEnabled(enabled: Boolean)
}

object NoAnalytics : Analytics {
    override val available = false
    override fun setEnabled(enabled: Boolean) = Unit
}
