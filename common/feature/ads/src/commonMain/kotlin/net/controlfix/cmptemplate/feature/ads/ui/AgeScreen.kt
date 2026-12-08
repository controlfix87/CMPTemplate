package net.controlfix.cmptemplate.feature.ads.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.controlfix.cmptemplate.core.designsystem.components.brandOutlinedButtonColors
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_confirm_back
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_confirm_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_confirm_title
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_confirm_yes
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_older
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_title
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_younger
import net.controlfix.cmptemplate.core.model.AgeAnswer
import org.jetbrains.compose.resources.stringResource

/**
 * Asked once, before anything with an ad: ONE neutral question with two equal buttons, nothing preselected, no
 * word about ads, and a confirm step because the answer is final. No skip; system back leaves the app.
 */
@Composable
fun AgeScreen(askedAge: Int, onAnswer: (AgeAnswer) -> Unit, modifier: Modifier = Modifier) {
    var pending by rememberSaveable { mutableStateOf<String?>(null) } // "older" | "younger" while confirming
    val older = stringResource(Res.string.age_older, askedAge)
    val younger = stringResource(Res.string.age_younger, askedAge)
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp).testTag("age_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(Res.string.age_title, askedAge),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(Res.string.age_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 480.dp),
        )
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The same style and size for both: neither looks like the "right" answer.
            OutlinedButton({ pending = "older" }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("age_older"), colors = brandOutlinedButtonColors()) { Text(older) }
            OutlinedButton({ pending = "younger" }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("age_younger"), colors = brandOutlinedButtonColors()) { Text(younger) }
        }
    }
    val choice = pending ?: return
    AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text(stringResource(Res.string.age_confirm_title)) },
        text = { Text(stringResource(Res.string.age_confirm_body, if (choice == "older") older else younger)) },
        confirmButton = {
            TextButton({
                pending = null
                onAnswer(if (choice == "older") AgeAnswer.AtLeast(askedAge) else AgeAnswer.Below)
            }, Modifier.testTag("age_confirm")) { Text(stringResource(Res.string.age_confirm_yes)) }
        },
        dismissButton = { TextButton({ pending = null }, Modifier.testTag("age_back")) { Text(stringResource(Res.string.age_confirm_back)) } },
    )
}
