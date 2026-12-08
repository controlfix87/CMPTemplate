@file:OptIn(ExperimentalEncodingApi::class)

package net.controlfix.cmptemplate.feature.backup.domain

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Crypto primitives each platform supplies. Android/desktop: JCA (AndroidBackupCrypto). iOS: CryptoKit +
 * CommonCrypto in Swift (BackupCryptoBridge.swift), adapted in iosMain. Both MUST give identical bytes, so a
 * backup made on one platform opens on the other.
 */
interface BackupCrypto {
    fun randomBytes(size: Int): ByteArray

    /** PBKDF2-HMAC-SHA256 over the password in Unicode NFC, UTF-8 encoded. Returns 32 bytes. */
    fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray

    /** AES-256-GCM with a 12-byte nonce. Returns ciphertext followed by the 16-byte tag. */
    fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray

    /** Opposite of [seal]. Null when the tag does not verify (wrong key, changed bytes). Never throws for that. */
    fun open(key: ByteArray, nonce: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray?
}

/** Password-derived key parameters. Stored in clear (inside the authenticated header) so any device can derive. */
@Serializable
data class KdfParams(val alg: String, val iter: Int, val salt: String)

/** The content key (DEK), sealed with the key derived from the user's password. Travels inside every backup. */
@Serializable
data class WrappedKey(val kdf: KdfParams, val nonce: String, val key: String)

/** Clear but authenticated (AAD of the body): changing any byte of it makes the body fail to open. */
@Serializable
data class BackupHeader(
    val fmt: Int,
    val app: String,
    val created: Long,
    val schema: Int,
    val platform: String,
    /** Random id of the content key (not secret): which backups belong to the same backup set. */
    val kid: String,
    val wrap: WrappedKey,
)

sealed interface HeaderResult {
    data class Ok(val header: BackupHeader, internal val aadEnd: Int) : HeaderResult
    /** Made by a newer app with a newer file format: ask the user to update the app first. */
    data object Newer : HeaderResult
    /** Not ours, another app's, cut short or changed. Shown as "wrong password or damaged backup". */
    data object Broken : HeaderResult
}

/**
 * File layout, format 1 (all apps, both platforms):
 *
 *   "CFBK" | u32 big-endian header length | header JSON (UTF-8) | 12-byte nonce | AES-256-GCM(body) + tag
 *
 * The body is sealed with a random 32-byte content key (DEK); AAD = every byte before the nonce, so the header
 * (app id, KDF parameters, wrapped key) cannot be changed. The DEK itself is sealed with PBKDF2(password) and
 * AAD "CFBK-key-v1:<appId>", so a wrapped key from another app never opens here.
 */
object BackupCodec {
    const val FORMAT = 1
    const val KDF_ALG = "PBKDF2-HMAC-SHA256"
    const val DEFAULT_ITERATIONS = 600_000 // OWASP 2023 for PBKDF2-HMAC-SHA256
    const val MIN_ITERATIONS = 100_000     // floor: a file asking for less is refused (downgrade)
    const val MAX_ITERATIONS = 5_000_000   // cap: a file asking for more is refused (hang)
    const val MAX_HEADER_BYTES = 8 * 1024
    const val KEY_BYTES = 32
    const val NONCE_BYTES = 12
    private const val TAG_BYTES = 16
    private const val SALT_BYTES = 16
    private val MAGIC = "CFBK".encodeToByteArray()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun newContentKey(crypto: BackupCrypto): ByteArray = crypto.randomBytes(KEY_BYTES)

    fun newKeyId(crypto: BackupCrypto): String = crypto.randomBytes(8).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    /** Seals [dek] with a fresh salt and nonce. Slow on purpose (PBKDF2): call off the main thread. */
    fun wrapKey(crypto: BackupCrypto, dek: ByteArray, password: String, appId: String, iterations: Int = DEFAULT_ITERATIONS): WrappedKey {
        require(dek.size == KEY_BYTES)
        val salt = crypto.randomBytes(SALT_BYTES)
        val nonce = crypto.randomBytes(NONCE_BYTES)
        val kek = crypto.pbkdf2(password, salt, iterations)
        try {
            val sealed = crypto.seal(kek, nonce, dek, keyAad(appId))
            return WrappedKey(KdfParams(KDF_ALG, iterations, b64(salt)), b64(nonce), b64(sealed))
        } finally {
            kek.fill(0)
        }
    }

