package net.controlfix.cmptemplate.feature.about.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import net.controlfix.cmptemplate.core.designsystem.components.brandOutlinedButtonColors
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_export
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_failed
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_import
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_not_valid
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_restored
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_saved
import net.controlfix.cmptemplate.core.designsystem.generated.resources.backup_title
import org.jetbrains.compose.resources.stringResource

/** Settings > Settings backup: save to a file, restore from one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSection(state: BackupState, onExport: () -> Unit, onRestore: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("backup"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.backup_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.backup_body), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExport, Modifier.testTag("backup_export"), colors = brandOutlinedButtonColors()) {
                Text(stringResource(Res.string.backup_export))
            }
            OutlinedButton(onClick = onRestore, Modifier.testTag("backup_import"), colors = brandOutlinedButtonColors()) {
                Text(stringResource(Res.string.backup_import))
            }
        }
        val notice = when (state.notice) {
            null -> null
            BackupNotice.SAVED -> Res.string.backup_saved
            BackupNotice.RESTORED -> Res.string.backup_restored
            BackupNotice.NOT_VALID -> Res.string.backup_not_valid
            BackupNotice.FAILED -> Res.string.backup_failed
        }
        if (notice != null) {
            Text(stringResource(notice), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
