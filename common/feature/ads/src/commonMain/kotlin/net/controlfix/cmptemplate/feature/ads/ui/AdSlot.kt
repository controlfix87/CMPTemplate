package net.controlfix.cmptemplate.feature.ads.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil3.compose.AsyncImage
import net.controlfix.cmptemplate.core.designsystem.components.ContentMaxWidth
import net.controlfix.cmptemplate.core.model.AdMode
import net.controlfix.cmptemplate.core.model.AdVisibility
import net.controlfix.cmptemplate.core.model.AgeGate
import net.controlfix.cmptemplate.core.model.BannerLocations
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.model.BannerVisit
import net.controlfix.cmptemplate.core.model.PromoBanner

/** The owner's banners may reach minors too, but only ones marked "Suitable for all ages" (AgeGate.ownBannerAllowed). */
private const val OWN_BANNERS_FOR_NON_ADULTS = true

/**
 * No ad by default: AdMob fills a place only where the server lists it (`admob`). Set to false for the older
 * behaviour, where every place without an owner banner shows AdMob unless the owner removed it.
 */
private const val ADMOB_ONLY_WHERE_SERVER_SAYS = true

/** What an ad place draws now. */
sealed interface PlaceContent {
    /** Nothing: no frame, no space. */
    data object None : PlaceContent
    data class Own(val banner: PromoBanner) : PlaceContent
    data object Network : PlaceContent
}

/**
 * The age gate comes first: not answered = nothing; a minor = one place per screen. Then the user's own choice (ad
 * level, or ads removed). Then the owner's live banner
 * (for a minor only one allowed for all ages), else the ad network where the server allows it.
 */
fun placeContent(location: String, state: AdsState): PlaceContent {
    val mode = AgeGate.adMode(state.audience)
    if (mode == AdMode.NONE) return PlaceContent.None
    if (mode == AdMode.CHILD_SAFE && location !in BannerLocations.ONE_PER_SCREEN) return PlaceContent.None
    if (state.adFree.loading || !AdVisibility.shows(state.level, state.adFree.supporter, location)) return PlaceContent.None
    val own = state.placements.banners.firstOrNull {
        it.location == location && AgeGate.ownBannerAllowed(state.audience, OWN_BANNERS_FOR_NON_ADULTS, it.allAges, it.link)
    }
    val network = location !in state.placements.removed && (!ADMOB_ONLY_WHERE_SERVER_SAYS || location in state.placements.admob)
    return when {
        own != null -> PlaceContent.Own(own)
        network -> PlaceContent.Network
        else -> PlaceContent.None
    }
}

/** The one ad component of a place; [location] is a key from `BannerLocations`. */
@Composable
fun AdSlot(state: AdsState, location: String, network: AdNetwork, stats: BannerStats, modifier: Modifier = Modifier) {
    when (val content = placeContent(location, state)) {
        PlaceContent.None -> Unit
        PlaceContent.Network -> network.Banner(state.audience, modifier)
        is PlaceContent.Own -> OwnBanner(content.banner, stats, modifier)
    }
}

/** The owner's banner: image, title and text on its colour. A tap opens the link in the external browser. */
@Composable
fun OwnBanner(banner: PromoBanner, stats: BannerStats, modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    // One view per screen visit; leaving the app and coming back is a new visit.
    val visit = remember { BannerVisit() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { visit.reset() }
    LifecycleResumeEffect(banner.id, banner.location) {
        if (visit.firstView(banner)) stats.recordView(banner)
        onPauseOrDispose { }
    }
    val background = remember(banner.color) { banner.color?.let(::parseColor) }
    val colors = CardDefaults.cardColors(
        containerColor = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = background?.let { if (it.luminance() < 0.4f) Color.White else Color.Black } ?: MaterialTheme.colorScheme.onSurface,
    )
    val sized = modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().testTag("ad_${banner.location}")
    val link = banner.link
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            banner.image?.let {
                AsyncImage(it, contentDescription = banner.title.ifEmpty { null }, Modifier.fillMaxWidth().heightIn(max = 160.dp), contentScale = ContentScale.Fit)
            }
            if (banner.title.isNotEmpty()) {
                Text(banner.title, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            }
            if (banner.text.isNotEmpty()) {
                Text(banner.text, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
    }
    if (link == null) {
        Card(sized, colors = colors) { body() }
    } else {
        Card(onClick = { stats.recordTap(banner); runCatching { uri.openUri(link) } }, modifier = sized, colors = colors) { body() }
    }
}

/** "#RRGGBB" or "#RRGGBBAA". */
private fun parseColor(hex: String): Color? = runCatching {
    val rgb = hex.substring(1, 7).toLong(16)
    val alpha = if (hex.length == 9) hex.substring(7).toLong(16) else 0xFF
    Color(((alpha shl 24) or rgb).toInt())
}.getOrNull()
