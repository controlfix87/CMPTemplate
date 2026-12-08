package net.controlfix.cmptemplate.feature.update.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.controlfix.cmptemplate.core.designsystem.components.SectionCard
import net.controlfix.cmptemplate.core.designsystem.components.ContentMaxWidth
import net.controlfix.cmptemplate.core.designsystem.components.ToggleRow
import net.controlfix.cmptemplate.core.designsystem.components.brandOutlinedButtonColors
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_auto
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_auto_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_available_generic
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_cancelled
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_check
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_checking
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_downloaded
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_downloading
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_err_failed
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_install
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_not_from_store
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_restart
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_store
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_title
import net.controlfix.cmptemplate.core.designsystem.generated.resources.update_up_to_date
import net.controlfix.cmptemplate.core.model.UpdateState
import org.jetbrains.compose.resources.stringResource

/** Settings > Updates: the automatic check, checking now and installing what was found. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UpdateCard(
    state: UpdateUiState,
    onAutoCheck: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onRestart: () -> Unit,
    onStore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!state.supported) return
    val update = state.update
    SectionCard(modifier.testTag("update_card")) {
        Text(stringResource(Res.string.update_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        ToggleRow(stringResource(Res.string.update_auto), stringResource(Res.string.update_auto_body), state.autoCheck, onAutoCheck, "update_auto")
        val status = when (update) {
            UpdateState.Idle -> null
            UpdateState.Checking -> stringResource(Res.string.update_checking)
            UpdateState.UpToDate -> stringResource(Res.string.update_up_to_date)
            UpdateState.Available -> stringResource(Res.string.update_available_generic)
            is UpdateState.Downloading -> stringResource(Res.string.update_downloading, (update.progress * 100).toInt())
            UpdateState.Downloaded -> stringResource(Res.string.update_downloaded)
            UpdateState.NotFromStore -> stringResource(Res.string.update_not_from_store)
            is UpdateState.Failed -> stringResource(if (update.cancelled) Res.string.update_cancelled else Res.string.update_err_failed)
        }
        if (status != null) Text(status, style = MaterialTheme.typography.bodyMedium)
        if (update is UpdateState.Downloading) LinearProgressIndicator(progress = { update.progress }, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (update == UpdateState.Available || update is UpdateState.Failed) {
                Button(onClick = onUpdate, Modifier.testTag("update_install")) { Text(stringResource(Res.string.update_install)) }
            }
            if (update == UpdateState.Downloaded) {
                Button(onClick = onRestart, Modifier.testTag("update_restart")) { Text(stringResource(Res.string.update_restart)) }
            }
            if (update == UpdateState.NotFromStore || update is UpdateState.Failed) {
                OutlinedButton(onClick = onStore, colors = brandOutlinedButtonColors()) { Text(stringResource(Res.string.update_store)) }
            }
            if (update != UpdateState.Downloaded) {
                val busy = update == UpdateState.Checking || update is UpdateState.Downloading
                OutlinedButton(onClick = onCheck, Modifier.testTag("update_check"), enabled = !busy, colors = brandOutlinedButtonColors()) {
                    Text(stringResource(Res.string.update_check))
                }
            }
        }
    }
}

/** Home: shown only when there is something to do (an update found or downloaded). */
@Composable
fun UpdateBanner(state: UpdateUiState, onUpdate: () -> Unit, onRestart: () -> Unit, modifier: Modifier = Modifier) {
    val ready = state.update == UpdateState.Downloaded
    if (!state.supported || (!ready && state.update != UpdateState.Available)) return
    Surface(modifier.widthIn(max = ContentMaxWidth).fillMaxWidth().testTag("update_banner"), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(if (ready) Res.string.update_downloaded else Res.string.update_available_generic),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = if (ready) onRestart else onUpdate) {
                Text(stringResource(if (ready) Res.string.update_restart else Res.string.update_install))
            }
        }
    }
}
