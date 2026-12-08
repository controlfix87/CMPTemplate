package net.controlfix.cmptemplate.core.model

/** Where an update of the app itself stands. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object Available : UpdateState
    data class Downloading(val progress: Float) : UpdateState

    /** Downloaded and waiting for the user: installing restarts the app. */
    data object Downloaded : UpdateState

    /** This copy was not installed from the store, so the store cannot update it. */
    data object NotFromStore : UpdateState
    data class Failed(val cancelled: Boolean) : UpdateState
}
