package net.controlfix.cmptemplate.app.billing

import android.content.Context
import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

val Context.entitlementStore: DataStore<Preferences> by preferencesDataStore(name = "entitlement")
val Context.genuineStore: DataStore<Preferences> by preferencesDataStore(name = "genuine")

class DataStoreEntitlementStore(private val store: DataStore<Preferences>) : EntitlementStore {
    override suspend fun lease(): String? = store.data.first()[LEASE]
    override suspend fun setLease(lease: String?) {
        store.edit { if (lease == null) it.remove(LEASE) else it[LEASE] = lease }
    }

    override suspend fun lastPingDay(): String? = store.data.first()[PING_DAY]
    override suspend fun setLastPingDay(day: String) {
        store.edit { it[PING_DAY] = day }
    }

    override suspend fun lastVipCheckMs(): Long = store.data.first()[VIP_CHECK] ?: 0L
    override suspend fun setLastVipCheckMs(ms: Long) {
        store.edit { it[VIP_CHECK] = ms }
    }

    private companion object {
        val LEASE = stringPreferencesKey("lease")
        val PING_DAY = stringPreferencesKey("last_ping_day")
        val VIP_CHECK = longPreferencesKey("last_vip_check")
    }
}

/** A random id for this install only (no account, no device identifier): shown to the user to send the owner for VIP ad-free access. */
class DataStoreInstallIdentifier(private val store: DataStore<Preferences>) {
    suspend fun get(): String {
        store.data.first()[ID]?.let { return it }
        val fresh = UUID.randomUUID().toString()
        store.edit { it[ID] = fresh }
        return fresh
    }

    private companion object {
        val ID = stringPreferencesKey("install_id")
    }
}

/**
 * Whether the running copy is signed with one of [expected] (SHA-256, base64url: the Play app signing certificate).
 * Empty: not checked. A mild local check only; the server does the real one through Play Integrity.
 */
fun signedByUs(context: Context, expected: List<String>): Boolean {
    if (expected.isEmpty()) return true
    return runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val signers = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
        signers.any { signer ->
            Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(signer.toByteArray())) in expected
        }
    }.getOrDefault(false)
}
