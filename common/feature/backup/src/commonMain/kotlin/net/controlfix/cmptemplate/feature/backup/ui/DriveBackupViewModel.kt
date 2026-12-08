package net.controlfix.cmptemplate.feature.backup.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.drive_backup_prompt_cancel
import net.controlfix.cmptemplate.core.designsystem.generated.resources.drive_backup_prompt_subtitle
import net.controlfix.cmptemplate.core.designsystem.generated.resources.drive_backup_prompt_title
import net.controlfix.cmptemplate.feature.backup.data.BackupOutcome
import net.controlfix.cmptemplate.feature.backup.data.DriveBackupRepository
import net.controlfix.cmptemplate.feature.backup.data.DriveBackupStatus
import net.controlfix.cmptemplate.feature.backup.data.RemoteBackup
import net.controlfix.cmptemplate.feature.backup.data.Unlock
import net.controlfix.cmptemplate.feature.backup.domain.PromptTexts

enum class PasswordPurpose { BACKUP, RESTORE, ENABLE_BIOMETRIC }

sealed interface BackupDialog {
    /** New password twice + "no recovery" acknowledgement + optional biometrics. */
    data class SetUp(val replaceExisting: Boolean) : BackupDialog
    data class Password(val purpose: PasswordPurpose, val item: RemoteBackup? = null, val reason: BackupOutcome? = null) : BackupDialog
    data class ConfirmRestore(val item: RemoteBackup) : BackupDialog
    data object ConfirmStartOver : BackupDialog
    data object ChangePassword : BackupDialog
    data object ConfirmDisconnect : BackupDialog
}

enum class BackupSuccess { BACKED_UP, RESTORED, PASSWORD_CHANGED, BIOMETRIC_ON }

data class DriveBackupUiState(
    val status: DriveBackupStatus = DriveBackupStatus(setUp = false, biometric = false, lastBackupMs = null),
    val connected: Boolean = false,
    val busy: Boolean = false,
    val backups: List<RemoteBackup> = emptyList(),
    val biometricAvailable: Boolean = false,
    val dialog: BackupDialog? = null,
    val error: BackupOutcome? = null,
    val success: BackupSuccess? = null,
)

class DriveBackupViewModel(private val repo: DriveBackupRepository) : ViewModel() {
    private val _state = MutableStateFlow(DriveBackupUiState())
    val state: StateFlow<DriveBackupUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.init()
            repo.status.collect { s -> _state.update { it.copy(status = s) } }
        }
        viewModelScope.launch { _state.update { it.copy(biometricAvailable = repo.biometricAvailable()) } }
    }

    fun connect() = run {
        val r = repo.connect()
        if (r == BackupOutcome.DONE) {
            _state.update { it.copy(connected = true) }
            refreshInner()
        } else {
            r
        }
    }

    fun refresh() = run { refreshInner() }

    fun backupNow() = run {
        if (!state.value.status.biometric) return@run open(BackupDialog.Password(PasswordPurpose.BACKUP))
        when (val r = repo.backupNow(Unlock.Biometric, texts())) {
            BackupOutcome.NEEDS_PASSWORD, BackupOutcome.BIOMETRIC_CHANGED -> open(BackupDialog.Password(PasswordPurpose.BACKUP, reason = r))
            else -> done(r, BackupSuccess.BACKED_UP)
        }
    }

    fun askRestore(item: RemoteBackup) { open(BackupDialog.ConfirmRestore(item)) }

    fun confirmRestore(item: RemoteBackup) = run {
        if (!state.value.status.biometric) return@run open(BackupDialog.Password(PasswordPurpose.RESTORE, item))
        when (val r = repo.restore(item, Unlock.Biometric, texts())) {
            BackupOutcome.NEEDS_PASSWORD, BackupOutcome.BIOMETRIC_CHANGED -> open(BackupDialog.Password(PasswordPurpose.RESTORE, item, r))
            else -> done(r, BackupSuccess.RESTORED)
        }
    }

    fun submitPassword(dialog: BackupDialog.Password, password: String) = run {
        val unlock = Unlock.Password(password)
        val (r, success) = when (dialog.purpose) {
            PasswordPurpose.BACKUP -> repo.backupNow(unlock, texts()) to BackupSuccess.BACKED_UP
            PasswordPurpose.RESTORE -> repo.restore(requireNotNull(dialog.item), unlock, texts()) to BackupSuccess.RESTORED
            PasswordPurpose.ENABLE_BIOMETRIC -> repo.enableBiometric(password, texts()) to BackupSuccess.BIOMETRIC_ON
        }
        // Wrong password: keep the dialog open with the message, so the user can try again.
        if (r == BackupOutcome.WRONG_PASSWORD_OR_DAMAGED) open(dialog.copy(reason = r)) else done(r, success)
    }

    fun startSetUp() { open(BackupDialog.SetUp(replaceExisting = state.value.backups.isNotEmpty())) }
    fun askStartOver() { open(BackupDialog.ConfirmStartOver) }
    fun confirmStartOver() { open(BackupDialog.SetUp(replaceExisting = true)) }

    fun submitSetUp(dialog: BackupDialog.SetUp, password: String, useBiometric: Boolean) = run {
        done(repo.setUp(password, useBiometric && state.value.biometricAvailable, texts(), dialog.replaceExisting), BackupSuccess.BACKED_UP)
    }

    fun setBiometric(on: Boolean) {
        if (on) open(BackupDialog.Password(PasswordPurpose.ENABLE_BIOMETRIC)) else run { repo.disableBiometric(); null }
    }

    fun askChangePassword() { open(BackupDialog.ChangePassword) }

    fun submitChangePassword(current: String, newPassword: String) = run {
        done(repo.changePassword(Unlock.Password(current), newPassword, texts()), BackupSuccess.PASSWORD_CHANGED)
    }

    fun askDisconnect() { open(BackupDialog.ConfirmDisconnect) }

    fun confirmDisconnect() = run {
        repo.disconnect()
        _state.update { it.copy(connected = false, backups = emptyList()) }
        null
    }

    fun dismiss() = _state.update { it.copy(dialog = null) }
    fun clearMessages() = _state.update { it.copy(error = null, success = null) }

    // --- helpers ---

    /** One operation at a time; a returned outcome other than DONE is shown as the error. */
    private fun run(block: suspend () -> BackupOutcome?) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, dialog = null, error = null, success = null) }
        viewModelScope.launch {
            val r = try {
                block()
            } finally {
                _state.update { it.copy(busy = false) }
            }
            if (r != null && r != BackupOutcome.DONE && r != BackupOutcome.CANCELLED) _state.update { it.copy(error = r) }
        }
    }

    private suspend fun refreshInner(): BackupOutcome? {
        val list = repo.list()
        if (list.outcome == BackupOutcome.DONE) _state.update { it.copy(backups = list.items, connected = true) }
        return list.outcome
    }

    private fun open(dialog: BackupDialog): BackupOutcome? {
        _state.update { it.copy(dialog = dialog, error = (dialog as? BackupDialog.Password)?.reason) }
        return null
    }

    private suspend fun done(r: BackupOutcome, success: BackupSuccess): BackupOutcome? {
        if (r != BackupOutcome.DONE) return r
        _state.update { it.copy(success = success) }
        if (success != BackupSuccess.BIOMETRIC_ON) refreshInner()
        return null
    }

    private suspend fun texts() = PromptTexts(
        getString(Res.string.drive_backup_prompt_title),
        getString(Res.string.drive_backup_prompt_subtitle),
        getString(Res.string.drive_backup_prompt_cancel),
    )
}
