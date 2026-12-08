package net.controlfix.cmptemplate.app.ads

import android.app.Activity
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AdConfig
import net.controlfix.cmptemplate.core.model.AdMode
import net.controlfix.cmptemplate.core.model.AgeGate

/**
 * The only caller of Google's ads SDKs. The age gate is the first line of [start]:
 * - not answered: no call of any kind;
 * - a minor: no consent form, child-directed and under-age-of-consent tags and max rating G set before MobileAds
 *   starts, every request non-personalised;
 * - an adult: Google's consent form (UMP) where the law requires it, then the SDK (max rating T).
 * The mode is fixed for the process once ads started.
 */
class AdsController(
    private val sdk: AdsSdk,
    private val background: Executor = Executor { Thread(it).start() },
) {
    private val started = AtomicBoolean(false)
    private val initialized = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    private val _privacyOptionsRequired = MutableStateFlow(false)
    private var mode = AdMode.NONE

    /** False unless consent allows personalised ads (never for a minor); requests then carry npa=1. */
    @Volatile
    var personalised = false
        private set

    /** True once the SDK is up and ads may be requested. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    fun start(activity: Activity, audience: AdAudience) {
        if (AgeGate.adMode(audience) == AdMode.NONE) return // FIRST: not answered = no SDK call
        if (!started.compareAndSet(false, true)) return
        if (mode == AdMode.NONE) mode = AgeGate.adMode(audience)
        if (!AgeGate.consentFormAllowed(mode)) {
            personalised = false
            initialize(activity, AgeGate.adConfig(mode) ?: return)
            return
        }
        sdk.requestConsent(activity) { canRequestAds, personalisedAds, optionsRequired, failed ->
            onConsent(activity, canRequestAds, personalisedAds, optionsRequired)
            // Offline, or no consent message set up in AdMob: the next ad place asks again.
            if (failed) started.set(false)
        }
        // A consent from an earlier session lets ads start right away.
        if (sdk.canRequestAds(activity)) initialize(activity, AdConfig.ADULT)
    }

    fun showPrivacyOptions(activity: Activity) {
        if (mode != AdMode.STANDARD) return
        sdk.showPrivacyOptions(activity) { canRequestAds, personalisedAds, optionsRequired ->
            onConsent(activity, canRequestAds, personalisedAds, optionsRequired)
        }
    }

    private fun onConsent(activity: Activity, canRequestAds: Boolean, personalisedAds: Boolean, optionsRequired: Boolean) {
        _privacyOptionsRequired.value = optionsRequired
        personalised = personalisedAds
        if (canRequestAds) initialize(activity, AdConfig.ADULT)
    }

    private fun initialize(activity: Activity, config: AdConfig) {
        if (!initialized.compareAndSet(false, true)) return
        val context = activity.applicationContext
        background.execute {
            sdk.initialize(context, config)
            _ready.value = true
        }
    }
}
