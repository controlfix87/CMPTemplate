package net.controlfix.cmptemplate.feature.ads.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonArray
import net.controlfix.cmptemplate.core.model.BannerCounters
import net.controlfix.cmptemplate.core.model.BannerFlush
import net.controlfix.cmptemplate.core.model.BannerStatEvent
import net.controlfix.cmptemplate.core.model.BannerStats
import net.controlfix.cmptemplate.core.model.PromoBanner

/**
 * Anonymous banner counters: per UTC day, banner and place, how many views and taps. Kept in DataStore and sent
 * with the banner refresh, at most once every 6 hours, in requests of at most 50 events; what was accepted is
 * subtracted, on failure everything stays, days older than 14 are dropped. No identifier, no time of day.
 */
class BannerAnalytics(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val send: suspend (String) -> Boolean,
) : BannerStats {
    private val flushLock = Mutex()

    override fun recordView(banner: PromoBanner) = record(banner, 1, 0)

    override fun recordTap(banner: PromoBanner) = record(banner, 0, 1)

    private fun record(banner: PromoBanner, views: Int, taps: Int) {
        val key = BannerCounters.keyOf(banner, now()) ?: return
        scope.launch {
            runCatching { store.edit { it[PENDING] = BannerCounters.decode(it[PENDING]).add(key, views, taps).encode() } }
        }
    }

    suspend fun pending(): BannerCounters = BannerCounters.decode(store.data.first()[PENDING])

    suspend fun flushIfDue(app: String, version: String) {
        try {
            flushLock.withLock {
                val t = now()
                val today = BannerCounters.today(t)
                store.edit { it[PENDING] = BannerCounters.decode(it[PENDING]).prune(today).encode() }
                val prefs = store.data.first()
                val batches = BannerCounters.decode(prefs[PENDING]).batches(today)
                if (app.isEmpty() || version.isEmpty() || !BannerFlush.isDue(batches.isNotEmpty(), prefs[ATTEMPT_AT] ?: 0, t)) return
                store.edit { it[ATTEMPT_AT] = t }
                for (batch in batches.take(MAX_REQUESTS)) {
                    if (!send(body(app, version.take(30), batch))) break
                    store.edit { it[PENDING] = BannerCounters.decode(it[PENDING]).minus(batch).encode() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Counters are never worth an error: they stay for the next try.
        }
    }

    companion object {
        private const val MAX_REQUESTS = 5
        private val PENDING = stringPreferencesKey("pending")
        private val ATTEMPT_AT = longPreferencesKey("attempt_at")

        /** The request body: the app id and version and the events, nothing else. */
        fun body(app: String, version: String, events: List<BannerStatEvent>): String = buildJsonObject {
            put("app", app)
            put("version", version)
            putJsonArray("events") {
                events.forEach {
                    addJsonObject {
                        put("day", it.key.day)
                        put("banner", it.key.banner)
                        put("location", it.key.location)
                        put("views", it.views)
                        put("taps", it.taps)
                    }
                }
            }
        }.toString()
    }
}
