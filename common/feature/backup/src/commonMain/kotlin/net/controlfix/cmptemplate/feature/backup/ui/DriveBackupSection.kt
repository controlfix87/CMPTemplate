package net.controlfix.cmptemplate.feature.backup.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import net.controlfix.cmptemplate.core.designsystem.generated.resources.*
import net.controlfix.cmptemplate.feature.backup.data.BackupOutcome

const val MIN_PASSWORD_LENGTH = 10

/** Settings > "Google Drive backup". Put it under the existing settings-file backup section. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriveBackupSection(state: DriveBackupUiState, vm: DriveBackupViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("drive_backup"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.drive_backup_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(Res.string.drive_backup_body), style = MaterialTheme.typography.bodyMedium)
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("drive_backup_busy"))

        when {
            !state.status.connected -> Button(onClick = vm::connect, enabled = !state.busy, modifier = Modifier.testTag("drive_backup_connect")) {
                Text(stringResource(Res.string.drive_backup_connect))
            }
            !state.status.setUp -> {
                if (state.backups.isNotEmpty()) {
                    Text(stringResource(Res.string.drive_backup_found), style = MaterialTheme.typography.bodyMedium)
                    BackupList(state, vm)
                }
                OutlinedButton(onClick = vm::startSetUp, enabled = !state.busy, modifier = Modifier.testTag("drive_backup_setup")) {
                    Text(stringResource(if (state.backups.isEmpty()) Res.string.drive_backup_setup else Res.string.drive_backup_setup_new))
                }
            }
            else -> {
                Text(
                    state.status.lastBackupMs?.let { stringResource(Res.string.drive_backup_last, isolate(formatBackupTime(it))) }
                        ?: stringResource(Res.string.drive_backup_never),
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::backupNow, enabled = !state.busy, modifier = Modifier.testTag("drive_backup_now")) {
                        Text(stringResource(Res.string.drive_backup_now))
                    }
                    OutlinedButton(onClick = vm::refresh, enabled = !state.busy) { Text(stringResource(Res.string.drive_backup_show)) }
                }
                if (state.backups.isNotEmpty()) BackupList(state, vm)
                if (state.biometricAvailable) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(Res.string.drive_backup_biometric), Modifier.weight(1f))
                        Switch(state.status.biometric, onCheckedChange = vm::setBiometric, enabled = !state.busy, modifier = Modifier.testTag("drive_backup_bio"))
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = vm::askChangePassword, enabled = !state.busy) { Text(stringResource(Res.string.drive_backup_change_password)) }
                    TextButton(onClick = vm::askStartOver, enabled = !state.busy) { Text(stringResource(Res.string.drive_backup_start_over)) }
                    TextButton(onClick = vm::askDisconnect, enabled = !state.busy) { Text(stringResource(Res.string.drive_backup_disconnect)) }
                }
            }
        }
        val message = state.success?.let { stringResource(successText(it)) }
            ?: state.error?.takeIf { state.dialog == null }?.let { stringResource(errorText(it)) }
        if (message != null) {
            Text(
                message,
                Modifier.testTag("drive_backup_message").semantics { liveRegion = LiveRegionMode.Polite },
                color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    BackupDialogs(state, vm)
}

@Composable
private fun BackupList(state: DriveBackupUiState, vm: DriveBackupViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.backups.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(isolate(formatBackupTime(item.createdMs)), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { vm.askRestore(item) }, enabled = !state.busy, modifier = Modifier.testTag("drive_backup_restore_${item.id}")) {
                    Text(stringResource(Res.string.drive_backup_restore))
                }
            }
        }
    }
}

@Composable
private fun BackupDialogs(state: DriveBackupUiState, vm: DriveBackupViewModel) {
    when (val d = state.dialog) {
        null -> Unit
        is BackupDialog.ConfirmRestore -> Confirm(Res.string.drive_backup_restore_confirm, Res.string.drive_backup_restore, vm::dismiss) { vm.confirmRestore(d.item) }
        BackupDialog.ConfirmStartOver -> Confirm(Res.string.drive_backup_start_over_confirm, Res.string.drive_backup_start_over, vm::dismiss, vm::confirmStartOver)
        BackupDialog.ConfirmDisconnect -> Confirm(Res.string.drive_backup_disconnect_confirm, Res.string.drive_backup_disconnect, vm::dismiss, vm::confirmDisconnect)
        is BackupDialog.Password -> {
            var pw by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = vm::dismiss,
                title = { Text(stringResource(Res.string.drive_backup_password_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        d.reason?.let { Text(stringResource(errorText(it)), color = MaterialTheme.colorScheme.error) }
                        PasswordField(pw, { pw = it }, Res.string.drive_backup_password, "drive_backup_pw")
                    }
                },
                confirmButton = { TextButton(onClick = { vm.submitPassword(d, pw) }, enabled = pw.isNotEmpty()) { Text(stringResource(Res.string.drive_backup_ok)) } },
                dismissButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(Res.string.drive_backup_cancel)) } },
            )
        }
        is BackupDialog.SetUp -> {
            var pw by remember { mutableStateOf("") }
            var again by remember { mutableStateOf("") }
            var understood by rememberSaveable { mutableStateOf(false) }
            var bio by rememberSaveable { mutableStateOf(state.biometricAvailable) }
            val valid = pw.length >= MIN_PASSWORD_LENGTH && pw == again && understood
            AlertDialog(
                onDismissRequest = vm::dismiss,
                title = { Text(stringResource(Res.string.drive_backup_setup)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (d.replaceExisting) Text(stringResource(Res.string.drive_backup_setup_replaces), color = MaterialTheme.colorScheme.error)
                        PasswordField(pw, { pw = it }, Res.string.drive_backup_new_password, "drive_backup_new_pw")
                        PasswordField(again, { again = it }, Res.string.drive_backup_repeat_password, "drive_backup_repeat_pw")
                        Text(stringResource(Res.string.drive_backup_password_rule, MIN_PASSWORD_LENGTH), style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(understood, { understood = it }, Modifier.testTag("drive_backup_understood"))
                            Text(stringResource(Res.string.drive_backup_no_recovery), style = MaterialTheme.typography.bodySmall)
                        }
                        if (state.biometricAvailable) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(Res.string.drive_backup_biometric), Modifier.weight(1f))
                            Switch(bio, { bio = it })
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { vm.submitSetUp(d, pw, bio) }, enabled = valid) { Text(stringResource(Res.string.drive_backup_ok)) } },
                dismissButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(Res.string.drive_backup_cancel)) } },
            )
        }
        BackupDialog.ChangePassword -> {
            var current by remember { mutableStateOf("") }
            var pw by remember { mutableStateOf("") }
            var again by remember { mutableStateOf("") }
            val valid = current.isNotEmpty() && pw.length >= MIN_PASSWORD_LENGTH && pw == again
            AlertDialog(
                onDismissRequest = vm::dismiss,
                title = { Text(stringResource(Res.string.drive_backup_change_password)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PasswordField(current, { current = it }, Res.string.drive_backup_password, "drive_backup_current_pw")
                        PasswordField(pw, { pw = it }, Res.string.drive_backup_new_password, "drive_backup_new_pw")
                        PasswordField(again, { again = it }, Res.string.drive_backup_repeat_password, "drive_backup_repeat_pw")
                        Text(stringResource(Res.string.drive_backup_password_rule, MIN_PASSWORD_LENGTH), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { vm.submitChangePassword(current, pw) }, enabled = valid) { Text(stringResource(Res.string.drive_backup_ok)) } },
                dismissButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(Res.string.drive_backup_cancel)) } },
            )
        }
    }
}

/** Passwords live in plain `remember`, never `rememberSaveable`: saved state can end up on disk. */
@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: StringResource, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 128) onChange(it) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun Confirm(body: StringResource, action: StringResource, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.drive_backup_cancel)) } },
    )
}

