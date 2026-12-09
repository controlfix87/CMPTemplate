package net.controlfix.cmptemplate.app.screenshots

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.controlfix.cmptemplate.app.App
import net.controlfix.cmptemplate.app.androidHostModule
import net.controlfix.cmptemplate.app.appModules
import net.controlfix.cmptemplate.app.openGateFakes
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.model.PromoBanner
import net.controlfix.cmptemplate.core.designsystem.components.AppSlots
import net.controlfix.cmptemplate.core.designsystem.components.LocalAppSlots
import net.controlfix.cmptemplate.core.model.AdFreeState
import net.controlfix.cmptemplate.core.model.UpdateState
import net.controlfix.cmptemplate.feature.ads.ui.AdsSettings
import net.controlfix.cmptemplate.feature.ads.ui.AdsState
import net.controlfix.cmptemplate.feature.ads.ui.AgeScreen
import net.controlfix.cmptemplate.feature.ads.ui.RemoveAdsContent
import net.controlfix.cmptemplate.feature.ads.ui.SupporterCelebrationContent
import net.controlfix.cmptemplate.feature.onboarding.ui.FeatureTour // [onboarding]
import net.controlfix.cmptemplate.feature.update.ui.NotGenuineScreen
import net.controlfix.cmptemplate.feature.update.ui.UpdateBanner
import net.controlfix.cmptemplate.feature.update.ui.UpdateCard
import net.controlfix.cmptemplate.feature.update.ui.UpdateUiState
import net.controlfix.cmptemplate.feature.ads.ui.OwnBanner
import net.controlfix.cmptemplate.feature.update.ui.UpdateRequiredScreen
import net.controlfix.cmptemplate.core.designsystem.CMPTemplateTheme
import net.controlfix.cmptemplate.core.datastore.InMemoryUserPreferences
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.model.ThemeMode
import net.controlfix.cmptemplate.core.model.UserSettings
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocaleProvider
import net.controlfix.cmptemplate.core.model.AppInfo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Density
import net.controlfix.cmptemplate.core.designsystem.components.FoldingState
import net.controlfix.cmptemplate.core.designsystem.components.LocalFoldingState
import net.controlfix.cmptemplate.feature.about.ui.AboutScreen
import net.controlfix.cmptemplate.feature.about.ui.AboutSheetContent
import net.controlfix.cmptemplate.feature.about.ui.BackupState
import net.controlfix.cmptemplate.core.model.AboutInfo
import net.controlfix.cmptemplate.feature.about.ui.FeedbackDialog
import net.controlfix.cmptemplate.feature.about.ui.FeedbackState
import net.controlfix.cmptemplate.feature.about.ui.SettingsCategory
import net.controlfix.cmptemplate.feature.example.ui.ExampleScreen
import net.controlfix.cmptemplate.feature.example.ui.ExampleState
import net.controlfix.cmptemplate.core.model.ExampleItem
import android.os.Looper
import org.robolectric.Shadows.shadowOf
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingScreen // [onboarding]
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingState // [onboarding]
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingStep // [onboarding]
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A phone in portrait and the Galaxy Z Fold's inner screen (GameController sizes). */
private const val PHONE = "w411dp-h891dp-xxhdpi"
private const val FOLD = "w882dp-h736dp-land-xhdpi"
// Fold inner screen (portrait, ~w673dp-h841dp) and a landscape tablet: both are two-pane widths.
private const val FOLD_INNER = "w673dp-h841dp-xhdpi"
private const val TABLET = "w1280dp-h800dp-land-xhdpi"
private const val DIR = "build/outputs/roborazzi"

