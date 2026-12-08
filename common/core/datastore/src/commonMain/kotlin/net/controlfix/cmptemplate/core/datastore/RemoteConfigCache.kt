package net.controlfix.cmptemplate.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** File name of the config server's cache, next to the settings file (its own DataStore, never the settings one). */
const val REMOTE_CONFIG_FILE = "remote_config.preferences_pb"

/** One cached answer of the config server: its body, ETag and when it was last confirmed (epoch ms). */
data class CachedAnswer(val body: String, val etag: String?, val checkedAt: Long)

/**
 * The last good answer of the ControlFix RemoteConfig server per [key] (e.g. `about.he`), so the app shows
 * it at once, offline and after a restart. Only answers the caller has already parsed and accepted are stored.
 */
class RemoteConfigCache(private val store: DataStore<Preferences>) {
    fun observe(key: String): Flow<CachedAnswer?> = store.data
        .catch { emit(emptyPreferences()) }
        .map { it.read(key) }
        .distinctUntilChanged()

    suspend fun read(key: String): CachedAnswer? = runCatching { store.data.first().read(key) }.getOrNull()

    suspend fun write(key: String, body: String, etag: String?, at: Long) {
        store.edit {
            it[bodyKey(key)] = body
            if (etag != null) it[etagKey(key)] = etag else it.remove(etagKey(key))
            it[atKey(key)] = at
        }
    }

    /** A 304: the cached body is still current. */
    suspend fun touch(key: String, at: Long) {
        store.edit { if (it[bodyKey(key)] != null) it[atKey(key)] = at }
    }

    private fun Preferences.read(key: String): CachedAnswer? {
        val body = this[bodyKey(key)] ?: return null
        return CachedAnswer(body, this[etagKey(key)], this[atKey(key)] ?: 0L)
    }

    companion object {
        /** For tests and previews: the same cache without a file. */
        fun inMemory(): RemoteConfigCache = RemoteConfigCache(MemoryPreferencesStore())
    }

    private fun bodyKey(k: String) = stringPreferencesKey("$k.body")
    private fun etagKey(k: String) = stringPreferencesKey("$k.etag")
    private fun atKey(k: String) = longPreferencesKey("$k.at")
}

private class MemoryPreferencesStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(state.value).let { (it as? MutablePreferences)?.toPreferences() ?: it }.also { state.value = it }
}
