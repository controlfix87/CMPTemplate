package net.controlfix.cmptemplate.feature.update.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.controlfix.cmptemplate.core.designsystem.components.AppMark
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_required_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_required_button
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_required_title
import net.controlfix.cmptemplate.core.model.AppInfo
import org.jetbrains.compose.resources.stringResource

/** The app's numeric App Store id, for the iOS "Update" button. Set it before the first iOS release. */
const val IOS_APP_STORE_ID = ""

/** Opens the store page of this app: Play (market://, then https) or the App Store. */
fun openStore(app: AppInfo, uri: UriHandler) {
    val id = app.id.removeSuffix(".debug")
    val links = if (app.platform == "ios") {
        listOf(if (IOS_APP_STORE_ID.isEmpty()) "https://apps.apple.com/" else "https://apps.apple.com/app/id$IOS_APP_STORE_ID")
    } else {
        listOf("market://details?id=$id", "https://play.google.com/store/apps/details?id=$id")
    }
    links.firstOrNull { runCatching { uri.openUri(it) }.isSuccess }
}

/** First-strong isolates, so "1.4.2" keeps its order inside right-to-left text. */
private fun isolate(version: String) = "⁨$version⁩"

/**
 * Shown right after the splash INSTEAD of everything else (age screen, onboarding, ads, main screen) while the
 * installed version is below the owner's minimum. No ads, no skip; system back leaves the app. One button.
 */
@Composable
fun UpdateRequiredScreen(current: String, minimum: String, onUpdate: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp).testTag("update_required"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppMark(size = 84.dp)
        Text(
            stringResource(Res.string.update_required_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(Res.string.update_required_body, isolate(current), isolate(minimum)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 480.dp),
        )
        Button(onUpdate, Modifier.widthIn(max = 480.dp).fillMaxWidth().testTag("update_required_button")) {
            Text(stringResource(Res.string.update_required_button))
        }
    }
}
