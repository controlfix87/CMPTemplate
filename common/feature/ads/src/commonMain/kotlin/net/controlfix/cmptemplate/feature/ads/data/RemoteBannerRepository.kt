package net.controlfix.cmptemplate.feature.ads.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import net.controlfix.cmptemplate.core.datastore.RemoteConfigCache
import net.controlfix.cmptemplate.core.model.AppInfo
import net.controlfix.cmptemplate.core.model.BannerLocation
import net.controlfix.cmptemplate.core.model.BannerLocations
import net.controlfix.cmptemplate.core.model.LocationRegistration
import net.controlfix.cmptemplate.core.model.PromoBanner
import net.controlfix.cmptemplate.core.model.PromoSchedule
import net.controlfix.cmptemplate.core.model.RegistrationState
import net.controlfix.cmptemplate.core.network.RemoteAnswer
import net.controlfix.cmptemplate.core.network.RemoteConfig
import net.controlfix.cmptemplate.core.network.RemoteConfigClient
import net.controlfix.cmptemplate.feature.ads.domain.AdPlacements
import net.controlfix.cmptemplate.feature.ads.domain.BannerRepository

/**
 * The owner's banners and ad places from the config server. The app registers its [BannerLocations.ALL] (only
 * when the list or the version changed, at most once a day; the owner's banners reach a new place once the owner
 * approved it, AdMob is there from the start). The last answer is cached and shown at once; a fresh one is asked for at most every 30 minutes and
 * when the language changes. The server learns only the app id, language and version.
 */
class RemoteBannerRepository(
    private val client: RemoteConfigClient,
    private val cache: RemoteConfigCache,
    private val store: DataStore<Preferences>,
    private val app: AppInfo,
    private val language: () -> String,
    private val analytics: BannerAnalytics,
    private val clock: () -> Long,
    private val locations: List<BannerLocation> = BannerLocations.ALL,
) : BannerRepository {
    private val lock = Mutex()
    private var lastAsked: Long? = null
    private var lastLanguage: String? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    override val placements: Flow<AdPlacements> = cache.observe(KEY)
        .map { cached -> cached?.let { parse(it.body, locations) } ?: AdPlacements() }
        .transformLatest { all ->
            while (true) {
                val now = clock()
                emit(all.copy(banners = all.banners.filter { it.isLiveAt(now) }))
                val next = PromoSchedule.nextChange(all.banners, now) ?: break
                delay((next - now).coerceIn(0, MAX_WAIT_MS) + 500)
            }
        }
        .distinctUntilChanged()

    override suspend fun refresh() {
        try {
            lock.withLock {
                val lang = language()
                val now = clock()
                val due = lang != lastLanguage || lastAsked.let { it == null || now - it !in 0 until STALE_MS }
                if (due) {
                    lastAsked = now
                    lastLanguage = lang
                    registerIfDue(now)
                    fetch(lang, now)
                }
            }
            analytics.flushIfDue(app.id, app.version)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ads are never worth an error on screen.
        }
    }

    private suspend fun registerIfDue(now: Long) {
        val version = app.version.take(30)
        if (version.isEmpty() || !LocationRegistration.isValid(locations)) return
        val fingerprint = LocationRegistration.fingerprint(version, locations)
        val prefs = store.data.first()
        if (!LocationRegistration.isDue(fingerprint, RegistrationState(prefs[SENT].orEmpty(), prefs[ATTEMPT_AT] ?: 0), now)) return
        val accepted = client.post("v1/apps/${app.id}/locations", registrationBody(version, locations))
        store.edit {
            it[ATTEMPT_AT] = now
            if (accepted) it[SENT] = fingerprint
        }
    }

    private suspend fun fetch(lang: String, now: Long) {
        val query = mapOf("app" to app.id, "lang" to lang, "version" to app.version.take(30), "schedule" to "1")
        // The cached answer's ETag only counts for the language it was fetched in.
        val etag = cache.read(KEY)?.etag?.takeIf { store.data.first()[CACHED_LANGUAGE] == lang }
        when (val answer = client.get("v1/banners", query, etag)) {
            is RemoteAnswer.Fresh -> if (parse(answer.body, locations) != null) {
                cache.write(KEY, answer.body, answer.etag, now)
                store.edit { it[CACHED_LANGUAGE] = lang }
            }
            RemoteAnswer.NotModified -> cache.touch(KEY, now)
            RemoteAnswer.Failed -> Unit
        }
    }

    companion object {
        const val STALE_MS = 30 * 60 * 1000L
        private const val MAX_WAIT_MS = 6 * 60 * 60 * 1000L
        private const val KEY = "banners"
        private val SENT = stringPreferencesKey("locations_sent")
        private val ATTEMPT_AT = longPreferencesKey("locations_attempt_at")
        private val CACHED_LANGUAGE = stringPreferencesKey("banners_language")
        private val COLOR = Regex("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")

        fun registrationBody(version: String, list: List<BannerLocation>): String = buildJsonObject {
            put("version", version)
            putJsonArray("locations") { list.forEach { addJsonObject { put("key", it.key); put("label", it.label) } } }
        }.toString()

        /**
         * The server's answer, or null when it is not one. Anything malformed in it is dropped: a place this app does
         * not declare, no content, a link that is not https, an image that is not from the server's own host, a bad
         * colour or period.
         */
        fun parse(body: String, declared: List<BannerLocation> = BannerLocations.ALL): AdPlacements? {
            val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
            val keys = declared.map { it.key }.toSet()
            fun places(name: String) = (root[name] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                .filter { it in keys }.toSet()
            val banners = (root["banners"] as? JsonArray).orEmpty().mapNotNull { element ->
                val o = element as? JsonObject ?: return@mapNotNull null
                fun text(name: String) = (o[name] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                val location = text("location").ifEmpty { BannerLocations.fromLegacy(text("placement")).orEmpty() }
                if (location !in keys) return@mapNotNull null
                val image = text("image").takeIf { it.startsWith("https://${RemoteConfig.HOST}/") }
                val title = text("title").take(80)
                val message = text("text").take(240)
                if (image == null && title.isEmpty() && message.isEmpty()) return@mapNotNull null
                // "" = no limit; an unreadable time or an empty period drops the banner.
                fun time(v: String) = runCatching { Instant.parse(v).toEpochMilliseconds() }.getOrNull()
                val from = text("from")
                val until = text("until")
                val fromMs = if (from.isEmpty()) null else time(from) ?: return@mapNotNull null
                val untilMs = if (until.isEmpty()) null else time(until) ?: return@mapNotNull null
                if (fromMs != null && untilMs != null && untilMs <= fromMs) return@mapNotNull null
                PromoBanner(
                    id = text("id").take(80),
                    location = location,
                    title = title,
                    text = message,
                    image = image,
                    link = text("link").takeIf { it.startsWith("https://") },
                    color = text("color").takeIf { COLOR.matches(it) },
                    fromMs = fromMs,
                    untilMs = untilMs,
                    allAges = (o["allAges"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
                )
            }
            return AdPlacements(banners, places("off"))
        }
    }
}
