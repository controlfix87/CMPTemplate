package net.controlfix.cmptemplate.app.play

import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import net.controlfix.cmptemplate.core.model.UpdateState
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The update flows against Google's FakeAppUpdateManager. */
@RunWith(AndroidJUnit4::class)
// A plain Application: the real one starts the whole app.
@Config(sdk = [36], application = android.app.Application::class)
class PlayUpdaterTest {
    private val play = FakeAppUpdateManager(RuntimeEnvironment.getApplication())
    private val launcher = UpdateFlowLauncher().also {
        it.attach(object : ActivityResultLauncher<IntentSenderRequest>() {
            override fun launch(input: IntentSenderRequest, options: ActivityOptionsCompat?) = Unit
            override fun unregister() = Unit
            override val contract: ActivityResultContract<IntentSenderRequest, *> = ActivityResultContracts.StartIntentSenderForResult()
        })
    }

    private fun updater(fromPlay: Boolean = true) =
        PlayUpdater(play, { fromPlay }, "https://play.google.com/x", openUrl = {}, flow = launcher)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test fun downloadWaitsForTheUserBeforeInstalling() {
        play.setUpdateAvailable(2)
        val u = updater()
        u.check(); idle()
        assertEquals(UpdateState.Available, u.state.value)
        u.update(); idle()
        play.userAcceptsUpdate(); play.downloadStarts(); play.downloadCompletes(); idle()
        assertEquals(UpdateState.Downloaded, u.state.value)
        assertFalse("installed without being asked", play.isInstallSplashScreenVisible)
        u.restart(); idle()
        assertTrue(play.isInstallSplashScreenVisible)
    }

    @Test fun aFinishedDownloadIsFoundOnResume() {
        play.setUpdateAvailable(2)
        updater().apply { update() }; idle()
        play.userAcceptsUpdate(); play.downloadStarts(); play.downloadCompletes(); idle()
        val later = updater()
        later.resume(); idle()
        assertEquals(UpdateState.Downloaded, later.state.value)
    }

    @Test fun anAcceptedDownloadNotStartedYetIsNotTakenForAnImmediateUpdate() {
        play.setUpdateAvailable(2)
        updater().apply { update() }; idle()
        play.userAcceptsUpdate(); idle()
        val later = updater()
        later.resume(); idle()
        assertEquals(UpdateState.Downloading(0f), later.state.value)
        assertFalse(play.isImmediateFlowVisible)
    }

    @Test fun anUrgentReleaseOpensTheFullScreenFlowByItself() {
        play.setUpdateAvailable(2)
        play.setUpdatePriority(5)
        updater().check(automatic = true); idle()
        assertTrue(play.isImmediateFlowVisible)
    }

    @Test fun nothingNewAndNotFromPlay() {
        val u = updater()
        u.check(); idle()
        assertEquals(UpdateState.UpToDate, u.state.value)
        val side = updater(fromPlay = false)
        side.check(automatic = true); idle()
        assertEquals(UpdateState.Idle, side.state.value)
        side.check(); idle()
        assertEquals(UpdateState.NotFromStore, side.state.value)
    }
}
