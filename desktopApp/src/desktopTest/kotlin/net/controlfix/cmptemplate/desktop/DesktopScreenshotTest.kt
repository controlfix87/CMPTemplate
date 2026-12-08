package net.controlfix.cmptemplate.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import net.controlfix.cmptemplate.app.App
import net.controlfix.cmptemplate.app.appModules
import net.controlfix.cmptemplate.core.designsystem.CMPTemplateTheme
import net.controlfix.cmptemplate.core.datastore.InMemoryUserPreferences
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.model.ThemeMode
import net.controlfix.cmptemplate.core.model.UserSettings
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocaleProvider
import net.controlfix.cmptemplate.core.designsystem.i18n.LocaleStore
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.ui.AboutScreen
import net.controlfix.cmptemplate.feature.about.ui.FeedbackState
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingScreen // [onboarding]
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingState // [onboarding]
import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingStep // [onboarding]
import io.github.takahirom.roborazzi.captureRoboImage
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

private const val DIR = "build/outputs/roborazzi"

/**
 * The same shared screens rendered by Compose Desktop (Skia on the JVM): a desktop window size,
 * no Robolectric. `./gradlew :desktopApp:recordRoborazziDesktop` writes desktopApp/build/outputs/roborazzi/.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopScreenshotTest {
    // In-memory settings and language: a test must never write the developer's real preferences.
    private val preferences = InMemoryUserPreferences(UserSettings(onboardingDone = true))

    @BeforeTest fun koin() {
        val memoryLocale = object : LocaleStore {
            var code: String? = null
            override fun read() = code
            override fun write(code: String) { this.code = code }
        }
        startKoin {
            modules(appModules + desktopHostModule() + openGateFakes + module {
                single<UserPreferencesRepository> { preferences }
                single<LocaleStore> { memoryLocale }
            })
        }
    }

    @AfterTest fun stop() {
        stopKoin()
        java.util.Locale.setDefault(java.util.Locale.ENGLISH)
    }

    @Test fun home() = runDesktopComposeUiTest(width = 1024, height = 760) {
        setContent { App() }
        waitForIdle()
        onRoot().captureRoboImage("$DIR/desktop_home.png")
    }

    @Test fun about() = runDesktopComposeUiTest(width = 1024, height = 900) {
        setContent {
            CMPTemplateTheme(darkTheme = true) {
                AboutScreen(
                    app = AppInfo("net.controlfix.cmptemplate", "CMPTemplate", "1.0.0", "1", "desktop", "desktop"),
                    locale = AppLocale.English, theme = ThemeMode.DARK, feedback = FeedbackState(),
                    onLocale = {}, onTheme = {}, onFeedback = {}, onBack = {},
                    onRunSetupAgain = {}, // [onboarding]
                    // onRunSetupAgain = null, // without onboarding
                )
            }
        }
        waitForIdle()
        onRoot().captureRoboImage("$DIR/desktop_about.png")
    }

    // region onboarding
    @Test fun onboarding() = runDesktopComposeUiTest(width = 1024, height = 760) {
        setContent {
            CMPTemplateTheme(darkTheme = false) {
                AppLocaleProvider(AppLocale.French) {
                    OnboardingScreen(OnboardingState(OnboardingStep.WELCOME, AppLocale.French, ThemeMode.LIGHT)) {}
                }
            }
        }
        waitForIdle()
        onRoot().captureRoboImage("$DIR/desktop_onboarding_welcome.png")
    }
    // endregion onboarding
}
