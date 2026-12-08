package net.controlfix.cmptemplate.feature.about.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import net.controlfix.cmptemplate.core.designsystem.components.LocalAppSlots
import net.controlfix.cmptemplate.core.designsystem.components.AdPlace
import net.controlfix.cmptemplate.core.model.BannerLocations
import net.controlfix.cmptemplate.core.designsystem.components.AppIcons
import net.controlfix.cmptemplate.core.designsystem.components.AppMark
import net.controlfix.cmptemplate.core.designsystem.components.ControlFixLogo
import net.controlfix.cmptemplate.core.designsystem.components.Wordmark
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_by
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_privacy
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_terms
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_version
import net.controlfix.cmptemplate.core.designsystem.generated.resources.app_name
import net.controlfix.cmptemplate.core.designsystem.generated.resources.controlfix_logo_on_dark
import net.controlfix.cmptemplate.core.designsystem.generated.resources.controlfix_logo_on_light
import net.controlfix.cmptemplate.core.model.AboutInfo
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.feature.about.ControlFixLinks
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Width / height of the compact ControlFix lockup (brand kit 1200×161); a remote logo is fitted into the same slot. */
private const val LOGO_RATIO = 1200f / 161f

/**
 * About, in a bottom sheet from the "i" in the Settings action bar: mark, name, version, what the
 * app does, privacy policy, "Made by" and the ControlFix logo (taps open the website), website and support e-mail.
 * Bug reports and suggestions go through the feedback menu, not the support address.
 * Texts, logo and links come from the ControlFix RemoteConfig server when the owner set them ([about]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(app: AppInfo, about: AboutInfo?, uriHandler: UriHandler, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("about_sheet"),
    ) {
        AboutSheetContent(app, uriHandler, about)
    }
}

/**
 * The sheet's body, apart from the sheet so screenshot tests can draw it in place. Each field of [about] replaces
 * the built-in one; a missing field (or no [about] at all: offline first start, nothing set) keeps the built-in one.
 */
@Composable
fun AboutSheetContent(app: AppInfo, uriHandler: UriHandler, about: AboutInfo? = null) {
    val colors = MaterialTheme.colorScheme
    val a = about ?: AboutInfo()
    val website = a.website ?: ControlFixLinks.WEBSITE
    val email = a.email ?: ControlFixLinks.SUPPORT_EMAIL
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AdPlace(BannerLocations.ABOUT)
        AppMark(size = 84.dp)
        Wordmark(a.title ?: stringResource(Res.string.app_name))
        a.tagline?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = colors.primary, textAlign = TextAlign.Center, modifier = Modifier.testTag("about_tagline")) }
        Text(stringResource(Res.string.about_version, app.version), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Text(a.body ?: stringResource(Res.string.about_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        TextButton(onClick = { uriHandler.openSafely(a.privacy ?: ControlFixLinks.PRIVACY) }, Modifier.testTag("about_privacy")) {
            Text(a.privacyLabel ?: stringResource(Res.string.about_privacy))
        }
        TextButton(onClick = { uriHandler.openSafely(ControlFixLinks.TERMS) }, Modifier.testTag("about_terms")) {
            Text(stringResource(Res.string.about_terms))
        }
        Text(
            "—  " + (a.madeBy ?: stringResource(Res.string.about_by)) + "  —",
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        // The "Made by" logo (light or dark artwork to match the theme); taps open the website.
        MadeByLogo(
            a,
            Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button) { uriHandler.openSafely(website) }
                .heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 4.dp).testTag("about_controlfix"),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(onClick = { uriHandler.openSafely(website) }, Modifier.testTag("about_website")) {
                Icon(AppIcons.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(a.websiteLabel ?: website.removePrefix("https://").trimEnd('/'), Modifier.padding(start = 8.dp), maxLines = 1)
            }
            // The mailto: link is built here from a checked address, never taken from the server as a link.
            FilledTonalButton(onClick = { uriHandler.openSafely("mailto:$email") }, Modifier.testTag("about_support")) {
                Icon(AppIcons.Mail, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(a.emailLabel ?: email, Modifier.padding(start = 8.dp), maxLines = 1)
            }
        }
        LocalAppSlots.current.aboutExtra()
    }
}

/**
 * The owner's "Made by" logo from the config server, in a fixed slot so nothing jumps while it loads. The
 * built-in ControlFix logo is the placeholder, the error image (offline, bad image) and the logo when none is set.
 * Coil caches the picture on disk, so it also shows offline after the first load.
 */
@Composable
private fun MadeByLogo(about: AboutInfo, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val url = about.logo(dark)
    if (url == null) {
        ControlFixLogo(modifier)
        return
    }
    val builtIn = painterResource(if (dark) Res.drawable.controlfix_logo_on_dark else Res.drawable.controlfix_logo_on_light)
    AsyncImage(
        model = url,
        contentDescription = about.logoAlt ?: "ControlFix",
        placeholder = builtIn,
        error = builtIn,
        fallback = builtIn,
        contentScale = ContentScale.Fit,
        modifier = modifier.widthIn(max = 200.dp).fillMaxWidth().aspectRatio(LOGO_RATIO),
    )
}
