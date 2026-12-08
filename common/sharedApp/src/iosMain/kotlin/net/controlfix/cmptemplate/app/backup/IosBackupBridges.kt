@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package net.controlfix.cmptemplate.app.backup

import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.dsl.module
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy
import net.controlfix.cmptemplate.feature.backup.domain.AuthResult
import net.controlfix.cmptemplate.feature.backup.domain.BackupCrypto
import net.controlfix.cmptemplate.feature.backup.domain.BiometricVault
import net.controlfix.cmptemplate.feature.backup.domain.DRIVE_APPDATA_SCOPE
import net.controlfix.cmptemplate.feature.backup.domain.DriveAuth
import net.controlfix.cmptemplate.feature.backup.domain.PromptTexts
import net.controlfix.cmptemplate.feature.backup.domain.VaultResult

// sharedApp/src/iosMain. Swift implements the three *Bridge protocols (iosApp/Sources/Backup/*.swift) and hands
// them to MainViewController(backup:). Plain callbacks and NSData only: Swift cannot implement Kotlin suspend
// functions, and Data/NSData bridge without copies on the Swift side.

object BridgeStatus {
    const val OK = 0
    const val CANCELLED = 1
    const val INVALIDATED = 2
    const val UNAVAILABLE = 3
    const val FAILED = 4
    const val NEEDS_USER = 5
}

interface IosResultCallback {
    fun onResult(data: NSData?, token: String?, status: Int)
}

/** CryptoKit AES.GCM + CommonCrypto PBKDF2 (BackupCryptoBridge.swift). Synchronous. */
interface IosCryptoBridge {
    fun randomBytes(size: Int): NSData
    /** NFC-normalise, UTF-8, PBKDF2-HMAC-SHA256, 32 bytes. */
    fun pbkdf2(password: String, salt: NSData, iterations: Int): NSData
    /** ciphertext + 16-byte tag */
    fun gcmSeal(key: NSData, nonce: NSData, plain: NSData, aad: NSData): NSData
    fun gcmOpen(key: NSData, nonce: NSData, sealed: NSData, aad: NSData): NSData?
}

/** Keychain item, .biometryCurrentSet + WhenPasscodeSetThisDeviceOnly (BiometricVaultBridge.swift). */
interface IosVaultBridge {
    fun isAvailable(): Boolean
    fun store(secret: NSData, callback: IosResultCallback)
    fun read(reason: String, cancelTitle: String, callback: IosResultCallback)
    fun remove()
}

/** GoogleSignIn-iOS (GoogleDriveAuthBridge.swift). */
interface IosGoogleAuthBridge {
    fun accessToken(scope: String, interactive: Boolean, callback: IosResultCallback)
    fun signOut()
}

/** Built in Swift: `IosBackupBridges(crypto: BackupCryptoBridge(), vault: BiometricVaultBridge(), auth: GoogleDriveAuthBridge())` */
class IosBackupBridges(val crypto: IosCryptoBridge, val vault: IosVaultBridge, val auth: IosGoogleAuthBridge)

fun iosBackupModule(b: IosBackupBridges) = module {
    single<BackupCrypto> { IosBackupCrypto(b.crypto) }
    single<BiometricVault> { IosBiometricVault(b.vault) }
    single<DriveAuth> { IosDriveAuth(b.auth) }
}

private class IosBackupCrypto(private val b: IosCryptoBridge) : BackupCrypto {
    override fun randomBytes(size: Int) = b.randomBytes(size).toByteArray().also { check(it.size == size) }
    override fun pbkdf2(password: String, salt: ByteArray, iterations: Int) =
        b.pbkdf2(password, salt.toNSData(), iterations).toByteArray().also { check(it.size == 32) }
    override fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray) =
        b.gcmSeal(key.toNSData(), nonce.toNSData(), plain.toNSData(), aad.toNSData()).toByteArray()
    override fun open(key: ByteArray, nonce: ByteArray, sealed: ByteArray, aad: ByteArray) =
        b.gcmOpen(key.toNSData(), nonce.toNSData(), sealed.toNSData(), aad.toNSData())?.toByteArray()
}

private class IosBiometricVault(private val b: IosVaultBridge) : BiometricVault {
    override suspend fun isAvailable() = b.isAvailable()

    /** iOS writes the item without a prompt (the user just typed the password); the item itself is the secret. */
    override suspend fun enable(dek: ByteArray, texts: PromptTexts): VaultResult =
        call { b.store(dek.toNSData(), it) }.let { (data, status) -> vault(status) { ByteArray(0) } }

    override suspend fun unlock(blob: ByteArray, texts: PromptTexts): VaultResult =
        call { b.read(texts.subtitle, texts.cancel, it) }.let { (data, status) -> vault(status) { data?.toByteArray() } }

    override suspend fun disable() = b.remove()

    private inline fun vault(status: Int, ok: () -> ByteArray?): VaultResult = when (status) {
        BridgeStatus.OK -> ok()?.let { VaultResult.Ok(it) } ?: VaultResult.Failed
        BridgeStatus.CANCELLED -> VaultResult.Cancelled
        BridgeStatus.INVALIDATED -> VaultResult.Invalidated
        BridgeStatus.UNAVAILABLE -> VaultResult.Unavailable
        else -> VaultResult.Failed
    }
}

private class IosDriveAuth(private val b: IosGoogleAuthBridge) : DriveAuth {
    override suspend fun accessToken(interactive: Boolean): AuthResult {
        val (token, status) = suspendCancellableCoroutine { cont ->
            b.accessToken(DRIVE_APPDATA_SCOPE, interactive, object : IosResultCallback {
                override fun onResult(data: NSData?, token: String?, status: Int) {
                    if (cont.isActive) cont.resume(token to status)
                }
            })
        }
        return when (status) {
            BridgeStatus.OK -> token?.let { AuthResult.Token(it) } ?: AuthResult.Failed
            BridgeStatus.CANCELLED -> AuthResult.Cancelled
            BridgeStatus.NEEDS_USER -> AuthResult.NeedsUser
            else -> AuthResult.Failed
        }
    }

    /** GoogleSignIn refreshes an expired token on the next refreshTokensIfNeeded; nothing to drop. */
    override suspend fun invalidate(token: String) = Unit

    override suspend fun signOut() = b.signOut()
}

private suspend fun call(start: (IosResultCallback) -> Unit): Pair<NSData?, Int> = suspendCancellableCoroutine { cont ->
    start(object : IosResultCallback {
        override fun onResult(data: NSData?, token: String?, status: Int) {
            if (cont.isActive) cont.resume(data to status)
        }
    })
}

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

internal fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}
