package net.controlfix.cmptemplate.feature.backup.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Localised texts for the system biometric prompt (resolved by the ViewModel from Compose resources). */
data class PromptTexts(val title: String, val subtitle: String, val cancel: String)

sealed interface VaultResult {
    data class Ok(val bytes: ByteArray) : VaultResult
    data object Cancelled : VaultResult
    /** A new fingerprint/face was enrolled or the lock screen removed: the key is gone for good. */
    data object Invalidated : VaultResult
    data object Unavailable : VaultResult
    data object Failed : VaultResult
}

/**
 * Keeps the content key (DEK) on this device behind strong biometrics, bound to the crypto operation:
 * Android = Keystore AES-GCM key (auth required, BIOMETRIC_STRONG, invalidated by enrolment) used through
 * BiometricPrompt.CryptoObject; iOS = Keychain item with SecAccessControl .biometryCurrentSet, ThisDeviceOnly.
 * A plain "did the user pass Face ID / fingerprint" boolean is NOT acceptable: the key must be unusable without it.
 * Never leaves the device and never goes into a backup.
 */
interface BiometricVault {
    suspend fun isAvailable(): Boolean

    /** Shows the prompt, seals [dek]. Returns an opaque blob for the repository to keep (may be empty on iOS). */
    suspend fun enable(dek: ByteArray, texts: PromptTexts): VaultResult

    /** Shows the prompt, returns the DEK from [blob]. */
    suspend fun unlock(blob: ByteArray, texts: PromptTexts): VaultResult

    /** Deletes the key (and the iOS Keychain item). Safe to call when nothing is there. */
    suspend fun disable()
}

sealed interface AuthResult {
    data class Token(val value: String) : AuthResult
    /** Silent call only: the user has to pick an account or grant access first. */
    data object NeedsUser : AuthResult
    data object Cancelled : AuthResult
    data object Failed : AuthResult
}

/** Google authorisation for the single scope [DRIVE_APPDATA_SCOPE]. No sign-in to the app, no profile data. */
interface DriveAuth {
    suspend fun accessToken(interactive: Boolean): AuthResult

    /** Drops a cached token after a 401, so the next [accessToken] fetches a fresh one. */
    suspend fun invalidate(token: String)

    /** Forget the account locally (the repository revokes the grant over HTTP first). */
    suspend fun signOut()
}

const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

/**
 * One piece of app data that goes into the backup. Each app registers its own in Koin (`bind BackupContributor`).
 * Never contribute: tokens or passwords, Keystore/Keychain-wrapped blobs, ad-free/licence leases or purchase
 * state (the server is the truth), install/device ids, the age-screen answer, this feature's own store.
 */
interface BackupContributor {
    /** Stable id, e.g. "settings". Never rename: old backups use it. */
    val key: String

    suspend fun export(): JsonElement

    /** Pure check, no side effects. Every part is checked before any part is restored. */
    fun accepts(data: JsonElement): Boolean

    /** Should be one transaction (one DataStore edit / one DB transaction). */
    suspend fun restore(data: JsonElement)
}

/** `{"schema":N,"parts":{"<key>":<json>,...}}` */
object BackupPayload {
    const val MAX_BYTES = 20 * 1024 * 1024 // per app; raise only with the owner (memory + Drive quota)
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun build(schema: Int, contributors: List<BackupContributor>): ByteArray {
        val bytes = buildJsonObject {
            put("schema", schema)
            put("parts", JsonObject(contributors.associate { it.key to it.export() }))
        }.toString().encodeToByteArray()
        check(bytes.size <= MAX_BYTES) { "backup too large" }
        return bytes
    }

    /** Null when not valid JSON of this shape or from a newer payload schema. */
    fun parse(bytes: ByteArray, maxSchema: Int): Map<String, JsonElement>? = runCatching {
        if (bytes.size > MAX_BYTES) return null
        val root = json.parseToJsonElement(bytes.decodeToString()).jsonObject
        val schema = root.getValue("schema").jsonPrimitive.int
        if (schema < 1 || schema > maxSchema) return null
        root.getValue("parts").jsonObject.toMap()
    }.getOrNull()
}
