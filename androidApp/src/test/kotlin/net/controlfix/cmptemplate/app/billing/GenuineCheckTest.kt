package net.controlfix.cmptemplate.app.billing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenuineCheckTest {
    private var clock = 1_795_000_000_000L
    private var asked = 0

    private class Store(var record: GenuineRecord = GenuineRecord()) : GenuineStore {
        override suspend fun read() = record
        override suspend fun write(record: GenuineRecord) {
            this.record = record
        }
    }

    private class Server(private val challenge: String?) : EntitlementServer {
        override suspend fun challenge() = challenge
        override suspend fun verify(purchaseToken: String, productId: String, integrityToken: String, challenge: String) = VerifyResult.Unreachable
        override suspend fun vip(identifier: String, integrityToken: String, challenge: String) = VerifyResult.Unreachable
        override suspend fun ping(version: String, tier: String, firstWeek: Boolean, firstMonth: Boolean, lease: String?) = true
    }

    private fun check(answer: GenuineResult, store: Store = Store(), token: String? = "token", challenge: String? = "challenge", enabled: Boolean = true) =
        GenuineCheck(
            server = Server(challenge),
            genuineServer = { _, _ -> asked++; answer },
            integrity = { token },
            store = store,
            scope = CoroutineScope(Dispatchers.Unconfined),
            enabled = { enabled },
            now = { clock },
        )

    @Test fun anExplicitRefusalIsRemembered() {
        val store = Store()
        val c = check(GenuineResult.Refused, store)
        c.refreshIfDue()
        assertTrue(c.refused.value)
        assertEquals(GenuineRecord(refused = true, answeredAt = clock), store.record)
    }

    @Test fun aRefusedCopyAsksAgainAfterTheRetryGapAndRecovers() {
        val store = Store(GenuineRecord(refused = true, answeredAt = clock))
        val c = check(GenuineResult.Genuine, store)
        c.refreshIfDue()
        assertTrue(c.refused.value)
        assertEquals(0, asked)
        clock += GenuineCheck.RETRY_MS
        c.refreshIfDue()
        assertFalse(c.refused.value)
        assertFalse(store.record.refused)
    }

    @Test fun noAnswerNoChallengeOrNoTokenChangesNothing() {
        for (check in listOf(
            { s: Store -> check(GenuineResult.Unreachable, s) },
            { s: Store -> check(GenuineResult.Refused, s, challenge = null) },
            { s: Store -> check(GenuineResult.Refused, s, token = null) },
        )) {
            val store = Store()
            check(store).refreshIfDue()
            assertEquals(GenuineRecord(), store.record)
        }
    }

    @Test fun switchedOffItAsksNobody() {
        check(GenuineResult.Refused, enabled = false).refreshIfDue()
        assertEquals(0, asked)
    }

    @Test fun oneDefiniteAnswerADay() {
        val c = check(GenuineResult.Genuine)
        c.refreshIfDue()
        clock += GenuineCheck.DAY_MS - 1
        c.refreshIfDue()
        assertEquals(1, asked)
        clock += 2
        c.refreshIfDue()
        assertEquals(2, asked)
    }
}
