package net.controlfix.cmptemplate.app.billing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The server's answer to "is this a genuine copy?" (POST /v1/genuine/verify on the ControlFix worker). */
sealed interface GenuineResult {
    data object Genuine : GenuineResult

    /** An explicit "no": a version Play does not recognise (modified or re-signed), a wrong package or certificate. */
    data object Refused : GenuineResult

    /** No answer: offline, not set up for this app yet, rate limited, server error. Never a refusal. */
    data object Unreachable : GenuineResult
}

fun interface GenuineServer {
    suspend fun genuine(integrityToken: String, challenge: String): GenuineResult
}

/** What is remembered between launches: the last definite answer and when it came (0 = never). */
data class GenuineRecord(val refused: Boolean = false, val answeredAt: Long = 0)

interface GenuineStore {
    suspend fun read(): GenuineRecord
    suspend fun write(record: GenuineRecord)
}

class DataStoreGenuineStore(private val store: DataStore<Preferences>) : GenuineStore {
    override suspend fun read(): GenuineRecord = store.data.first().let { GenuineRecord(it[REFUSED] ?: false, it[ANSWERED] ?: 0L) }

    override suspend fun write(record: GenuineRecord) {
        store.edit {
            it[REFUSED] = record.refused
            it[ANSWERED] = record.answeredAt
        }
    }

    private companion object {
        val REFUSED = booleanPreferencesKey("refused")
        val ANSWERED = longPreferencesKey("answered_at")
    }
}

/**
 * The server half of the Play-only check: about once a day a Play Integrity token for a single-use challenge goes to
 * the ControlFix worker, which refuses only what is certain. A refusal is remembered until a later genuine answer;
 * anything else changes nothing, so a genuine user who is offline is never locked out. Off unless [enabled].
 */
class GenuineCheck(
    private val server: EntitlementServer,
    private val genuineServer: GenuineServer,
    private val integrity: Integrity,
    private val store: GenuineStore,
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _refused = MutableStateFlow(false)
    val refused: StateFlow<Boolean> = _refused.asStateFlow()
    private val lock = Mutex()
    private var lastTry = Long.MIN_VALUE / 2

    /** At start and on every return: shows what is remembered, and asks again when due (sooner while refused). */
    fun refreshIfDue() {
        if (!enabled()) return
        scope.launch {
            lock.withLock {
                val record = store.read()
                _refused.value = record.refused
                val t = now()
                val gap = if (record.refused) RETRY_MS else DAY_MS
                if (t - record.answeredAt < gap || t - lastTry < RETRY_MS) return@withLock
                lastTry = t
                ask()
            }
        }
    }

    private suspend fun ask() {
        val challenge = server.challenge() ?: return
        val token = integrity.token(challenge) ?: return
        val refused = when (genuineServer.genuine(token, challenge)) {
            GenuineResult.Genuine -> false
            GenuineResult.Refused -> true
            GenuineResult.Unreachable -> return
        }
        store.write(GenuineRecord(refused, now()))
        _refused.value = refused
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        const val RETRY_MS = 30L * 60 * 1000
    }
}
