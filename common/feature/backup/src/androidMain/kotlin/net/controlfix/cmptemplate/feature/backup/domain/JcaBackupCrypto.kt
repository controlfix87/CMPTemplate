package net.controlfix.cmptemplate.feature.backup.domain

import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * [BackupCrypto] on plain JCA: Android (feature/backup androidMain) and the JVM tests. PBKDF2 is written out
 * over HmacSHA256 instead of SecretKeyFactory("PBKDF2WithHmacSHA256"), because providers differ in how they turn
 * password chars into bytes; here it is always NFC + UTF-8, the same bytes the iOS bridge feeds CommonCrypto.
 */
class JcaBackupCrypto : BackupCrypto {
    private val random = SecureRandom()

    override fun randomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

    override fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        require(iterations >= 1)
        val pw = Normalizer.normalize(password, Normalizer.Form.NFC).encodeToByteArray()
        val mac = Mac.getInstance("HmacSHA256")
        try {
            // An empty key is not allowed by SecretKeySpec; the UI never allows an empty password anyway.
            mac.init(SecretKeySpec(pw, "HmacSHA256"))
            // One block is enough: dkLen 32 == SHA-256 output.
            mac.update(salt)
            val u = mac.doFinal(byteArrayOf(0, 0, 0, 1))
            val t = u.copyOf()
            repeat(iterations - 1) {
                mac.update(u)
                mac.doFinal(u, 0)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            u.fill(0)
            return t
        } finally {
            pw.fill(0)
        }
    }

    override fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray =
        cipher(Cipher.ENCRYPT_MODE, key, nonce, aad).doFinal(plain)

    override fun open(key: ByteArray, nonce: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? = try {
        cipher(Cipher.DECRYPT_MODE, key, nonce, aad).doFinal(sealed)
    } catch (_: AEADBadTagException) {
        null
    }

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray, aad: ByteArray): Cipher {
        require(key.size == 32 && nonce.size == 12)
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            updateAAD(aad)
        }
    }
}
