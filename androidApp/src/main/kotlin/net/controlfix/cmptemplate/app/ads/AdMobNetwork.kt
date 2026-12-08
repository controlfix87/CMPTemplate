package net.controlfix.cmptemplate.app.ads

import android.os.Bundle
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.feature.ads.ui.AdNetwork

/** AdMob adaptive banners. Composed only where the age gate allows an ad and the owner did not remove the place. */
class AdMobNetwork(private val ads: AdsController, private val unit: String) : AdNetwork {
    @Composable
    override fun Banner(audience: AdAudience, modifier: Modifier) {
        val activity = LocalActivity.current
        LaunchedEffect(activity, audience) { activity?.let { ads.start(it, audience) } }
        val ready by ads.ready.collectAsStateWithLifecycle()
        BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val context = LocalContext.current
            val width = maxWidth.value.toInt().coerceAtLeast(32)
            val size = remember(width) { AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, width) }
            // The frame keeps the banner's height while it loads, so the layout never jumps.
            Box(Modifier.fillMaxWidth().height(size.height.dp), contentAlignment = Alignment.Center) {
                if (ready) BannerView(size)
            }
        }
    }

    @Composable
    private fun BannerView(size: AdSize) {
        val context = LocalContext.current
        val view = remember(size) {
            AdView(context).apply {
                setAdSize(size)
                adUnitId = unit
            }
        }
        DisposableEffect(view) {
            view.loadAd(bannerRequest(ads.personalised))
            onDispose { view.destroy() }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { view.pause() }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { view.resume() }
        key(view) { AndroidView(factory = { view }) }
    }

    @Composable
    override fun privacyChoices(): (() -> Unit)? {
        val required by ads.privacyOptionsRequired.collectAsStateWithLifecycle()
        val activity = LocalActivity.current ?: return null
        return if (required) ({ ads.showPrivacyOptions(activity) }) else null
    }
}

/** Without consent for personalised ads (never for a minor) the request carries npa=1. */
internal fun bannerRequest(personalised: Boolean): AdRequest = AdRequest.Builder().apply {
    if (!personalised) addNetworkExtrasBundle(AdMobAdapter::class.java, Bundle().apply { putString("npa", "1") })
}.build()
