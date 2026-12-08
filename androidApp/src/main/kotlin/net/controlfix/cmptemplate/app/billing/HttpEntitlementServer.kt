package net.controlfix.cmptemplate.app.billing

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** `apps-remote-config.controlfix.net`, HTTPS only; every failure is "unreachable". */
class HttpEntitlementServer(private val appId: String, private val io: CoroutineDispatcher = Dispatchers.IO) : EntitlementServer, GenuineServer {

    override suspend fun challenge(): String? = request("/v1/entitlement/nonce?app=$appId", null)
        ?.takeIf { it.first == 200 }?.let { runCatching { JSONObject(it.second).getString("nonce") }.getOrNull() }

    override suspend fun verify(purchaseToken: String, productId: String, integrityToken: String, challenge: String): VerifyResult {
        val body = JSONObject().put("app", appId).put("productId", productId)
            .put("purchaseToken", purchaseToken).put("integrityToken", integrityToken).put("nonce", challenge)
        val (status, text) = request("/v1/entitlement/verify", body.toString()) ?: return VerifyResult.Unreachable
        return when (status) {
            200 -> runCatching { VerifyResult.Granted(JSONObject(text).getString("lease")) }.getOrDefault(VerifyResult.Unreachable)
            202 -> VerifyResult.Pending
            403 -> VerifyResult.Refused
            else -> VerifyResult.Unreachable
        }
    }

    /** POST /v1/entitlement/vip: 200 granted (Supporter, no purchase), 403/404 not on the owner's list (not an error); everything else is no answer. */
    override suspend fun vip(identifier: String, integrityToken: String, challenge: String): VerifyResult {
        val body = JSONObject().put("app", appId).put("identifier", identifier).put("integrityToken", integrityToken).put("nonce", challenge)
        val (status, text) = request("/v1/entitlement/vip", body.toString()) ?: return VerifyResult.Unreachable
        return when (status) {
            200 -> runCatching { VerifyResult.Granted(JSONObject(text).getString("lease")) }.getOrDefault(VerifyResult.Unreachable)
            403, 404 -> VerifyResult.Refused
            else -> VerifyResult.Unreachable
        }
    }

    /** POST /v1/genuine/verify: 200 genuine, 403 an explicit refusal; everything else (503 not set up, 429, 5xx, offline) is no answer. */
    override suspend fun genuine(integrityToken: String, challenge: String): GenuineResult {
        val body = JSONObject().put("app", appId).put("integrityToken", integrityToken).put("nonce", challenge)
        val (status, text) = request("/v1/genuine/verify", body.toString()) ?: return GenuineResult.Unreachable
        return when (status) {
            200 -> if (runCatching { JSONObject(text).getBoolean("genuine") }.getOrDefault(false)) GenuineResult.Genuine else GenuineResult.Unreachable
            403 -> if (runCatching { !JSONObject(text).getBoolean("genuine") }.getOrDefault(false)) GenuineResult.Refused else GenuineResult.Unreachable
            else -> GenuineResult.Unreachable
        }
    }

    override suspend fun ping(version: String, tier: String, firstWeek: Boolean, firstMonth: Boolean, lease: String?): Boolean {
        val body = JSONObject().put("app", appId).put("version", version.take(30)).put("tier", tier)
            .put("firstWeek", firstWeek).put("firstMonth", firstMonth)
        lease?.let { body.put("lease", it) }
        return request("/v1/ping", body.toString())?.first == 200
    }

    private companion object {
        const val HOST = "apps-remote-config.controlfix.net"
    }

    private suspend fun request(path: String, body: String?): Pair<Int, String>? = withContext(io) {
        runCatching {
            val connection = SafeHttp.open("https://$HOST$path", method = if (body != null) "POST" else "GET", readMs = 15_000)
            try {
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("content-type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val status = connection.responseCode
                val stream = if (status < 400) connection.inputStream else connection.errorStream
                status to (stream?.use { SafeHttp.readCapped(it, 8192) }.orEmpty())
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
