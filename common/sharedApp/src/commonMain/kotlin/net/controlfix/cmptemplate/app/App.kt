package net.controlfix.cmptemplate.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.*
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import net.controlfix.cmptemplate.core.designsystem.CMPTemplateTheme
import net.controlfix.cmptemplate.core.datastore.dataStoreModule
import net.controlfix.cmptemplate.core.designsystem.components.AdsUi
import net.controlfix.cmptemplate.core.designsystem.components.LocalAds
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.network.remoteConfigModule
import net.controlfix.cmptemplate.feature.ads.di.featureAdsModule
import net.controlfix.cmptemplate.feature.ads.ui.AdNetwork
import net.controlfix.cmptemplate.feature.ads.ui.AdSlot
import net.controlfix.cmptemplate.feature.ads.ui.AdsViewModel
import net.controlfix.cmptemplate.feature.ads.ui.AgeScreen
import net.controlfix.cmptemplate.feature.update.di.featureUpdateModule
import net.controlfix.cmptemplate.feature.update.ui.UpdateRequiredScreen
import net.controlfix.cmptemplate.feature.update.ui.openStore
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocaleProvider
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleManager
import net.controlfix.cmptemplate.core.designsystem.i18n.localeModule
import net.controlfix.cmptemplate.core.designsystem.isDark
import net.controlfix.cmptemplate.feature.about.di.featureAboutModule
import net.controlfix.cmptemplate.feature.about.navigation.AboutRoute
import net.controlfix.cmptemplate.feature.about.navigation.aboutEntries
import net.controlfix.cmptemplate.feature.example.di.featureExampleModule
import net.controlfix.cmptemplate.feature.example.navigation.ExampleRoute
import net.controlfix.cmptemplate.feature.example.navigation.exampleEntries
import net.controlfix.cmptemplate.feature.onboarding.di.featureOnboardingModule // [onboarding]
import net.controlfix.cmptemplate.feature.onboarding.navigation.OnboardingRoute // [onboarding]
import net.controlfix.cmptemplate.feature.onboarding.navigation.onboardingEntries // [onboarding]
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

// localeModule() is a platform-specific `fun`, not a `val`, because the language preference has to
// be readable synchronously from Android's attachBaseContext -- before DI or coroutines exist.
// Each host adds one more module: `single { AppInfo(...) }` (see AndroidApplication, desktop Main,
// MainViewController).
val appModules = listOf(
    localeModule(),
    dataStoreModule(),
    module { viewModelOf(::AppViewModel); viewModelOf(::GateViewModel) },
    remoteConfigModule,
    featureUpdateModule,
    featureAdsModule,
    featureExampleModule,
    featureAboutModule,
    featureOnboardingModule, // [onboarding]
)

private val navigationState = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(ExampleRoute.List::class, ExampleRoute.List.serializer())
            subclass(ExampleRoute.Detail::class, ExampleRoute.Detail.serializer())
            subclass(AboutRoute.About::class, AboutRoute.About.serializer())
            subclass(OnboardingRoute::class, OnboardingRoute.serializer()) // [onboarding]
        }
    }
}

/** The app's home destination. Replace with the first real feature's root route. */
private val Home: NavKey = ExampleRoute.List

/**
 * @param onFirstScreenReady called once the settings are read and the real first screen is composed.
 * Android uses it to release the system splash screen (MainActivity); other hosts can ignore it.
 */
