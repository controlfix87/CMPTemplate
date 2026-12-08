package net.controlfix.cmptemplate.app.backup

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.domain.SettingsBackupCodec
import net.controlfix.cmptemplate.feature.backup.domain.BackupContributor

/**
 * The template's first contributor: the same settings the "Settings backup" file holds (theme, language, ad level,
 * update check), reusing SettingsBackupCodec so both backups agree. Lives in sharedApp (the composition root), so
 * feature:backup never depends on other features. Register: `single { SettingsBackupContributor(...) } bind BackupContributor::class`.
 *
 * Each app adds its own contributors for its real data (DB tables, files). Keep each restore to one transaction.
 */
class SettingsBackupContributor(
    private val preferences: UserPreferencesRepository,
    private val localeManager: LocaleManager,
    private val app: AppInfo,
) : BackupContributor {
    override val key = "settings"
    private val appId get() = app.id.removeSuffix(".debug")

    override suspend fun export(): JsonElement =
        Json.parseToJsonElement(SettingsBackupCodec.encode(appId, preferences.settings.first(), localeManager.locale.value.code))

    override fun accepts(data: JsonElement): Boolean = SettingsBackupCodec.decode(appId, data.toString()) != null

    override suspend fun restore(data: JsonElement) {
        val backup = requireNotNull(SettingsBackupCodec.decode(appId, data.toString()))
        backup.theme?.let { preferences.setThemeMode(it) }
        backup.adLevel?.let { preferences.setAdLevel(it) }
        backup.autoCheckUpdates?.let { preferences.setAutoCheckUpdates(it) }
        // Last: a language change recreates the screen.
        AppLocale.entries.firstOrNull { it.code == backup.language }?.let { localeManager.setLocale(it) }
    }
}
