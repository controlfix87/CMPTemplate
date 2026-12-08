package net.controlfix.cmptemplate.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import androidx.fragment.app.FragmentActivity
import net.controlfix.cmptemplate.app.backup.AndroidDriveAuth
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import net.controlfix.cmptemplate.core.designsystem.components.FoldingState
import net.controlfix.cmptemplate.core.designsystem.components.LocalFoldingState
import net.controlfix.cmptemplate.core.designsystem.i18n.AndroidAppLocale
import net.controlfix.cmptemplate.app.play.AndroidSettingsFiles
import net.controlfix.cmptemplate.app.play.UpdateFlowLauncher
import org.koin.android.ext.android.inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MainActivity : FragmentActivity() {

    /** False until [App] draws its first real screen; holds the system splash until then. */
    private var firstScreenReady = false

    private val updateFlow: UpdateFlowLauncher by inject()
    private val settingsFiles: AndroidSettingsFiles by inject()
    private val driveAuth: AndroidDriveAuth by inject()

    // Registered while the activity is built, so a result also reaches a recreated one.
    private val updateLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { updateFlow.onResult(it.resultCode) }
    private val createFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { settingsFiles.onResult(it) }
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { settingsFiles.onResult(it) }
    private val driveConsent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { driveAuth.onResult(it) }

    /**
     * Forces this Activity's resources onto the chosen language, so `resources.getString`, date and
     * number formatting -- anything reading `context.resources` rather than Compose's
     * `stringResource()` -- agrees with the UI from the very first frame.
     * [CMPTemplateApplication] does the same for the Application context, which is the one Android
     * re-derives the process locale from.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AndroidAppLocale.wrap(newBase))
    }

    /**
     * Every configuration change makes Android re-derive the locale from the device configuration,
     * overriding the in-app choice. Patch the incoming config *before* `super` so the framework
     * propagates the corrected locale to Compose, which reads it via `LocalConfiguration`.
     *
     * This Activity does not declare `android:configChanges`, so normal recreation is preserved (an
     * explicit template rule) and `attachBaseContext` re-applies the locale on the way back up; the
     * patch here covers the changes the platform delivers without a recreation.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        AndroidAppLocale.patch(newConfig, this)
        super.onConfigurationChanged(newConfig)
    }

    /** Repairs the process locale after anything that reset it while this Activity was not resumed. */
    override fun onResume() {
        super.onResume()
        AndroidAppLocale.reassert(this)
    }

    /** Separating folds (hinge, half-open posture) of this window, for the two-pane layouts. */
    private fun foldingStates(): Flow<FoldingState> {
        val context: Context = this
        return WindowInfoTracker.getOrCreate(context).windowLayoutInfo(context).map { info ->
            val fold = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull { it.isSeparating }
            if (fold == null) {
                FoldingState.None
            } else {
                val b = fold.bounds
                FoldingState(
                    Rect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat()),
                    horizontal = fold.orientation == FoldingFeature.Orientation.HORIZONTAL,
                )
            }
        }
    }

    override fun onDestroy() {
        updateFlow.detach(updateLauncher)
        settingsFiles.detach(createFile)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Official SplashScreen API: must run before super.onCreate(); swaps the launch theme
        // (Theme.CMPTemplate.Starting) for postSplashScreenTheme.
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        updateFlow.attach(updateLauncher)
        settingsFiles.attach(createFile, openFile)
        driveAuth.attach(driveConsent)
        // Keep the splash up while the settings (theme, onboarding) are read, so the first frame is
        // the right screen in the right theme, not an empty background. Checked before every frame
        // on the main thread, so a plain field is enough. Never hold it for network or other slow work.
        // The limit matters: a held splash keeps the window from ever going idle, and a device test, which
        // draws the first screen only after the activity has started, would then wait forever.
        val splashLimit = SystemClock.uptimeMillis() + SPLASH_LIMIT_MS
        splashScreen.setKeepOnScreenCondition { !firstScreenReady && SystemClock.uptimeMillis() < splashLimit }
        enableEdgeToEdge()
        setContent {
            val fold by remember { foldingStates() }.collectAsStateWithLifecycle(FoldingState.None)
            CompositionLocalProvider(LocalFoldingState provides fold) {
                App(onFirstScreenReady = { firstScreenReady = true })
            }
        }
    }

    private companion object {
        const val SPLASH_LIMIT_MS = 3_000L
    }
}