    /** The DEK, or null for a wrong password, a changed wrap, another app's wrap or parameters out of range. */
    fun unwrapKey(crypto: BackupCrypto, wrap: WrappedKey, password: String, appId: String): ByteArray? {
        val kdf = wrap.kdf
        if (kdf.alg != KDF_ALG || kdf.iter !in MIN_ITERATIONS..MAX_ITERATIONS) return null
        val salt = unb64(kdf.salt) ?: return null
        val nonce = unb64(wrap.nonce) ?: return null
        val sealed = unb64(wrap.key) ?: return null
        if (salt.size !in 16..64 || nonce.size != NONCE_BYTES || sealed.size != KEY_BYTES + TAG_BYTES) return null
        val kek = crypto.pbkdf2(password, salt, kdf.iter)
        return try {
            crypto.open(kek, nonce, sealed, keyAad(appId))?.takeIf { it.size == KEY_BYTES }
        } finally {
            kek.fill(0)
        }
    }

    fun encode(
        crypto: BackupCrypto,
        dek: ByteArray,
        wrap: WrappedKey,
        kid: String,
        appId: String,
        schema: Int,
        platform: String,
        createdMs: Long,
        payload: ByteArray,
    ): ByteArray {
        val header = json.encodeToString(BackupHeader.serializer(), BackupHeader(FORMAT, appId, createdMs, schema, platform, kid, wrap))
            .encodeToByteArray()
        check(header.size <= MAX_HEADER_BYTES)
        val prefix = MAGIC + u32(header.size) + header
        val nonce = crypto.randomBytes(NONCE_BYTES)
        return prefix + nonce + crypto.seal(dek, nonce, payload, prefix)
    }

    /** Reads only the clear header. Does not prove the file is intact: that happens in [decrypt]. */
    fun readHeader(file: ByteArray, appId: String): HeaderResult {
        if (file.size < 8 || !file.copyOfRange(0, 4).contentEquals(MAGIC)) return HeaderResult.Broken
        val len = readU32(file, 4)
        if (len <= 0 || len > MAX_HEADER_BYTES || file.size < 8 + len + NONCE_BYTES + TAG_BYTES) return HeaderResult.Broken
        val header = runCatching { json.decodeFromString(BackupHeader.serializer(), file.decodeToString(8, 8 + len)) }
            .getOrNull() ?: return HeaderResult.Broken
        return when {
            header.fmt > FORMAT -> HeaderResult.Newer
            header.fmt < 1 || header.app != appId -> HeaderResult.Broken
            else -> HeaderResult.Ok(header, 8 + len)
        }
    }

    /** The payload, or null when [dek] is not this file's key or any byte (header included) was changed. */
    fun decrypt(crypto: BackupCrypto, dek: ByteArray, file: ByteArray, header: HeaderResult.Ok): ByteArray? {
        val aad = file.copyOfRange(0, header.aadEnd)
        val nonce = file.copyOfRange(header.aadEnd, header.aadEnd + NONCE_BYTES)
        val sealed = file.copyOfRange(header.aadEnd + NONCE_BYTES, file.size)
        return crypto.open(dek, nonce, sealed, aad)
    }

    fun encodeWrap(wrap: WrappedKey): String = json.encodeToString(WrappedKey.serializer(), wrap)
    fun decodeWrap(text: String): WrappedKey? = runCatching { json.decodeFromString(WrappedKey.serializer(), text) }.getOrNull()

    private fun keyAad(appId: String) = "CFBK-key-v1:$appId".encodeToByteArray()
    private fun u32(v: Int) = byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())
    private fun readU32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or
            ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)
    internal fun b64(bytes: ByteArray) = Base64.encode(bytes)
    internal fun unb64(text: String): ByteArray? = runCatching { Base64.decode(text) }.getOrNull()
}
