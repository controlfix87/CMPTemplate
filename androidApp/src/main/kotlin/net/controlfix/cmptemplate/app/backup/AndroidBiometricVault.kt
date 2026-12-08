package net.controlfix.cmptemplate.app.backup

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.controlfix.cmptemplate.feature.backup.domain.BiometricVault
import net.controlfix.cmptemplate.feature.backup.domain.PromptTexts
import net.controlfix.cmptemplate.feature.backup.domain.VaultResult

/**
 * Android Keystore AES-256-GCM key that only works inside a successful BIOMETRIC_STRONG prompt
 * (BiometricPrompt.CryptoObject, auth per use, no time window) and dies when a new biometric is enrolled.
 * The DEK sealed with it ("blob" = 12-byte IV + ciphertext) is kept by the repository in DataStore.
 * Clear data / uninstall deletes the key: restore after a reinstall always needs the password.
 */
class AndroidBiometricVault(
    private val context: Context,
    private val activities: ActivityHolder,
) : BiometricVault {

    override suspend fun isAvailable(): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    override suspend fun enable(dek: ByteArray, texts: PromptTexts): VaultResult {
        if (!isAvailable()) return VaultResult.Unavailable
        val cipher = try {
            deleteKey()
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey()) }
        } catch (_: Exception) {
            return VaultResult.Failed
        }
        return when (val r = prompt(cipher, texts)) {
            is Prompted.Ok -> try {
                VaultResult.Ok(r.cipher.iv + r.cipher.doFinal(dek))
            } catch (_: Exception) {
                VaultResult.Failed
            }
            is Prompted.Err -> r.result
        }
    }

    override suspend fun unlock(blob: ByteArray, texts: PromptTexts): VaultResult {
        if (blob.size <= IV_BYTES) return VaultResult.Failed
        val key = try {
            keyStore().getKey(ALIAS, null) as? SecretKey
        } catch (_: Exception) {
            null
        } ?: return VaultResult.Invalidated
        val cipher = try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, blob, 0, IV_BYTES)) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            return VaultResult.Invalidated
        } catch (_: Exception) {
            return VaultResult.Failed
        }
        return when (val r = prompt(cipher, texts)) {
            is Prompted.Ok -> try {
                VaultResult.Ok(r.cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES))
            } catch (_: Exception) {
                VaultResult.Failed
            }
            is Prompted.Err -> r.result
        }
    }

    override suspend fun disable() = deleteKey()

    private sealed interface Prompted {
        class Ok(val cipher: Cipher) : Prompted
        class Err(val result: VaultResult) : Prompted
    }

    private suspend fun prompt(cipher: Cipher, texts: PromptTexts): Prompted = withContext(Dispatchers.Main) {
        val activity = activities.current as? FragmentActivity ?: return@withContext Prompted.Err(VaultResult.Failed)
        suspendCancellableCoroutine<Prompted> { cont ->
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val c = result.cryptoObject?.cipher
                        if (cont.isActive) cont.resume(if (c != null) Prompted.Ok(c) else Prompted.Err(VaultResult.Failed))
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (!cont.isActive) return
                        cont.resume(
                            Prompted.Err(
                                when (errorCode) {
                                    BiometricPrompt.ERROR_NEGATIVE_BUTTON, BiometricPrompt.ERROR_USER_CANCELED,
                                    BiometricPrompt.ERROR_CANCELED -> VaultResult.Cancelled
                                    BiometricPrompt.ERROR_NO_BIOMETRICS, BiometricPrompt.ERROR_HW_NOT_PRESENT,
                                    BiometricPrompt.ERROR_HW_UNAVAILABLE -> VaultResult.Unavailable
                                    // Lockout and the rest: the repository falls back to the password.
                                    else -> VaultResult.Failed
                                },
                            ),
                        )
                    }
                    // onAuthenticationFailed = one wrong finger; the prompt stays open, nothing to do.
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(texts.title)
                .setSubtitle(texts.subtitle)
                .setNegativeButtonText(texts.cancel)
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .setConfirmationRequired(false)
                .build()
            prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
            cont.invokeOnCancellation { prompt.cancelAuthentication() }
        }
    }

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                // 0 = every use needs its own prompt; biometric only (no device-credential fallback for this key).
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    private fun deleteKey() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "drive_backup_biometric_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