private fun successText(s: BackupSuccess) = when (s) {
    BackupSuccess.BACKED_UP -> Res.string.drive_backup_done
    BackupSuccess.RESTORED -> Res.string.drive_backup_restored
    BackupSuccess.PASSWORD_CHANGED -> Res.string.drive_backup_password_changed
    BackupSuccess.BIOMETRIC_ON -> Res.string.drive_backup_biometric_on
}

private fun errorText(o: BackupOutcome) = when (o) {
    BackupOutcome.WRONG_PASSWORD_OR_DAMAGED -> Res.string.drive_backup_err_password
    BackupOutcome.BIOMETRIC_CHANGED -> Res.string.drive_backup_err_biometric_changed
    BackupOutcome.NEEDS_PASSWORD -> Res.string.drive_backup_err_needs_password
    BackupOutcome.NOT_CONNECTED -> Res.string.drive_backup_err_not_connected
    BackupOutcome.OFFLINE -> Res.string.drive_backup_err_offline
    BackupOutcome.DRIVE_FULL -> Res.string.drive_backup_err_full
    BackupOutcome.TOO_LARGE -> Res.string.drive_backup_err_too_large
    BackupOutcome.NEWER_VERSION -> Res.string.drive_backup_err_newer
    BackupOutcome.NOT_VALID -> Res.string.drive_backup_err_not_valid
    BackupOutcome.NOT_SET_UP, BackupOutcome.FAILED, BackupOutcome.DONE, BackupOutcome.CANCELLED -> Res.string.drive_backup_err_failed
}

/** First-strong isolate: dates keep their order inside RTL sentences. */
private fun isolate(text: String) = "⁨$text⁩"

/** Local "yyyy-MM-dd HH:mm"; numbers only, nothing to translate. */
internal fun formatBackupTime(epochMillis: Long): String {
    val t = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
    fun Int.two() = toString().padStart(2, '0')
    return "${t.year}-${t.monthNumber.two()}-${t.dayOfMonth.two()} ${t.hour.two()}:${t.minute.two()}"
}
