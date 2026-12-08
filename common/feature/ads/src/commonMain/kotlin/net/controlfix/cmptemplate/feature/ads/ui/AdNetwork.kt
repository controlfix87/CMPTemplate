package net.controlfix.cmptemplate.feature.ads.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import net.controlfix.cmptemplate.core.model.AdAudience

/**
 * The platform's ad network, the fallback of a place with no banner of the owner's. It is composed only where the
 * age gate allows an ad and the owner did not remove the place, so an implementation starts its SDK from here and nowhere else.
 */
interface AdNetwork {
    @Composable
    fun Banner(audience: AdAudience, modifier: Modifier)

    /** Non-null when the law requires an "Ad privacy choices" entry in Settings (adults in the EEA/UK). */
    @Composable
    fun privacyChoices(): (() -> Unit)?
}

/** No ad network (iOS and desktop until one is added): only the owner's banners show. */
object NoAdNetwork : AdNetwork {
    @Composable
    override fun Banner(audience: AdAudience, modifier: Modifier) = Unit

    @Composable
    override fun privacyChoices(): (() -> Unit)? = null
}
