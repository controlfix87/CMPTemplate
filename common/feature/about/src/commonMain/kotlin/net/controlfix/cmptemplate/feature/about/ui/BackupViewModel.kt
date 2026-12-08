package net.controlfix.cmptemplate.feature.about.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.domain.SettingsBackupCodec
import net.controlfix.cmptemplate.feature.about.domain.SettingsFiles

enum class BackupNotice { SAVED, RESTORED, NOT_VALID, FAILED }

data class BackupState(val supported: Boolean = false, val notice: BackupNotice? = null)

class BackupViewModel(
    private val files: SettingsFiles,
    private val preferences: UserPreferencesRepository,
    private val localeManager: LocaleManager,
    private val app: AppInfo,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupState(files.supported))
    val state: StateFlow<BackupState> = _state.asStateFlow()

    /** A debug build restores the release build's file and the other way round. */
    private val appId get() = app.id.removeSuffix(".debug")

    fun export() {
        viewModelScope.launch {
            notice(null)
            val text = SettingsBackupCodec.encode(appId, preferences.settings.first(), localeManager.locale.value.code)
            when (files.save("${app.name}-settings.json", text)) {
                true -> notice(BackupNotice.SAVED)
                false -> notice(BackupNotice.FAILED)
                null -> Unit
            }
        }
    }

    fun restore() {
        viewModelScope.launch {
            notice(null)
            val result = files.open(SettingsBackupCodec.MAX_CHARS) ?: return@launch
            val text = result.getOrNull() ?: return@launch notice(BackupNotice.FAILED)
            val backup = SettingsBackupCodec.decode(appId, text) ?: return@launch notice(BackupNotice.NOT_VALID)
            backup.theme?.let { preferences.setThemeMode(it) }
            backup.adLevel?.let { preferences.setAdLevel(it) }
            backup.autoCheckUpdates?.let { preferences.setAutoCheckUpdates(it) }
            notice(BackupNotice.RESTORED)
            // Last: a language change recreates the screen.
            AppLocale.entries.firstOrNull { it.code == backup.language }?.let { localeManager.setLocale(it) }
        }
    }

    private fun notice(notice: BackupNotice?) = _state.update { it.copy(notice = notice) }
}
