package net.controlfix.cmptemplate.feature.backup.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import net.controlfix.cmptemplate.feature.backup.domain.AuthResult
import net.controlfix.cmptemplate.feature.backup.domain.BackupCodec
import net.controlfix.cmptemplate.feature.backup.domain.BackupContributor
import net.controlfix.cmptemplate.feature.backup.domain.BackupCrypto
import net.controlfix.cmptemplate.feature.backup.domain.BackupPayload
import net.controlfix.cmptemplate.feature.backup.domain.BiometricVault
import net.controlfix.cmptemplate.feature.backup.domain.DriveAuth
import net.controlfix.cmptemplate.feature.backup.domain.HeaderResult
import net.controlfix.cmptemplate.feature.backup.domain.PromptTexts
import net.controlfix.cmptemplate.feature.backup.domain.VaultResult
import net.controlfix.cmptemplate.feature.backup.domain.WrappedKey

enum class BackupOutcome {
    DONE, CANCELLED, NOT_CONNECTED, OFFLINE, DRIVE_FULL, TOO_LARGE, FAILED,
    /** One message for both on purpose: never tell an attacker which one it was. */
    WRONG_PASSWORD_OR_DAMAGED,
    /** Biometrics changed (new enrolment): biometric unlock was switched off, ask for the password. */
    BIOMETRIC_CHANGED,
    /** This backup belongs to another backup set (or biometrics are off): ask for the password. */
    NEEDS_PASSWORD,
    NEWER_VERSION, NOT_VALID, NOT_SET_UP,
}

sealed interface Unlock {
    data object Biometric : Unlock
    data class Password(val value: String) : Unlock
}

data class DriveBackupStatus(val connected: Boolean, val setUp: Boolean, val biometric: Boolean, val lastBackupMs: Long?)

data class BackupList(val outcome: BackupOutcome, val items: List<RemoteBackup> = emptyList())

/**
 * Envelope encryption, one backup set per Google account and app:
 *  - a random content key (DEK) encrypts every backup (AES-256-GCM);
 *  - the DEK is sealed with the user's password (PBKDF2) and that wrap travels in every file: the only way to
 *    restore on a new phone or after a reinstall. Forgotten password = backups lost; there is no recovery.
 *  - on this device the DEK can also be sealed by the [BiometricVault] (shortcut, never leaves the device).
 * Local state (own DataStore file, excluded from OS backup): the password wrap, the key id, the biometric blob,
 * the last backup time. Nothing secret is stored in clear.
 */
