package net.controlfix.cmptemplate.feature.about.domain

/** The platform's file picker, for the settings backup. */
interface SettingsFiles {
    /** False hides the backup section. */
    val supported: Boolean

    /** Asks where to save [content]; null = the user closed the picker. */
    suspend fun save(suggestedName: String, content: String): Boolean?

    /** Asks for a file and returns its text, at most [maxChars]; null = the user closed the picker. */
    suspend fun open(maxChars: Int): Result<String>?
}

/** No file picker (iOS and desktop). */
object NoSettingsFiles : SettingsFiles {
    override val supported = false
    override suspend fun save(suggestedName: String, content: String): Boolean? = null
    override suspend fun open(maxChars: Int): Result<String>? = null
}
