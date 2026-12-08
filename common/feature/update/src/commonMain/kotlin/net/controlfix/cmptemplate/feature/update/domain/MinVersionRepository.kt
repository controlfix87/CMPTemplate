package net.controlfix.cmptemplate.feature.update.domain

import kotlinx.coroutines.flow.StateFlow
import net.controlfix.cmptemplate.core.model.VersionGate

/**
 * The owner's minimum version for this app. [gate] is null only until the cached answer is read from a local file
 * (milliseconds): the splash stays up for that and never waits for the network. Every doubt lets the user in.
 */
interface MinVersionRepository {
    val gate: StateFlow<VersionGate?>

    /** Decides from the cached answer. */
    suspend fun load()

    /** Asks the server, at most every 30 minutes while allowed and every minute while blocked. */
    suspend fun refreshIfStale()
}