class DriveBackupRepository(
    private val store: DataStore<Preferences>,
    private val crypto: BackupCrypto,
    private val vault: BiometricVault,
    private val auth: DriveAuth,
    private val drive: DriveAppDataClient,
    private val contributors: List<BackupContributor>,
    private val appId: String,
    private val platform: String,
    private val now: () -> Long,
    private val payloadSchema: Int = 1,
    private val keep: Int = 2,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    private val lock = Mutex()

    val status: Flow<DriveBackupStatus> = store.data.map {
        DriveBackupStatus(it[CONNECTED] == true, it[WRAP] != null, it[BIO_BLOB] != null, it[LAST])
    }

    /** Call once at start. A fresh install has no local state: drop a Keychain item left by an earlier install. */
    suspend fun init() = lock.withLock {
        if (store.data.first()[WRAP] == null) vault.disable()
    }

    suspend fun biometricAvailable(): Boolean = vault.isAvailable()

    /** Account picker / consent as needed. */
    suspend fun connect(): BackupOutcome = when (auth.accessToken(interactive = true)) {
        is AuthResult.Token -> {
            store.edit { it[CONNECTED] = true }
            BackupOutcome.DONE
        }
        AuthResult.Cancelled -> BackupOutcome.CANCELLED
        AuthResult.NeedsUser, AuthResult.Failed -> BackupOutcome.NOT_CONNECTED
    }

    suspend fun list(): BackupList = lock.withLock {
        drive { token -> drive.list(token) }.fold({ BackupList(BackupOutcome.DONE, it) }, { BackupList(it) })
    }

    /**
     * First set-up, or "start over" ([replaceExisting]: deletes every older backup of this app after the first new
     * one is safely uploaded). Makes the first backup right away.
     */
    suspend fun setUp(password: String, useBiometric: Boolean, texts: PromptTexts, replaceExisting: Boolean): BackupOutcome = lock.withLock {
        val dek = BackupCodec.newContentKey(crypto)
        try {
            val kid = BackupCodec.newKeyId(crypto)
            val wrap = withContext(work) { BackupCodec.wrapKey(crypto, dek, password, appId) }
            vault.disable()
            store.edit { it.clear(); it[CONNECTED] = true; it[WRAP] = BackupCodec.encodeWrap(wrap); it[KID] = kid }
            if (useBiometric) enableVault(dek, texts)
            upload(dek, wrap, kid, pruneOtherSets = replaceExisting, keepSameSet = keep)
        } finally {
            dek.fill(0)
        }
    }

    suspend fun backupNow(unlock: Unlock, texts: PromptTexts): BackupOutcome = lock.withLock {
        val local = store.data.first()
        val wrap = local[WRAP]?.let(BackupCodec::decodeWrap) ?: return BackupOutcome.NOT_SET_UP
        val kid = local[KID] ?: return BackupOutcome.NOT_SET_UP
        val dek = when (val r = localKey(unlock, wrap, texts)) {
            is KeyOrOutcome.Key -> r.dek
            is KeyOrOutcome.Outcome -> return r.outcome
        }
        try {
            upload(dek, wrap, kid, pruneOtherSets = false, keepSameSet = keep)
        } finally {
            dek.fill(0)
        }
    }

    /**
     * Download → open → check every part → only then replace local data. With a password, a backup from another
     * set is adopted: later backups continue that set, and biometric unlock is switched off (offer it again).
     */
    suspend fun restore(item: RemoteBackup, unlock: Unlock, texts: PromptTexts): BackupOutcome = lock.withLock {
        val file = drive { token -> drive.download(token, item.id, BackupPayload.MAX_BYTES + 64L * 1024) }
            .fold({ it }, { return it })
        val header = when (val h = BackupCodec.readHeader(file, appId)) {
            is HeaderResult.Ok -> h
            HeaderResult.Newer -> return BackupOutcome.NEWER_VERSION
            HeaderResult.Broken -> return BackupOutcome.WRONG_PASSWORD_OR_DAMAGED
        }
        if (header.header.schema > payloadSchema) return BackupOutcome.NEWER_VERSION
        val local = store.data.first()
        val dek = when (unlock) {
            Unlock.Biometric -> {
                if (local[KID] != header.header.kid || local[BIO_BLOB] == null) return BackupOutcome.NEEDS_PASSWORD
                val wrap = local[WRAP]?.let(BackupCodec::decodeWrap) ?: return BackupOutcome.NEEDS_PASSWORD
                when (val r = localKey(unlock, wrap, texts)) {
                    is KeyOrOutcome.Key -> r.dek
                    is KeyOrOutcome.Outcome -> return r.outcome
                }
            }
            is Unlock.Password -> withContext(work) { BackupCodec.unwrapKey(crypto, header.header.wrap, unlock.value, appId) }
                ?: return BackupOutcome.WRONG_PASSWORD_OR_DAMAGED
        }
        try {
            val plain = withContext(work) { BackupCodec.decrypt(crypto, dek, file, header) }
                ?: return BackupOutcome.WRONG_PASSWORD_OR_DAMAGED
            val parts = BackupPayload.parse(plain, payloadSchema) ?: return BackupOutcome.NOT_VALID
            val outcome = apply(parts)
            if (outcome == BackupOutcome.DONE && unlock is Unlock.Password) {
                // Always take the file's wrap: it carries the newest password (changed on another device), and
                // keeping an older local wrap would upload the next backup under the old password.
                val otherSet = local[KID] != header.header.kid
                if (otherSet) vault.disable()
                store.edit {
                    if (otherSet) it.remove(BIO_BLOB)
                    it[WRAP] = BackupCodec.encodeWrap(header.header.wrap)
                    it[KID] = header.header.kid
                }
            }
            return outcome
        } finally {
            dek.fill(0)
        }
    }

    suspend fun enableBiometric(password: String, texts: PromptTexts): BackupOutcome = lock.withLock {
        val wrap = store.data.first()[WRAP]?.let(BackupCodec::decodeWrap) ?: return BackupOutcome.NOT_SET_UP
        val dek = withContext(work) { BackupCodec.unwrapKey(crypto, wrap, password, appId) }
            ?: return BackupOutcome.WRONG_PASSWORD_OR_DAMAGED
        try {
            enableVault(dek, texts)
        } finally {
            dek.fill(0)
        }
    }

    suspend fun disableBiometric() = lock.withLock {
        vault.disable()
        store.edit { it.remove(BIO_BLOB) }
    }

    /**
     * New password for the same backup set. Uploads a new backup with the new wrap and deletes the older ones of
     * this set (they still open with the old password).
     */
    suspend fun changePassword(current: Unlock, newPassword: String, texts: PromptTexts): BackupOutcome = lock.withLock {
        val local = store.data.first()
        val oldWrap = local[WRAP]?.let(BackupCodec::decodeWrap) ?: return BackupOutcome.NOT_SET_UP
        val kid = local[KID] ?: return BackupOutcome.NOT_SET_UP
        val dek = when (val r = localKey(current, oldWrap, texts)) {
            is KeyOrOutcome.Key -> r.dek
            is KeyOrOutcome.Outcome -> return r.outcome
        }
        try {
            val wrap = withContext(work) { BackupCodec.wrapKey(crypto, dek, newPassword, appId) }
            store.edit { it[WRAP] = BackupCodec.encodeWrap(wrap) }
            upload(dek, wrap, kid, pruneOtherSets = false, keepSameSet = 1)
        } finally {
            dek.fill(0)
        }
    }

    /**
     * Stop backups on this device and forget the account locally. Deliberately NO revoke of the Google grant:
     * removing the app's access can delete its hidden app data folder, i.e. every backup. Users who want that remove
     * the access in their Google account (privacy text says how).
     */
    suspend fun disconnect() = lock.withLock {
        auth.signOut()
        store.edit { it[CONNECTED] = false }
    }

    /** Disconnect and forget the local key state (the user can restore later with the password). */
    suspend fun forgetLocal() {
        disconnect()
        lock.withLock {
            vault.disable()
            store.edit { it.clear() }
        }
    }

    // --- internals -----------------------------------------------------------------------------------------

    private suspend fun upload(dek: ByteArray, wrap: WrappedKey, kid: String, pruneOtherSets: Boolean, keepSameSet: Int): BackupOutcome {
        val created = now()
        val payload = try {
            BackupPayload.build(payloadSchema, contributors)
        } catch (_: IllegalStateException) {
            return BackupOutcome.TOO_LARGE
        }
        val file = withContext(work) { BackupCodec.encode(crypto, dek, wrap, kid, appId, payloadSchema, platform, created, payload) }
        val uploaded = drive { token ->
            drive.upload(token, file, created, platform, BackupCodec.FORMAT, kid)
            store.edit { it[LAST] = created }
        }.fold({ BackupOutcome.DONE }, { it })
        if (uploaded != BackupOutcome.DONE) return uploaded
        // Upload first, delete after, outside the retried block: a failed clean-up never fails (or repeats) the
        // backup, and a failed upload never deletes anything.
        drive { token ->
            val all = drive.list(token)
            val stale = all.filter { it.kid == kid }.drop(keepSameSet) + if (pruneOtherSets) all.filter { it.kid != kid } else emptyList()
            stale.forEach { runCatching { drive.delete(token, it.id) } }
        }
        return BackupOutcome.DONE
    }

    private suspend fun enableVault(dek: ByteArray, texts: PromptTexts): BackupOutcome =
        when (val r = vault.enable(dek, texts)) {
            is VaultResult.Ok -> {
                store.edit { it[BIO_BLOB] = BackupCodec.b64(r.bytes) }
                BackupOutcome.DONE
            }
            VaultResult.Cancelled -> BackupOutcome.CANCELLED
            else -> BackupOutcome.FAILED
        }

    private sealed interface KeyOrOutcome {
        class Key(val dek: ByteArray) : KeyOrOutcome
        class Outcome(val outcome: BackupOutcome) : KeyOrOutcome
    }

    private suspend fun localKey(unlock: Unlock, wrap: WrappedKey, texts: PromptTexts): KeyOrOutcome = when (unlock) {
        is Unlock.Password -> withContext(work) { BackupCodec.unwrapKey(crypto, wrap, unlock.value, appId) }
            ?.let { KeyOrOutcome.Key(it) } ?: KeyOrOutcome.Outcome(BackupOutcome.WRONG_PASSWORD_OR_DAMAGED)
        Unlock.Biometric -> {
            val blob = store.data.first()[BIO_BLOB]?.let(BackupCodec::unb64)
            if (blob == null) {
                KeyOrOutcome.Outcome(BackupOutcome.NEEDS_PASSWORD)
            } else {
                when (val r = vault.unlock(blob, texts)) {
                    is VaultResult.Ok -> KeyOrOutcome.Key(r.bytes)
                    VaultResult.Cancelled -> KeyOrOutcome.Outcome(BackupOutcome.CANCELLED)
                    VaultResult.Invalidated -> {
                        vault.disable()
                        store.edit { it.remove(BIO_BLOB) }
                        KeyOrOutcome.Outcome(BackupOutcome.BIOMETRIC_CHANGED)
                    }
                    VaultResult.Unavailable, VaultResult.Failed -> KeyOrOutcome.Outcome(BackupOutcome.NEEDS_PASSWORD)
                }
            }
        }
    }

    /** Check all, snapshot, apply all; on a failure put the parts already applied back. */
    private suspend fun apply(parts: Map<String, JsonElement>): BackupOutcome {
        val todo = contributors.filter { it.key in parts }
        if (todo.isEmpty()) return BackupOutcome.NOT_VALID
        if (todo.any { !it.accepts(parts.getValue(it.key)) }) return BackupOutcome.NOT_VALID
        val snapshot = todo.associate { it.key to it.export() }
        val done = mutableListOf<BackupContributor>()
        return try {
            todo.forEach { it.restore(parts.getValue(it.key)); done += it }
            BackupOutcome.DONE
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            done.forEach { c -> runCatching { c.restore(snapshot.getValue(c.key)) } }
            BackupOutcome.FAILED
        }
    }

    /** Token (asking the user only when needed), one retry after a 401 with a fresh token. */
    private suspend fun <T> drive(block: suspend (String) -> T): Result2<T> {
        repeat(2) { attempt ->
            val token = when (val a = auth.accessToken(interactive = true)) {
                is AuthResult.Token -> a.value
                AuthResult.Cancelled -> return Result2.Err(BackupOutcome.CANCELLED)
                else -> return Result2.Err(BackupOutcome.NOT_CONNECTED)
            }
            try {
                return Result2.Ok(block(token))
            } catch (e: DriveException) {
                if (e.kind == DriveException.Kind.UNAUTHORIZED && attempt == 0) {
                    auth.invalidate(token)
                } else {
                    return Result2.Err(
                        when (e.kind) {
                            DriveException.Kind.UNAUTHORIZED -> BackupOutcome.NOT_CONNECTED
                            DriveException.Kind.QUOTA_FULL -> BackupOutcome.DRIVE_FULL
                            DriveException.Kind.OFFLINE -> BackupOutcome.OFFLINE
                            DriveException.Kind.TOO_LARGE -> BackupOutcome.TOO_LARGE
                            DriveException.Kind.FAILED -> BackupOutcome.FAILED
                        },
                    )
                }
            }
        }
        return Result2.Err(BackupOutcome.NOT_CONNECTED)
    }

    private sealed interface Result2<out T> {
        data class Ok<T>(val value: T) : Result2<T>
        data class Err(val outcome: BackupOutcome) : Result2<Nothing>
    }

    private inline fun <T, R> Result2<T>.fold(ok: (T) -> R, err: (BackupOutcome) -> R): R = when (this) {
        is Result2.Ok -> ok(value)
        is Result2.Err -> err(outcome)
    }

    private companion object {
        val WRAP = stringPreferencesKey("key_wrap")
        val KID = stringPreferencesKey("key_id")
        val BIO_BLOB = stringPreferencesKey("bio_blob")
        val LAST = longPreferencesKey("last_backup_ms")
        val CONNECTED = booleanPreferencesKey("connected")
    }
}