/**
 * Shared screens drawn on the JVM, no phone needed: `./gradlew :androidApp:recordRoborazziDebug`
 * writes them to androidApp/build/outputs/roborazzi/, `verifyRoborazziDebug` compares against the
 * last recording. Screens are stateless (state in, callbacks out), so each shot sets its state
 * directly. GameController's screenshot tests found light-on-light text, overlapping buttons and
 * landscape overflow that no unit test saw: look at the images after every UI change.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// A plain Application: the real one starts Koin itself, and Robolectric makes one per test.
@Config(sdk = [36], qualifiers = PHONE, application = Application::class)
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = AppInfo("net.controlfix.cmptemplate", "CMPTemplate", "1.0.0", "1", "android/debug", "android")

    @Before fun koin() {
        startKoin {
            val context = ApplicationProvider.getApplicationContext<Application>()
            androidContext(context)
            // In-memory settings, onboarding already done: Home is the start screen.
            modules(appModules + androidHostModule(context) + openGateFakes + module {
                single<UserPreferencesRepository> { InMemoryUserPreferences(UserSettings(onboardingDone = true)) }
            })
        }
    }

    @After fun stop() {
        stopKoin()
        // AppLocaleProvider sets the process default; keep the next test on English.
        java.util.Locale.setDefault(java.util.Locale.ENGLISH)
    }

    private fun shot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent { CMPTemplateTheme(darkTheme = dark) { content() } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$DIR/$name.png")
    }

    @Test fun home() {
        compose.setContent { App() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$DIR/home_phone.png")
    }

    // region onboarding
    @Test fun onboardingSteps() {
        // setContent may run once per test: switch the step through state instead.
        var step by mutableStateOf(OnboardingStep.WELCOME)
        compose.setContent {
            CMPTemplateTheme(darkTheme = true) { OnboardingScreen(OnboardingState(step, AppLocale.English, ThemeMode.SYSTEM)) {} }
        }
        for (s in OnboardingStep.entries) {
            compose.runOnIdle { step = s }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("$DIR/onboarding_${s.ordinal + 1}_${s.name.lowercase()}.png")
        }
    }

    @Test fun onboardingHebrewLight() = shot("onboarding_welcome_he_light", dark = false) {
        // Through AppLocaleProvider, as in the app: Hebrew strings AND right-to-left layout.
        AppLocaleProvider(AppLocale.Hebrew) {
            OnboardingScreen(OnboardingState(OnboardingStep.WELCOME, AppLocale.Hebrew, ThemeMode.LIGHT)) {}
        }
    }

    @Test fun onboardingAmharicLight() = shot("onboarding_welcome_am_light", dark = false) {
        // Ethiopic script: the brand font has no glyphs, so this proves the system fallback draws them (no boxes).
        AppLocaleProvider(AppLocale.Amharic) {
            OnboardingScreen(OnboardingState(OnboardingStep.WELCOME, AppLocale.Amharic, ThemeMode.LIGHT)) {}
        }
    }

    @Test @Config(qualifiers = FOLD) fun onboardingFold() = shot("onboarding_welcome_fold") {
        OnboardingScreen(OnboardingState(OnboardingStep.WELCOME, AppLocale.English, ThemeMode.DARK)) {}
    }
    // endregion onboarding

    // region gates and ads
    @Test fun updateRequired() = shot("update_required_dark") { UpdateRequiredScreen("1.0", "2.0", onUpdate = {}) }

    @Test fun updateRequiredHebrew() = shot("update_required_he_light", dark = false) {
        AppLocaleProvider(AppLocale.Hebrew) { UpdateRequiredScreen("1.0", "2.0", onUpdate = {}) }
    }

    @Test fun ageScreen() = shot("age_dark") { AgeScreen(18, onAnswer = {}) }

    @Test fun ageScreenHebrew() = shot("age_he_light", dark = false) {
        AppLocaleProvider(AppLocale.Hebrew) { AgeScreen(18, onAnswer = {}) }
    }

    @Test fun ownBanner() = shot("own_banner_light", dark = false) {
        val stats = object : BannerStats {
            override fun recordView(banner: PromoBanner) = Unit
            override fun recordTap(banner: PromoBanner) = Unit
        }
        OwnBanner(PromoBanner("1", "settings.top", "Try ControlBar", "Another app from ControlFix.", null, "https://controlfix.net", "#101D33"), stats)
    }
    // endregion gates and ads

    @Test fun about() = shot("about_dark") { AboutContent() }

    @Test fun aboutLight() = shot("about_light", dark = false) { AboutContent() }

    @Test @Config(qualifiers = FOLD) fun aboutFold() = shot("about_fold") { AboutContent() }

    @Test fun aboutSheet() = shot("about_sheet_dark") { InSheet { AboutSheetContent(app, LocalUriHandler.current) } }

    @Test fun aboutSheetLight() = shot("about_sheet_light", dark = false) { InSheet { AboutSheetContent(app, LocalUriHandler.current) } }

    // Content set by the owner on the config server (GET /v1/about): replaces the built-in texts field by field.
    @Test fun aboutSheetRemote() = shot("about_sheet_remote_light", dark = false) { InSheet { AboutSheetContent(app, LocalUriHandler.current, remoteAbout(english = true)) } }

    @Test fun aboutSheetRemoteHebrew() = shot("about_sheet_remote_he_dark") {
        AppLocaleProvider(AppLocale.Hebrew) { InSheet { AboutSheetContent(app, LocalUriHandler.current, remoteAbout(english = false)) } }
    }

    // The feedback popup is a dialog window: capture the whole screen, not the compose root.
    @Test fun feedbackSuggestion() = dialogShot("feedback_suggestion_dark") {
        FeedbackDialog(bug = false, crashAt = null, onSend = {}, onDismiss = {})
    }

    @Test fun feedbackBugLight() = dialogShot("feedback_bug_light", dark = false) {
        FeedbackDialog(bug = true, crashAt = 1_790_000_000_000L, onSend = {}, onDismiss = {})
    }

    @Test fun feedbackBugHebrew() = dialogShot("feedback_bug_he_dark") {
        AppLocaleProvider(AppLocale.Hebrew) { FeedbackDialog(bug = true, crashAt = null, onSend = {}, onDismiss = {}) }
    }

    // Why not waitForIdle(): the dialog's window takes focus, which focuses its first text field,
    // and a focused field runs an endless cursor-blink animation. The compose test clock treats a
    // running animation as "busy", so waitForIdle() timed out ("Compose did not get idle"). With
    // the clock paused we step it by hand: enough frames to compose and lay out the dialog window.
    @OptIn(ExperimentalRoborazziApi::class)
    private fun dialogShot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        // Activity.setContent: the rule's setContent would wait for idle, which the cursor blink prevents.
        compose.activity.setContent { CMPTemplateTheme(darkTheme = dark) { content() } }
        shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(1_000)
        shadowOf(Looper.getMainLooper()).idle()
        captureScreenRoboImage("$DIR/$name.png")
    }

    // region two-pane (Example list + detail, settings categories, onboarding welcome)
    private val items = (1..8).map { ExampleItem("$it", "Sample $it") }

    @Test @Config(qualifiers = FOLD_INNER) fun exampleTwoPaneFold() = shot("example_two_pane_fold") {
        ExampleScreen(ExampleState(items = items, isLoading = false, selectedId = "2"), onAction = {}, onDetail = {})
    }

    @Test @Config(qualifiers = TABLET) fun exampleTwoPaneTablet() = shot("example_two_pane_tablet") {
        ExampleScreen(ExampleState(items = items, isLoading = false, selectedId = "3"), onAction = {}, onDetail = {})
    }

    @Test @Config(qualifiers = TABLET) fun exampleTwoPaneTabletNoSelection() = shot("example_two_pane_tablet_empty", dark = false) {
        ExampleScreen(ExampleState(items = items, isLoading = false), onAction = {}, onDetail = {})
    }

    @Test @Config(qualifiers = FOLD_INNER) fun aboutTwoPaneFold() = shot("about_two_pane_fold") { AboutContent() }

    @Test @Config(qualifiers = TABLET) fun aboutTwoPaneTablet() = shot("about_two_pane_tablet") { AboutContent(SettingsCategory.Theme) }

    // region onboarding
    @Test @Config(qualifiers = TABLET) fun onboardingTablet() = shot("onboarding_welcome_tablet") {
        OnboardingScreen(OnboardingState(OnboardingStep.WELCOME, AppLocale.English, ThemeMode.DARK)) {}
    }
    // endregion onboarding

    // A separating vertical hinge (book posture) in the middle of the Fold inner screen (xhdpi: 2px per dp).
    @Test @Config(qualifiers = FOLD_INNER) fun exampleTwoPaneFoldHinge() = shot("example_two_pane_fold_hinge") {
        CompositionLocalProvider(LocalFoldingState provides FoldingState(Rect(656f, 0f, 690f, 1682f))) {
            ExampleScreen(ExampleState(items = items, isLoading = false, selectedId = "2"), onAction = {}, onDetail = {})
        }
    }

    // Tabletop posture: horizontal hinge, list above and detail below.
    @Test @Config(qualifiers = FOLD_INNER) fun exampleTwoPaneTabletop() = shot("example_two_pane_tabletop") {
        CompositionLocalProvider(LocalFoldingState provides FoldingState(Rect(0f, 830f, 1346f, 850f), horizontal = true)) {
            ExampleScreen(ExampleState(items = items, isLoading = false, selectedId = "2"), onAction = {}, onDetail = {})
        }
    }
    // endregion two-pane

    // region 200% font scale
    private fun large(content: @Composable () -> Unit): @Composable () -> Unit = {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale = 2f)) { content() }
    }

    @Test fun exampleFont200() = shot("example_font200", content = large {
        ExampleScreen(ExampleState(items = items, isLoading = false), onAction = {}, onDetail = {})
    })

    // region onboarding
    @Test fun onboardingFont200() = shot("onboarding_welcome_font200", content = large {
        OnboardingScreen(OnboardingState(OnboardingStep.WELCOME, AppLocale.English, ThemeMode.DARK)) {}
    })
    // endregion onboarding

    @Test @Config(qualifiers = FOLD_INNER) fun exampleTwoPaneFont200() = shot("example_two_pane_fold_font200", content = large {
        ExampleScreen(ExampleState(items = items, isLoading = false, selectedId = "2"), onAction = {}, onDetail = {})
    })

    @Test fun aboutFont200() = shot("about_font200", content = large { AboutContent() })
    // endregion font scale

    // region remove ads, updates, Play-only gate, tour, backup
    private val adFree = AdFreeState(
        supported = true,
        prices = mapOf("donate_1" to "$0.99", "donate_2" to "$1.99", "donate_3" to "$2.99", "donate_5" to "$4.99"),
        installId = "00000000-0000-0000-0000-000000000000",
    )

    /** Settings with every feature card the app adds to it. */
    @Composable
    private fun SettingsWithFeatures() {
        val slots = AppSlots(
            settingsUpdates = { UpdateCard(UpdateUiState(supported = true, update = UpdateState.Available), {}, {}, {}, {}, {}) },
            settingsAds = { AdsSettings(AdsState(adFree = adFree), onLevel = {}, onRemoveAds = {}) },
        )
        CompositionLocalProvider(LocalAppSlots provides slots) { AboutContent(backup = BackupState(supported = true)) }
    }

    // Tall enough to show the cards below the language and theme choices.
    @Test @Config(qualifiers = "w411dp-h1900dp-xhdpi") fun settingsFeatures() = shot("settings_features_dark") { SettingsWithFeatures() }

    @Test @Config(qualifiers = "w411dp-h1900dp-xhdpi") fun settingsFeaturesHebrew() = shot("settings_features_he_light", dark = false) {
        AppLocaleProvider(AppLocale.Hebrew) { SettingsWithFeatures() }
    }

    @Composable
    private fun RemoveAdsInSheet() = InSheet { RemoveAdsContent(adFree, onBuy = {}, onRetry = {}, onClose = {}) }

    @Test fun removeAds() = shot("remove_ads_light", dark = false) { RemoveAdsInSheet() }

    @Test fun removeAdsHebrew() = shot("remove_ads_he_dark") { AppLocaleProvider(AppLocale.Hebrew) { RemoveAdsInSheet() } }

    @Test fun supporterCelebration() = shot("supporter_dark") { SupporterCelebrationContent(onDismiss = {}) }

    @Test fun updateBanner() = shot("update_banner_light", dark = false) {
        UpdateBanner(UpdateUiState(supported = true, update = UpdateState.Downloaded), onUpdate = {}, onRestart = {})
    }

    @Test fun notGenuine() = shot("not_genuine_dark") { NotGenuineScreen(onGetGenuine = {}) }

    @Test fun notGenuineHebrew() = shot("not_genuine_he_light", dark = false) {
        AppLocaleProvider(AppLocale.Hebrew) { NotGenuineScreen(onGetGenuine = {}) }
    }

    @Test fun featureTour() = shot("tour_dark") { FeatureTour(onDone = {}) } // [onboarding]

    @Test fun featureTourHebrew() = shot("tour_he_light", dark = false) { AppLocaleProvider(AppLocale.Hebrew) { FeatureTour(onDone = {}) } } // [onboarding]
    // endregion

    /** Content as it sits in its bottom sheet. */
    @Composable
    private fun InSheet(content: @Composable () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, content = content)

    private fun remoteAbout(english: Boolean) = if (english) {
        AboutInfo(tagline = "Tech • Mobile • Web • Server", body = "Locks distracting apps until you are done. Changed on the server, no update needed.", madeBy = "Made by", websiteLabel = "Our website", emailLabel = "Write to us")
    } else {
        AboutInfo(tagline = "Tech • Mobile • Web • Server", body = "נועלת אפליקציות מסיחות עד שתסיימו. הטקסט הזה הגיע מהשרת, בלי עדכון.", madeBy = "נוצר על ידי", websiteLabel = "האתר שלנו", emailLabel = "כתבו לנו", privacyLabel = "פרטיות")
    }

    @Composable
    private fun AboutContent(category: SettingsCategory = SettingsCategory.Language, backup: BackupState = BackupState()) = AboutScreen(
        category = category,
        backup = backup,
        app = app, locale = AppLocale.English, theme = ThemeMode.SYSTEM, feedback = FeedbackState(),
        onLocale = {}, onTheme = {}, onFeedback = {}, onBack = {},
        onRunSetupAgain = {}, // [onboarding]
        // onRunSetupAgain = null, // without onboarding
    )
}
