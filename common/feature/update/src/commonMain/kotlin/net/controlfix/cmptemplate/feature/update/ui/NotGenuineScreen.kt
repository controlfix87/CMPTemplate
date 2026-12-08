package net.controlfix.cmptemplate.feature.update.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import net.controlfix.cmptemplate.core.designsystem.components.AppMark
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.genuine_gate_button
import net.controlfix.cmptemplate.core.designsystem.generated.resources.genuine_gate_message
import net.controlfix.cmptemplate.core.designsystem.generated.resources.genuine_gate_title
import org.jetbrains.compose.resources.stringResource

/** Blocks a copy that is not a genuine Google Play install. The only action leads to the genuine app. */
@Composable
fun NotGenuineScreen(onGetGenuine: () -> Unit) {
    Box(
        Modifier.fillMaxSize().testTag("not_genuine").background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppMark(size = 96.dp)
            Text(
                stringResource(Res.string.genuine_gate_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(Res.string.genuine_gate_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onGetGenuine, Modifier.heightIn(min = 48.dp).testTag("get_genuine")) {
                Text(stringResource(Res.string.genuine_gate_button))
            }
        }
    }
}