@Composable
fun App(onFirstScreenReady: () -> Unit = {}) {
    val localeManager: LocaleManager = koinInject()
    val appViewModel: AppViewModel = koinViewModel()
    val locale by localeManager.locale.collectAsStateWithLifecycle()
    val appState by appViewModel.state.collectAsStateWithLifecycle()
    // One DataStore read at start; until then draw only the background, never a guessed screen
    // (on Android the system splash covers this; desktop and iOS see the plain background).
    val ready = appState as? AppUiState.Ready
    val gateViewModel: GateViewModel = koinViewModel()
    val gate by gateViewModel.state.collectAsStateWithLifecycle()
    // Also asks the server for a newer minimum version, on start and on every return.
    LifecycleResumeEffect(gateViewModel) {
        gateViewModel.onResume()
        onPauseOrDispose { }
    }
    if (ready == null || gate == GateState.Loading) {
        CMPTemplateTheme { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) }
        return
    }
    // Runs after this composition is applied and before it is drawn; repeat calls are harmless.
    SideEffect { onFirstScreenReady() }

    CMPTemplateTheme(darkTheme = ready.theme.isDark()) {
        // The back stack and the entry decorators are hoisted ABOVE AppLocaleProvider deliberately.
        // AppLocaleProvider re-keys its subtree on a language change -- that is what makes
        // already-resolved strings reload -- and anything created inside it is rebuilt from scratch.
        // A `rememberNavBackStack` in there would reset to the start destination (switching language
        // from a detail screen, or from onboarding, would bounce the user back), and the decorators
        // hold the per-entry ViewModel stores and saveable UI state, which would be dropped with it.
        // None of that is language-dependent, so none of it belongs inside. Hoist session-scoped
        // state (login, sockets, in-flight work) the same way; keep only the UI inside.
        // The start destination is read once; rememberNavBackStack keeps (and restores) the stack after.
        val start = if (ready.onboardingDone) Home else OnboardingRoute // [onboarding]
        // val start = Home // without onboarding
        val backStack = rememberNavBackStack(navigationState, start)
        val goBack: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
        val push: (NavKey) -> Unit = { destination -> if (backStack.lastOrNull() != destination) backStack.add(destination) }
        // Add first, then drop the rest: the stack is never empty, not even between two writes.
        val resetTo: (NavKey) -> Unit = { destination -> backStack.add(destination); while (backStack.size > 1) backStack.removeAt(0) }
        // Explicit <NavKey> because these are only being created here, not passed straight into
        // NavDisplay, so there is no argument position left to infer the entry type from.
        val saveableStateDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
        val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()

        // Strings and layout direction both come from this one value, so they cannot disagree.
        AppLocaleProvider(locale) {
            // Order: minimum version, age, then onboarding and the app. A blocked user reaches none of the rest:
            // no screen is composed, so no ad, consent form or banner request starts.
            when (val current = gate) {
                GateState.Loading -> Unit
                is GateState.UpdateRequired -> {
                    val uri = LocalUriHandler.current
                    val info: AppInfo = koinInject()
                    UpdateRequiredScreen(current.current, current.minimum, onUpdate = { openStore(info, uri) })
                }
                is GateState.AskAge -> AgeScreen(current.askedAge, gateViewModel::onAge)
                GateState.Open -> WithAds {
                    NavDisplay(
                        backStack = backStack,
                        onBack = goBack,
                        entryDecorators = listOf(saveableStateDecorator, viewModelStoreDecorator),
                        entryProvider = entryProvider {
                            exampleEntries(
                                onDetail = { id -> push(ExampleRoute.Detail(id)) },
                                onBack = goBack,
                                onAbout = { push(AboutRoute.About) },
                            )
                            aboutEntries(
                                onBack = goBack,
                                // About's ViewModel clears "done" in DataStore, then this navigates.
                                onRunSetupAgain = { resetTo(OnboardingRoute) }, // [onboarding]
                                // onRunSetupAgain = null, // without onboarding
                            )
                            onboardingEntries(onDone = { resetTo(Home) }) // [onboarding]
                        },
                    )
                }
            }
        }
    }
}

/** Provides the ad places to every screen inside, and refreshes the banners on start and on every return. */
@Composable
private fun WithAds(content: @Composable () -> Unit) {
    val viewModel: AdsViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val network: AdNetwork = koinInject()
    val stats: BannerStats = koinInject()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val ads = AdsUi(
        place = { location, modifier -> AdSlot(state, location, network, stats, modifier) },
        privacyChoices = network.privacyChoices(),
    )
    CompositionLocalProvider(LocalAds provides ads, content = content)
}
