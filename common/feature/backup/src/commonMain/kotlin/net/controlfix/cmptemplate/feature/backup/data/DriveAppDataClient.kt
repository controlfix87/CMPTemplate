package net.controlfix.cmptemplate.feature.backup.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.parameters
import io.ktor.utils.io.readRemaining
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class RemoteBackup(val id: String, val createdMs: Long, val size: Long, val platform: String, val kid: String)

/** Every failure of a Drive call, mapped to what the UI says. */
class DriveException(val kind: Kind, cause: Throwable? = null) : Exception(kind.name, cause) {
    enum class Kind { UNAUTHORIZED, QUOTA_FULL, OFFLINE, TOO_LARGE, FAILED }
}

/**
 * Google Drive REST v3, hidden app data folder only (scope drive.appdata). The folder is invisible in the Drive
 * UI, counts against the user's Drive storage, and is deleted when the user removes the app's access or deletes
 * "hidden app data" in Drive settings. Files are tagged with appProperties {app, fmt, created, platform, kid} (nothing personal).
 *
 * [http] = `createHttpClient("https://www.googleapis.com/")` from core:network (HTTPS only, timeouts, Authorization
 * header never logged). The token is passed per call and never stored here.
 */
class DriveAppDataClient(private val http: HttpClient, private val appId: String) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun list(token: String): List<RemoteBackup> = call {
        val text = http.get("drive/v3/files") {
            bearerAuth(token)
            parameter("spaces", "appDataFolder")
            parameter("fields", "files(id,size,appProperties)")
            parameter("pageSize", 100)
        }.bodyAsText()
        json.decodeFromString(FileList.serializer(), text).files.mapNotNull { f ->
            val p = f.appProperties ?: return@mapNotNull null
            if (p["app"] != appId) return@mapNotNull null
            val created = p["created"]?.toLongOrNull() ?: return@mapNotNull null
            RemoteBackup(f.id, created, f.size?.toLongOrNull() ?: 0, p["platform"].orEmpty(), p["kid"].orEmpty())
        }.sortedByDescending { it.createdMs }
    }

    /** Resumable upload in one PUT (works for any size up to [BackupPayload.MAX_BYTES]). Returns the file id. */
    suspend fun upload(token: String, bytes: ByteArray, createdMs: Long, platform: String, format: Int, kid: String): String = call {
        val meta = buildJsonObject {
            put("name", "backup-$createdMs.cfbk")
            put("parents", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("appDataFolder")) })
            put("appProperties", buildJsonObject {
                put("app", appId); put("fmt", format.toString()); put("created", createdMs.toString()); put("platform", platform); put("kid", kid)
            })
        }.toString()
        val start = http.post("upload/drive/v3/files") {
            bearerAuth(token)
            parameter("uploadType", "resumable")
            header("X-Upload-Content-Type", "application/octet-stream")
            header("X-Upload-Content-Length", bytes.size.toString())
            contentType(ContentType.Application.Json)
            setBody(meta)
        }
        val session = start.headers[HttpHeaders.Location]?.let(::Url)
            ?: throw DriveException(DriveException.Kind.FAILED)
        // The session URI must stay on Google's upload host before the token is sent to it.
        if (session.protocol != URLProtocol.HTTPS || session.host != "www.googleapis.com") throw DriveException(DriveException.Kind.FAILED)
        val done = http.put(session.toString()) {
            bearerAuth(token)
            contentType(ContentType.Application.OctetStream)
            setBody(bytes)
        }.bodyAsText()
        json.decodeFromString(DriveFile.serializer(), done).id
    }

    /** Refuses anything larger than [maxBytes] without reading it all into memory. */
    suspend fun download(token: String, id: String, maxBytes: Long): ByteArray = call {
        require(id.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        http.prepareGet("drive/v3/files/$id") {
            bearerAuth(token)
            parameter("alt", "media")
        }.execute { response ->
            val declared = response.contentLength()
            if (declared != null && declared > maxBytes) throw DriveException(DriveException.Kind.TOO_LARGE)
            val bytes = response.bodyAsChannel().readRemaining(maxBytes + 1).readByteArray()
            if (bytes.size > maxBytes) throw DriveException(DriveException.Kind.TOO_LARGE)
            bytes
        }
    }

    suspend fun delete(token: String, id: String) = call {
        require(id.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        http.delete("drive/v3/files/$id") { bearerAuth(token) }
        Unit
    }

    /** Ends the app's access to the user's Drive (also on Google's side). Best effort. */
    suspend fun revoke(token: String) {
        runCatching { http.submitForm("https://oauth2.googleapis.com/revoke", parameters { append("token", token) }) }
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: DriveException) {
        throw e
    } catch (e: ResponseException) {
        val status = e.response.status
        val body = runCatching { e.response.bodyAsText().take(2_000) }.getOrDefault("")
        throw DriveException(
            when {
                status == HttpStatusCode.Unauthorized -> DriveException.Kind.UNAUTHORIZED
                status == HttpStatusCode.Forbidden && "storageQuotaExceeded" in body -> DriveException.Kind.QUOTA_FULL
                else -> DriveException.Kind.FAILED
            },
            e,
        )
    } catch (e: IOException) {
        throw DriveException(DriveException.Kind.OFFLINE, e)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: IllegalArgumentException) {
        // Includes SerializationException: Google answered with something we do not understand.
        throw DriveException(DriveException.Kind.FAILED, e)
    } catch (e: Exception) {
        // Engine timeouts/DNS errors are not always IOExceptions on every platform.
        throw DriveException(DriveException.Kind.OFFLINE, e)
    }

    @Serializable private data class FileList(val files: List<DriveFile> = emptyList())
    @Serializable private data class DriveFile(val id: String, val size: String? = null, val appProperties: Map<String, String>? = null)
}
