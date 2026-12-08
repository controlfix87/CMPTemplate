package net.controlfix.cmptemplate.feature.about.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.model.AboutInfo
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.model.ThemeMode
import net.controlfix.cmptemplate.feature.about.domain.AboutRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The settings groups; on wide windows they are the left-hand list, each with its own content pane. */
enum class SettingsCategory { Language, Theme }

data class AboutUiState(
    val app: AppInfo,
    val locale: AppLocale,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val category: SettingsCategory = SettingsCategory.Language,
    /** The About sheet's content from the config server in the app's language; null = the built-in texts. */
    val about: AboutInfo? = null,
)

sealed interface AboutAction {
    data class SetLocale(val locale: AppLocale) : AboutAction
    data class SetTheme(val mode: ThemeMode) : AboutAction
    /** Two-pane: which category the right-hand pane shows. */
    data class SelectCategory(val category: SettingsCategory) : AboutAction
    /** Clears "onboarding done"; the caller then navigates to onboarding. */
    data object RunSetupAgain : AboutAction
    /** The About sheet opened: ask the config server for fresh content (at most every 30 minutes). */
    data object AboutShown : AboutAction
}

@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModel(
    app: AppInfo,
    private val localeManager: LocaleManager,
    private val preferences: UserPreferencesRepository,
    private val savedStateHandle: SavedStateHandle,
    private val aboutRepository: AboutRepository,
) : ViewModel() {
    // Kept in the ViewModel and its SavedStateHandle: rotation, folding, resizes and process death
    // keep the selected category.
    private val category = savedStateHandle.getStateFlow(CATEGORY_KEY, SettingsCategory.Language.name)
        .map { name -> SettingsCategory.entries.firstOrNull { it.name == name } ?: SettingsCategory.Language }

    private val language = localeManager.locale.map { it.code }.distinctUntilChanged()

    // The cached remote content of the app's language (switches with the language); null until it is read.
    private val about = language.flatMapLatest { aboutRepository.about(it).onStart { emit(null) } }

    val state: StateFlow<AboutUiState> = combine(localeManager.locale, preferences.settings, category, about) { locale, settings, selected, remote ->
        AboutUiState(app, locale, settings.themeMode, selected, remote)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AboutUiState(app, localeManager.locale.value, category = SettingsCategory.entries.firstOrNull { it.name == savedStateHandle.get<String>(CATEGORY_KEY) } ?: SettingsCategory.Language))

    init {
        // On open and on every language change (the cache keeps one copy per language).
        viewModelScope.launch { language.collect { aboutRepository.refresh(it) } }
    }

    fun onAction(action: AboutAction) {
        when (action) {
            is AboutAction.SetLocale -> localeManager.setLocale(action.locale)
            is AboutAction.SelectCategory -> savedStateHandle[CATEGORY_KEY] = action.category.name
            is AboutAction.SetTheme -> viewModelScope.launch { preferences.setThemeMode(action.mode) }
            AboutAction.RunSetupAgain -> viewModelScope.launch { preferences.setOnboardingDone(false) }
            AboutAction.AboutShown -> viewModelScope.launch { aboutRepository.refresh(localeManager.locale.value.code) }
        }
    }

    private companion object {
        const val CATEGORY_KEY = "settings_category"
    }
}
