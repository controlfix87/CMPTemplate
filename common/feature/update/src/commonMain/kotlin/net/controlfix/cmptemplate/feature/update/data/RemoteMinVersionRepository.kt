package net.controlfix.cmptemplate.feature.update.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import net.controlfix.cmptemplate.core.datastore.RemoteConfigCache
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.model.AppVersion
import net.controlfix.cmptemplate.core.model.MinVersionGate
import net.controlfix.cmptemplate.core.model.VersionGate
import net.controlfix.cmptemplate.core.network.RemoteAnswer
import net.controlfix.cmptemplate.core.network.RemoteConfigClient
import net.controlfix.cmptemplate.feature.update.domain.MinVersionRepository

/**
 * `GET /v1/min-version?app=<release id>&version=<numeric core>`. The last good answer is cached: offline with a
 * cached block stays blocked, offline with no cache is allowed. A 304, a failure or an unreadable answer keeps
 * what is cached. Sends only the app id and version; debug builds send no version (they never raise the admin's
 * "Newest version seen"), but they get the gate.
 */
class RemoteMinVersionRepository(
    private val client: RemoteConfigClient,
    private val cache: RemoteConfigCache,
    private val app: AppInfo,
    private val clock: () -> Long,
) : MinVersionRepository {
    private val state = MutableStateFlow<VersionGate?>(null)
    override val gate: StateFlow<VersionGate?> = state.asStateFlow()
    private val lock = Mutex()
    private var lastAsked: Long? = null

    override suspend fun load() {
        // A broken or slow file must not hold the splash: no answer in time = no cached minimum.
        val cached = withTimeoutOrNull(CACHE_TIMEOUT_MS) { cache.read(KEY) }
        if (state.value == null) state.value = decide(cached?.body?.let(::parse))
    }

    override suspend fun refreshIfStale() = lock.withLock {
        val gap = if (state.value is VersionGate.Blocked) BLOCKED_GAP_MS else STALE_MS
        val now = clock()
        lastAsked?.let { if (now - it in 0 until gap) return@withLock }
        lastAsked = now
        val sent = if (app.flavor.endsWith("debug")) "" else AppVersion.core(app.version).orEmpty()
        val query = mapOf("app" to app.id.removeSuffix(".debug"), "version" to sent)
        val answer = client.get("v1/min-version", query, cache.read(KEY)?.etag)
        if (answer !is RemoteAnswer.Fresh) return@withLock
        val parsed = parse(answer.body) ?: return@withLock
        runCatching { cache.write(KEY, answer.body, answer.etag, now) }
        state.value = decide(parsed)
    }

    private fun decide(answer: Minimum?) = MinVersionGate.decide(app.version, answer?.version)

    /** A readable answer; [version] null = the owner set no minimum. */
    internal data class Minimum(val version: String?)

    companion object {
        const val STALE_MS = 30 * 60 * 1000L
        const val BLOCKED_GAP_MS = 60 * 1000L
        const val CACHE_TIMEOUT_MS = 1_500L
        private const val KEY = "minversion"
        private const val MAX_BODY = 4096

        /** {"minVersion":"1.4"} = that minimum; {} = none; anything else = null (ignored, never blocks by itself). */
        internal fun parse(body: String): Minimum? {
            if (body.length > MAX_BODY) return null
            val o = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
            val raw = o["minVersion"] ?: return Minimum(null)
            val v = (raw as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            return if (AppVersion.isValid(v)) Minimum(v) else null
        }
    }
}
