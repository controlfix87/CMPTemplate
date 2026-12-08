package net.controlfix.cmptemplate.feature.about.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import net.controlfix.cmptemplate.core.model.AdLevel
import net.controlfix.cmptemplate.core.model.ThemeMode
import net.controlfix.cmptemplate.core.model.UserSettings

/** The settings a backup carries. A null value was missing or unknown: the current one stays. */
data class BackupContent(val theme: ThemeMode?, val adLevel: AdLevel?, val autoCheckUpdates: Boolean?, val language: String?)

/**
 * The backup file: plain JSON, only preferences. Never the age answer, ad removal, the install id or the statistics
 * choice (consent is given on the device, not restored from a file). Anyone can write such a file, so every value is
 * checked on the way in. Add encryption before putting anything private here.
 */
object SettingsBackupCodec {
    const val MAX_CHARS = 16 * 1024
    private const val VERSION = 1

    fun encode(appId: String, settings: UserSettings, language: String): String = buildJsonObject {
        put("app", appId)
        put("version", VERSION)
        put("theme", settings.themeMode.name)
        put("adLevel", settings.adLevel.name)
        put("autoCheckUpdates", settings.autoCheckUpdates)
        put("language", language)
    }.toString()

    /** Null when the text is not a backup of this app. */
    fun decode(appId: String, text: String): BackupContent? {
        if (text.length > MAX_CHARS) return null
        val json = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        fun value(name: String) = json[name] as? JsonPrimitive
        fun string(name: String) = value(name)?.takeIf { it.isString }?.contentOrNull
        if (string("app") != appId || value("version")?.intOrNull != VERSION) return null
        return BackupContent(
            theme = ThemeMode.entries.firstOrNull { it.name == string("theme") },
            adLevel = AdLevel.entries.firstOrNull { it.name == string("adLevel") },
            autoCheckUpdates = value("autoCheckUpdates")?.booleanOrNull,
            language = string("language"),
        )
    }
}
