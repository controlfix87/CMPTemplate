package net.controlfix.cmptemplate.app

import android.app.Activity
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.Executor
import net.controlfix.cmptemplate.app.ads.AdsController
import net.controlfix.cmptemplate.app.ads.AdsSdk
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AdConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AdsControllerTest {
    private val calls = mutableListOf<String>()
    private val sdk = object : AdsSdk {
        override fun requestConsent(activity: Activity, onDone: (Boolean, Boolean, Boolean, Boolean) -> Unit) {
            calls += "consent"
            onDone(true, true, false, false)
        }
        override fun canRequestAds(activity: Activity) = false
        override fun showPrivacyOptions(activity: Activity, onDone: (Boolean, Boolean, Boolean) -> Unit) { calls += "privacy" }
        override fun initialize(context: Context, config: AdConfig) { calls += "init ${config.maxRating} child=${config.childDirected}" }
    }
    private val activity = mockk<Activity> { every { applicationContext } returns mockk() }
    private val controller = AdsController(sdk, Executor { it.run() })

    @Test fun `no SDK call before the age screen is answered`() {
        controller.start(activity, AdAudience.NOT_ANSWERED)
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun `a minor gets no consent form and the child configuration`() {
        controller.start(activity, AdAudience.MINOR)
        controller.showPrivacyOptions(activity)
        assertEquals(listOf("init G child=true"), calls)
        assertEquals(false, controller.personalised)
    }

    @Test fun `an adult gets consent first, then one standard start`() {
        controller.start(activity, AdAudience.ADULT)
        controller.start(activity, AdAudience.ADULT)
        assertEquals(listOf("consent", "init T child=false"), calls)
    }
}
