package net.controlfix.cmptemplate.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * The ControlFix RemoteConfig server's public, read-only API (project ControlFix-RemoteConfig, hub skill
 * `remote-banners`): About content, the owner's banners and ad places, and the minimum app version. One host,
 * https only, no login, nothing about the user is sent.
 */
object RemoteConfig {
    const val HOST = "apps-remote-config.controlfix.net"
    const val BASE_URL = "https://$HOST/"
}

/** One answer of the config server. */
sealed interface RemoteAnswer {
    /** 200: the body (at most [RemoteConfigClient.MAX_BODY] characters) and its ETag, if any. */
    data class Fresh(val body: String, val etag: String?) : RemoteAnswer
    /** 304: the cached copy is still current. */
    data object NotModified : RemoteAnswer
    /** Offline, timeout, any other status or an oversized answer: keep what is cached, try again later. */
    data object Failed : RemoteAnswer
}

/**
 * Conditional GETs against [RemoteConfig.BASE_URL] (the [http] client's base URL): sends `If-None-Match` when a
 * cached ETag is known, never throws (except cancellation), never follows a path outside the base.
 */
class RemoteConfigClient(private val http: HttpClient) {
    suspend fun get(path: String, query: Map<String, String>, etag: String? = null): RemoteAnswer {
        require(PATH.matches(path)) { "relative /v1 path expected" }
        return try {
            val r = http.get(path) {
                expectSuccess = false
                query.forEach { (k, v) -> parameter(k, v) }
                if (!etag.isNullOrEmpty()) header(HttpHeaders.IfNoneMatch, etag)
            }
            when (r.status) {
                HttpStatusCode.NotModified -> RemoteAnswer.NotModified
                HttpStatusCode.OK -> {
                    val body = r.bodyAsText()
                    if (body.length > MAX_BODY) RemoteAnswer.Failed else RemoteAnswer.Fresh(body, r.headers[HttpHeaders.ETag]?.take(100))
                }
                else -> RemoteAnswer.Failed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RemoteAnswer.Failed
        }
    }

    /**
     * The two writes the server accepts: the app's ad places (`v1/apps/<appId>/locations`) and the anonymous banner
     * counters (`v1/events`). True only for a 2xx answer; never throws (except cancellation).
     */
    suspend fun post(path: String, json: String): Boolean {
        require(POST_PATH.matches(path) && ".." !in path) { "unknown write path" }
        return try {
            http.post(path) {
                expectSuccess = false
                setBody(TextContent(json, ContentType.Application.Json))
            }.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        private val POST_PATH = Regex("^v1/(events|apps/[A-Za-z0-9._-]{1,80}/locations)$")
        const val MAX_BODY = 64 * 1024
        private val PATH = Regex("^v1/[a-z0-9/-]{1,60}$")
    }
}
