package net.controlfix.cmptemplate.feature.about.data

import net.controlfix.cmptemplate.core.datastore.RemoteConfigCache
import net.controlfix.cmptemplate.core.model.AboutInfo
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.network.RemoteAnswer
import net.controlfix.cmptemplate.core.network.RemoteConfig
import net.controlfix.cmptemplate.core.network.RemoteConfigClient
import net.controlfix.cmptemplate.feature.about.domain.AboutRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * `GET /v1/about?app=<id>&lang=<xx>` on the ControlFix RemoteConfig server, so the owner can change the About
 * sheet (texts, "Made by" logo, links) without a new app version. The answer is checked field by field
 * ([AboutInfo.sanitized]) before it is cached; the cache keeps one copy per language with its ETag, so most
 * refreshes are a 304. Offline or on any error the cached copy stays; with no cache the built-in texts show.
 * The server learns only the app id and the language.
 */
class RemoteAboutRepository(
    private val client: RemoteConfigClient,
    private val cache: RemoteConfigCache,
    private val app: AppInfo,
    private val clock: () -> Long,
) : AboutRepository {
    private val lock = Mutex()

    override fun about(lang: String): Flow<AboutInfo?> = cache.observe(key(lang)).map { it?.let { c -> parse(c.body) } }

    override suspend fun refresh(lang: String, force: Boolean) {
        if (!LANG.matches(lang)) return
        lock.withLock {
            val key = key(lang)
            val cached = cache.read(key)
            val now = clock()
            if (!force && cached != null && now - cached.checkedAt in 0 until STALE_MS) return
            when (val r = client.get("v1/about", mapOf("app" to app.id, "lang" to lang), cached?.etag)) {
                is RemoteAnswer.Fresh -> if (parse(r.body) != null) cache.write(key, r.body, r.etag, now)
                RemoteAnswer.NotModified -> cache.touch(key, now)
                RemoteAnswer.Failed -> Unit
            }
        }
    }

    private fun key(lang: String) = "about.$lang"

    companion object {
        const val STALE_MS = 30 * 60 * 1000L
        private val LANG = Regex("^[a-z]{2,3}$")
        private val json = Json { ignoreUnknownKeys = true }

        /** The server's answer `{"about":{...},"rev":N}` → checked content; null when it is not that shape. */
        fun parse(body: String): AboutInfo? = runCatching {
            val o = json.parseToJsonElement(body).jsonObject["about"]?.jsonObject ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            AboutInfo(
                title = s("title"), tagline = s("tagline"), body = s("body"), madeBy = s("madeBy"),
                logoLight = s("logoLight"), logoDark = s("logoDark"), logoAlt = s("logoAlt"),
                website = s("website"), websiteLabel = s("websiteLabel"),
                email = s("email"), emailLabel = s("emailLabel"),
                privacy = s("privacy"), privacyLabel = s("privacyLabel"),
            ).sanitized(RemoteConfig.HOST)
        }.getOrNull()
    }
}
