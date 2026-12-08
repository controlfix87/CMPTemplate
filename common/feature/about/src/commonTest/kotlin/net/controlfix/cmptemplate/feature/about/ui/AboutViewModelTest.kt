package net.controlfix.cmptemplate.feature.about.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.test
import net.controlfix.cmptemplate.core.datastore.InMemoryUserPreferences
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleStore
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.model.AboutInfo
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.domain.AboutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class MemoryStore : LocaleStore {
    var code: String? = null
    override fun read() = code
    override fun write(code: String) { this.code = code }
}

/** Cached content per language; records what was refreshed. */
private class FakeAboutRepository : AboutRepository {
    val cached = MutableStateFlow(mapOf("en" to AboutInfo(body = "Remote EN"), "he" to AboutInfo(body = "מרוחק")))
    val refreshed = mutableListOf<String>()
    override fun about(lang: String): Flow<AboutInfo?> = cached.map { it[lang] }
    override suspend fun refresh(lang: String, force: Boolean) { refreshed += lang }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModelTest {
    private val repo = FakeAboutRepository()
    private val stores = mutableListOf<ViewModelStore>()
    private val app = AppInfo("com.example.app", "Example", "1", "1", "test", "android")

    @BeforeTest fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @AfterTest fun tearDown() { stores.forEach { it.clear() }; stores.clear(); Dispatchers.resetMain() }

    private val locales = LocaleManager(MemoryStore())

    private fun model(saved: SavedStateHandle = SavedStateHandle()): AboutViewModel {
        val store = ViewModelStore().also { stores.add(it) }
        val vm = viewModelFactory {
            initializer { AboutViewModel(app, locales, InMemoryUserPreferences(), saved, repo) }
        }
        return ViewModelProvider.create(store, vm)[AboutViewModel::class]
    }

    @Test fun `category defaults to language and follows selection`() = runTest {
        val vm = model()
        vm.state.test {
            assertEquals(SettingsCategory.Language, expectMostRecentItem().category)
            vm.onAction(AboutAction.SelectCategory(SettingsCategory.Theme))
            assertEquals(SettingsCategory.Theme, expectMostRecentItem().category)
        }
    }

    @Test fun `selected category is restored from saved state`() = runTest {
        val saved = SavedStateHandle()
        model(saved).onAction(AboutAction.SelectCategory(SettingsCategory.Theme))
        model(SavedStateHandle(mapOf("settings_category" to saved.get<String>("settings_category")))).state.test {
            assertEquals(SettingsCategory.Theme, expectMostRecentItem().category)
        }
    }

    @Test fun `remote About content follows the app language and is refreshed per language`() = runTest {
        locales.setLocale(AppLocale.English)
        val vm = model()
        vm.state.test {
            assertEquals("Remote EN", expectMostRecentItem().about?.body)
            vm.onAction(AboutAction.SetLocale(AppLocale.Hebrew))
            assertEquals("מרוחק", expectMostRecentItem().about?.body)
            vm.onAction(AboutAction.AboutShown)
            vm.onAction(AboutAction.SetLocale(AppLocale.French))
            assertEquals(null, expectMostRecentItem().about) // nothing cached in French: the built-in texts
        }
        assertEquals(listOf("en", "he", "he", "fr"), repo.refreshed)
    }
}
