package net.controlfix.cmptemplate.app.billing

import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** What the server signed: the donation [product] that was purchased (any of the app's four), until [expiresAtMs]. A lease means Supporter. */
data class Lease(val app: String, val product: String, val issuedAtMs: Long, val expiresAtMs: Long)

/**
 * Reads the server's lease, an ES256 token (header.payload.signature). Only a token signed with the private half of
 * [publicKey] counts, so nothing stored on the phone can grant Supporter by itself.
 */
object LeaseVerifier {
    /** Public half (SPKI, base64) of the ControlFix server's lease key. */
    const val PUBLIC_KEY =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEVCG5zptiLtvFaKWG3be/x0If++FR1bbCGpmZGkKv7haWyMYkwRPy4wpQhV5LC9iKkTZ3I+vcXLujZr2q9h1yFA=="

    /** The lease in [token] when it is signed by [publicKey] and names [app] and one of [products]; the expiry is the caller's business. */
    fun read(token: String?, app: String, products: Set<String>, publicKey: String = PUBLIC_KEY): Lease? = runCatching {
        val parts = token!!.split(".")
        require(parts.size == 3)
        val decoder = Base64.getUrlDecoder()
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(key)
        verifier.update("${parts[0]}.${parts[1]}".toByteArray())
        require(verifier.verify(derSignature(decoder.decode(parts[2]))))
        val claims = JSONObject(String(decoder.decode(parts[1])))
        Lease(claims.getString("app"), claims.getString("product"), claims.getLong("iat") * 1000, claims.getLong("exp") * 1000)
            .takeIf { it.app == app && it.product in products }
    }.getOrNull()

    /** The server's raw r‖s (64 bytes) as the DER sequence Java verifies. */
    internal fun derSignature(raw: ByteArray): ByteArray {
        require(raw.size == 64)
        fun integer(from: Int): ByteArray {
            var bytes = raw.copyOfRange(from, from + 32).dropWhile { it == 0.toByte() }.toByteArray()
            if (bytes.isEmpty() || bytes[0] < 0) bytes = byteArrayOf(0) + bytes
            return byteArrayOf(0x02, bytes.size.toByte()) + bytes
        }
        val body = integer(0) + integer(32)
        return byteArrayOf(0x30, body.size.toByte()) + body
    }
}

/** Play's own signature over a purchase (the app's licence key from Play Console); no key configured: not checked here. */
object PlayPurchaseSignature {
    fun valid(json: String, signature: String, licenceKey: String): Boolean {
        if (licenceKey.isEmpty()) return true
        return runCatching {
            val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(licenceKey)))
            Signature.getInstance("SHA1withRSA").run {
                initVerify(key)
                update(json.toByteArray())
                verify(Base64.getDecoder().decode(signature))
            }
        }.getOrDefault(false)
    }
}
