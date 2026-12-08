package net.controlfix.cmptemplate.core.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * How a screen shows an ad without depending on the ads feature: the app provides this, features call [AdPlace].
 * Nothing is provided by default, so previews and screenshot tests show no ads.
 */
class AdsUi(
    val place: @Composable (location: String, modifier: Modifier) -> Unit = { _, _ -> },
    /** Non-null when Settings must offer "Ad privacy choices". */
    val privacyChoices: (() -> Unit)? = null,
)

val LocalAds = compositionLocalOf { AdsUi() }

/** One ad place; [location] is a key declared in `BannerLocations`. Takes no space when there is nothing to show. */
@Composable
fun AdPlace(location: String, modifier: Modifier = Modifier) = LocalAds.current.place(location, modifier)
