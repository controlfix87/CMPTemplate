package net.controlfix.cmptemplate.feature.about.domain

import net.controlfix.cmptemplate.core.model.AboutInfo
import kotlinx.coroutines.flow.Flow

/** The About sheet's remote content: the cached copy at once, a fresh one from the config server when due. */
interface AboutRepository {
    /** The last accepted content for [lang] (`he`, not `iw`); null = none yet (the sheet shows its built-in texts). */
    fun about(lang: String): Flow<AboutInfo?>

    /** Asks the server, at most every 30 minutes per language unless [force]. Silent on failure. */
    suspend fun refresh(lang: String, force: Boolean = false)
}
