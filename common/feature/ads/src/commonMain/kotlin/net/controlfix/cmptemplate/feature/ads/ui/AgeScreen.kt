package net.controlfix.cmptemplate.feature.ads.ui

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_over
import net.controlfix.cmptemplate.core.designsystem.generated.resources.age_under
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

/** The youngest age with its own circle; everyone younger shares the "under" circle. */
private const val AGE_YOUNGEST = 14

/**
 * Asked once, before anything with an ad: how old are you, one circle per answer (under 14, 14 .. [askedAge], over
 * [askedAge]). Only "below the ads age" or "at least the ads age" is kept, never the picked age. Nothing preselected,
 * every circle looks the same, no word about ads, and a confirm step because the answer is final. No skip; system
 * back leaves the app.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgeScreen(askedAge: Int, onAnswer: (AgeAnswer) -> Unit, modifier: Modifier = Modifier) {
    var pending by rememberSaveable { mutableStateOf<String?>(null) } // "under" | "14".. | "over" while confirming
    val under = stringResource(Res.string.age_under, AGE_YOUNGEST)
    val over = stringResource(Res.string.age_over, askedAge)
    val younger = stringResource(Res.string.age_younger, AGE_YOUNGEST)
    val older = stringResource(Res.string.age_older, askedAge)
    // The circles grow with the font so large text stays inside them (they wrap to more rows and the screen scrolls).
    val circle = 72.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.8f)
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
        FlowRow(
            Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (listOf("under") + (AGE_YOUNGEST..askedAge).map(Int::toString) + "over").forEach { choice ->
                OutlinedButton(
                    onClick = { pending = choice },
                    modifier = Modifier.size(circle).testTag("age_$choice"),
                    shape = CircleShape,
                    colors = brandOutlinedButtonColors(),
                    contentPadding = PaddingValues(2.dp),
                ) {
                    val label = when (choice) { "under" -> under; "over" -> over; else -> choice }
                    Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
    val choice = pending ?: return
    val shown = when (choice) { "under" -> younger; "over" -> older; else -> choice }
    AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text(stringResource(Res.string.age_confirm_title)) },
        text = { Text(stringResource(Res.string.age_confirm_body, shown)) },
        confirmButton = {
            TextButton({
                pending = null
                val adult = choice == "over" || (choice.toIntOrNull() ?: 0) >= askedAge
                onAnswer(if (adult) AgeAnswer.AtLeast(askedAge) else AgeAnswer.Below)
            }, Modifier.testTag("age_confirm")) { Text(stringResource(Res.string.age_confirm_yes)) }
        },
        dismissButton = { TextButton({ pending = null }, Modifier.testTag("age_back")) { Text(stringResource(Res.string.age_confirm_back)) } },
    )
}
