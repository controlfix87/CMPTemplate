package net.controlfix.cmptemplate.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Pieces one feature puts on another feature's screen without a dependency between them: the app provides them,
 * screens call them. Empty by default, so previews and screenshot tests show none.
 */
class AppSlots(
    /** Above the home screen's content (an update that is ready). */
    val homeBanner: @Composable (Modifier) -> Unit = {},
    val settingsUpdates: @Composable () -> Unit = {},
    val settingsAds: @Composable () -> Unit = {},
    val settingsPrivacy: @Composable () -> Unit = {},
    /** Google Drive backup (skills/drive-backup), in its own card under the settings-file backup; null = none. */
    val settingsBackup: (@Composable () -> Unit)? = null,
    /** At the end of the About sheet. */
    val aboutExtra: @Composable () -> Unit = {},
)

val LocalAppSlots = compositionLocalOf { AppSlots() }

/** A setting that is on or off. The whole row is the switch, so a screen reader reads the label with it. */
@Composable
fun ToggleRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit, tag: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
