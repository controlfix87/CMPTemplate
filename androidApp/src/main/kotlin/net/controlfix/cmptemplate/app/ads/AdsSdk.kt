package net.controlfix.cmptemplate.app.ads

import android.app.Activity
import android.content.Context
import net.controlfix.cmptemplate.core.model.AdConfig
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Every static call into Google's ads SDKs (UMP consent and MobileAds), behind one port so tests can prove that
 * nothing reaches them before the age screen is answered ([AdsController] is the only caller).
 */
interface AdsSdk {
    /**
     * UMP: update the consent information and show the form where the law requires it. [onDone] gets the resolved
     * state; `failed` = the check failed (offline, no consent message set up in AdMob), so the next ad place asks again.
     */
    fun requestConsent(activity: Activity, onDone: (canRequestAds: Boolean, personalised: Boolean, optionsRequired: Boolean, failed: Boolean) -> Unit)

    /** A consent from an earlier session lets ads start right away. */
    fun canRequestAds(activity: Activity): Boolean

    /** Settings, "Ad privacy choices" (adults only). */
    fun showPrivacyOptions(activity: Activity, onDone: (canRequestAds: Boolean, personalised: Boolean, optionsRequired: Boolean) -> Unit)

    /** Sets the request configuration ([config]: child tags and the content rating) and only then starts MobileAds. Blocking. */
    fun initialize(context: Context, config: AdConfig)
}

/** The production [AdsSdk]. [testDevice]: debug builds mark the emulator as a test device. */
class GoogleAdsSdk(private val testDevice: Boolean) : AdsSdk {
    override fun requestConsent(activity: Activity, onDone: (Boolean, Boolean, Boolean, Boolean) -> Unit) {
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            { UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { consent.report(failed = false, onDone) } },
            // Ads only if an earlier answer allows them (canRequestAds).
            { consent.report(failed = true, onDone) },
        )
    }

    override fun canRequestAds(activity: Activity): Boolean = UserMessagingPlatform.getConsentInformation(activity).canRequestAds()

    override fun showPrivacyOptions(activity: Activity, onDone: (Boolean, Boolean, Boolean) -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            UserMessagingPlatform.getConsentInformation(activity).report(failed = false) { can, personalised, options, _ -> onDone(can, personalised, options) }
        }
    }

    private fun ConsentInformation.report(failed: Boolean, onDone: (Boolean, Boolean, Boolean, Boolean) -> Unit) = onDone(
        canRequestAds(),
        consentStatus == ConsentInformation.ConsentStatus.NOT_REQUIRED || consentStatus == ConsentInformation.ConsentStatus.OBTAINED,
        privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED,
        failed,
    )

    override fun initialize(context: Context, config: AdConfig) {
        MobileAds.setRequestConfiguration(requestConfiguration(config, testDevice))
        MobileAds.initialize(context) {}
    }
}

/** [config] as Google's request configuration: the child tags and the content rating. */
internal fun requestConfiguration(config: AdConfig, testDevice: Boolean): RequestConfiguration =
    RequestConfiguration.Builder()
        .setTagForChildDirectedTreatment(
            if (config.childDirected) RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_TRUE else RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED,
        )
        .setTagForUnderAgeOfConsent(
            if (config.childDirected) RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_TRUE else RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_UNSPECIFIED,
        )
        .setMaxAdContentRating(if (config.maxRating == "G") RequestConfiguration.MAX_AD_CONTENT_RATING_G else RequestConfiguration.MAX_AD_CONTENT_RATING_T)
        .apply { if (testDevice) setTestDeviceIds(listOf(AdRequest.DEVICE_ID_EMULATOR)) }
        .build()
