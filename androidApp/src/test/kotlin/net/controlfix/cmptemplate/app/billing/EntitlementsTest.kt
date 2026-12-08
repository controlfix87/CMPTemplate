package net.controlfix.cmptemplate.app.billing

import android.app.Activity
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.DonationOutcome
import net.controlfix.cmptemplate.core.model.DonationStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

private const val APP = "com.controlfix.lockie"
/** The server's signed vector was made for the retired product; the reader works for any set of products. */
private val REMOVE_ADS = setOf("remove_ads")
private const val VECTOR_APP = "com.controlfix.tokencontrol.app"

/** A lease signed by the server's own code (ControlFix-RemoteConfig `signLease`, throwaway key), for the format contract. */
private const val SERVER_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEn+WpvNG2Nnw0gWBF5cHdnSyu2w8A2u1HMLzAxs6NCCn3S0LcIf2jK1BX1Ks2Sb8a8d28jUMrx2raXa+Zplkq8g=="
private const val SERVER_LEASE =
    "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJoIiwiYXBwIjoiY29tLmNvbnRyb2xmaXgudG9rZW5jb250cm9sLmFwcCIsInByb2R1Y3QiOiJyZW1vdmVfYWRzIiwiaWF0IjoxNzk1MDAwMDAwLCJleHAiOjE3OTYyMDk2MDB9.STRnDCWZxqvHc3AkUrcP4dzrzV3kOhvbI_sM3NG0hksa7Ju9D5tXynm2sO-seDYYiMOUiWWmh955WABh2-E59Q"

/** Java signs DER; the server sends raw r‖s. */
private class Signer {
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val publicKey: String = Base64.getEncoder().encodeToString(pair.public.encoded)

    fun lease(issuedAtMs: Long, app: String = APP, product: String = "donate_2"): String {
        val url = Base64.getUrlEncoder().withoutPadding()
        val body = url.encodeToString("""{"alg":"ES256"}""".toByteArray()) + "." +
            url.encodeToString("""{"app":"$app","product":"$product","iat":${issuedAtMs / 1000},"exp":${issuedAtMs / 1000 + 14 * 86400}}""".toByteArray())
        val der = Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(body.toByteArray())
            sign()
        }
        var at = 2
        fun integer(): ByteArray {
            val length = der[at + 1].toInt()
            val bytes = der.copyOfRange(at + 2, at + 2 + length).dropWhile { it == 0.toByte() }.toByteArray()
            at += 2 + length
            return ByteArray(32 - bytes.size) + bytes
        }
        return body + "." + url.encodeToString(integer() + integer())
    }
}

private class FakePlay(var answer: PlayPurchase = PlayPurchase.None) : PlayStore {
    override var onChanged: () -> Unit = {}
    override var onFailed: (Int) -> Unit = {}
    val bought = mutableListOf<String>()
    var launchCode = 0
    override suspend fun purchase() = answer
    override suspend fun prices() = mapOf("donate_1" to "₪3.90", "donate_2" to "₪7.90", "donate_3" to "₪11.90", "donate_5" to "₪19.90")
    override suspend fun buy(activity: Activity, productId: String): Int {
        bought += productId
        return launchCode
    }
}

private class FakeServer(var result: VerifyResult = VerifyResult.Unreachable, var challengeValue: String? = "c") : EntitlementServer {
    var verifications = 0
    val verified = mutableListOf<String>()
    val pings = mutableListOf<List<Any?>>()
    var vipResult: VerifyResult = VerifyResult.Refused
    var vipChecks = 0
    val vipIdentifiers = mutableListOf<String>()
    override suspend fun challenge() = challengeValue
    override suspend fun verify(purchaseToken: String, productId: String, integrityToken: String, challenge: String): VerifyResult {
        verifications++
        verified += productId
        return result
    }

    override suspend fun vip(identifier: String, integrityToken: String, challenge: String): VerifyResult {
        vipChecks++
        vipIdentifiers += identifier
        return vipResult
    }

    override suspend fun ping(version: String, tier: String, firstWeek: Boolean, firstMonth: Boolean, lease: String?): Boolean {
        pings += listOf(tier, firstWeek, firstMonth, lease != null)
        return true
    }
}

private class MemoryStore(var value: String? = null) : EntitlementStore {
    var day: String? = null
    var vipCheckMs = 0L
    override suspend fun lease() = value
    override suspend fun setLease(lease: String?) {
        value = lease
    }

    override suspend fun lastPingDay() = day
    override suspend fun setLastPingDay(day: String) {
        this.day = day
    }

    override suspend fun lastVipCheckMs() = vipCheckMs
    override suspend fun setLastVipCheckMs(ms: Long) {
        vipCheckMs = ms
    }
}

class EntitlementsTest {
    private val signer = Signer()
    private var now = 1_795_000_000_000L // 2026-11-18
    private val play = FakePlay()
    private val server = FakeServer()
    private val store = MemoryStore()
    private val purchased = PlayPurchase.Purchased("token", "{}", "sig", "donate_2")
    private var audience = AdAudience.ADULT
    private var integrityToken: String? = "integrity"

    private fun TestScope.entitlements(genuine: Boolean = true, installId: String = "install-id") = Entitlements(
        play, server, { integrityToken }, store, this, APP, { "1.0.0" }, genuine = { genuine }, leaseKey = signer.publicKey, audience = { audience },
        installId = { installId }, now = { now },
    )

    @Test fun theServersLeaseFormatIsRead() {
        val lease = LeaseVerifier.read(SERVER_LEASE, VECTOR_APP, REMOVE_ADS, SERVER_KEY)
        assertNotNull(lease)
        assertEquals(1_796_209_600_000L, lease!!.expiresAtMs)
        assertNull(LeaseVerifier.read(SERVER_LEASE, "other", REMOVE_ADS, SERVER_KEY))
        assertNull("another key", LeaseVerifier.read(SERVER_LEASE, VECTOR_APP, REMOVE_ADS, signer.publicKey))
        val parts = SERVER_LEASE.split(".")
        assertNull("changed claims", LeaseVerifier.read("${parts[0]}.${parts[1].dropLast(2)}AA.${parts[2]}", VECTOR_APP, REMOVE_ADS, SERVER_KEY))
        assertNull(LeaseVerifier.read("a.b.c", APP, REMOVE_ADS, SERVER_KEY))
        assertNull(LeaseVerifier.read(null, APP, Entitlements.PRODUCTS))
    }

    @Test fun noPurchaseIsFreeWithPlaysPrices() = runTest {
        val e = entitlements()
        e.refresh()
        assertEquals(Tier.FREE, e.state.value.tier)
        assertEquals(listOf("donate_1", "donate_2", "donate_3", "donate_5"), e.state.value.offered.map { it.id })
        assertEquals("₪7.90", e.state.value.prices["donate_2"])
    }

    @Test fun aVipGrantMakesASupporterBySendingThisInstallsOwnIdentifier() = runTest {
        server.vipResult = VerifyResult.Granted(signer.lease(now, product = "vip"))
        val e = entitlements(installId = "my-install-id")
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        assertEquals(listOf("my-install-id"), server.vipIdentifiers)
        assertEquals(0, server.verifications) // no purchase was involved
    }

    @Test fun notOnTheOwnersVipListChangesNothingAndIsNotCheckedAgainWithinADay() = runTest {
        val e = entitlements()
        e.refresh()
        assertEquals(Tier.FREE, e.state.value.tier)
        assertEquals(1, server.vipChecks)
        now += 60_000
        e.refresh()
        assertEquals(1, server.vipChecks) // too soon to ask again
        now += Entitlements.VIP_RETRY_MS
        e.refresh()
        assertEquals(2, server.vipChecks)
    }

    @Test fun aGenuineDonationSupporterIsNeverAskedAboutVipAndAForeignCopyNeverAsksEither() = runTest {
        play.answer = purchased
        server.result = VerifyResult.Granted(signer.lease(now))
        val supporter = entitlements()
        supporter.refresh()
        assertEquals(Tier.SUPPORTER, supporter.state.value.tier)
        assertEquals(0, server.vipChecks)
        server.vipChecks = 0
        val foreign = entitlements(genuine = false)
        foreign.refresh()
        assertEquals(0, server.vipChecks)
    }

    @Test fun theLockScreensRefreshKnowsTheTierWithoutCountingAnOpen() = runTest {
        // The lock screen reads the tier with refresh() alone; only opening the app (onAppOpened) counts a day.
        val e = entitlements()
        assertEquals(Tier.LOADING, e.state.value.tier)
        e.refresh()
        assertEquals(Tier.FREE, e.state.value.tier)
        assertEquals(emptyList<List<Any?>>(), server.pings)
    }

    @Test fun aVerifiedDonationMakesASupporterAndIsNotReverifiedWithinADay() = runTest {
        play.answer = purchased
        server.result = VerifyResult.Granted(signer.lease(now))
        val e = entitlements()
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        now += 60_000
        e.refresh()
        assertEquals(1, server.verifications)
        now += Entitlements.RENEW_AFTER_MS
        e.refresh()
        assertEquals(2, server.verifications)
    }

    @Test fun aDonationAloneNeverMakesASupporter() = runTest {
        play.answer = purchased
        for (result in listOf(VerifyResult.Unreachable, VerifyResult.Refused, VerifyResult.Pending, VerifyResult.Granted("a.b.c"), VerifyResult.Granted(Signer().lease(now)))) {
            server.result = result
            val e = entitlements()
            e.refresh()
            assertEquals(result.toString(), Tier.FREE, e.state.value.tier)
        }
    }

    @Test fun aSupporterStaysOneOfflineAndThroughARefusedOrPendingNewPurchase() = runTest {
        store.value = signer.lease(now)
        // 18 days later: past the lease's 14 days, inside the 7-day offline grace.
        now += 18 * Entitlements.RENEW_AFTER_MS
        play.answer = purchased
        server.result = VerifyResult.Unreachable
        val e = entitlements()
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        play.answer = PlayPurchase.Unknown
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        play.answer = purchased
        server.result = VerifyResult.Refused
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        assertNotNull(store.value)
        play.answer = PlayPurchase.Pending
        e.refresh()
        assertEquals(true to Tier.SUPPORTER, e.state.value.pending to e.state.value.tier)
        assertNotNull(store.value)
        // A valid lease survives Play reporting no purchase: Play forgets a donation the moment the server consumes it.
        store.value = signer.lease(now)
        play.answer = PlayPurchase.None
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        assertNotNull(store.value)
    }

    @Test fun pendingGrantsNothingAndAForeignCopyIsNeverASupporter() = runTest {
        play.answer = PlayPurchase.Pending
        val e = entitlements()
        e.refresh()
        assertEquals(true to Tier.FREE, e.state.value.pending to e.state.value.tier)
        store.value = signer.lease(now)
        play.answer = purchased
        server.result = VerifyResult.Granted(signer.lease(now))
        val foreign = entitlements(genuine = false)
        foreign.refresh()
        assertEquals(Tier.FREE, foreign.state.value.tier)
    }

    @Test fun nothingIsSoldWhileTheServerCannotVerify() = runTest {
        server.challengeValue = null
        val e = entitlements()
        e.donate(Activity(), "donate_2")
        advanceUntilIdle()
        assertEquals(emptyList<String>() to DonationStatus.UNAVAILABLE, play.bought to e.state.value.notice)
    }

    @Test fun onlyTheFourDonationsCanBeBought() = runTest {
        val e = entitlements()
        e.donate(Activity(), "remove_ads")
        e.donate(Activity(), "donate_9")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), play.bought)
        e.donate(Activity(), "donate_2")
        e.donate(Activity(), "donate_5")
        advanceUntilIdle()
        assertEquals(listOf("donate_2", "donate_5"), play.bought)
    }

    @Test fun theSameAmountCanBeDonatedAgainRightAfter() = runTest {
        play.answer = purchased
        server.result = VerifyResult.Granted(signer.lease(now))
        val e = entitlements()
        e.refresh()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        // Play forgets the consumed purchase at once; a repeat tap on the same amount is still allowed.
        play.answer = PlayPurchase.None
        e.donate(Activity(), "donate_2")
        advanceUntilIdle()
        assertEquals(listOf("donate_2"), play.bought)
    }

    @Test fun theDonationBoughtHereIsThankedAndTheServerGetsItsProductId() = runTest {
        val e = entitlements()
        e.refresh()
        e.donate(Activity(), "donate_3")
        advanceUntilIdle()
        assertEquals(listOf("donate_3"), play.bought)
        // Play reports the purchase.
        play.answer = PlayPurchase.Purchased("token", "{}", "sig", "donate_3")
        server.result = VerifyResult.Granted(signer.lease(now, product = "donate_3"))
        play.onChanged()
        advanceUntilIdle()
        assertEquals(DonationStatus.THANKS, e.state.value.notice)
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        assertEquals(listOf("donate_3"), server.verified)
        e.clearNotice()
        assertEquals(DonationStatus.IDLE, e.state.value.notice)
    }

    @Test fun unlockedFiresOnceForAFreshVerifiedDonationButNotOnARestoredCacheOrARenewal() = runTest {
        // A lease already on the phone from a previous session: restoring it from cache is not a new unlock.
        store.value = signer.lease(now)
        val events = mutableListOf<Unit>()
        val e = entitlements()
        val job = launch { e.unlocked.collect { events.add(Unit) } }
        advanceUntilIdle()
        e.refresh()
        advanceUntilIdle()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        assertEquals(0, events.size)
        // A fresh purchase the server verifies right now: that is a real unlock, worth celebrating.
        play.answer = purchased
        server.result = VerifyResult.Granted(signer.lease(now))
        e.refresh(force = true)
        advanceUntilIdle()
        assertEquals(1, events.size)
        // Within the renew window no server call happens again: no extra celebration either.
        now += 60_000
        e.refresh()
        advanceUntilIdle()
        assertEquals(1, events.size)
        job.cancel()
    }

    @Test fun unlockedFiresOnceForAFreshVipGrant() = runTest {
        server.vipResult = VerifyResult.Granted(signer.lease(now, product = "vip"))
        val events = mutableListOf<Unit>()
        val e = entitlements()
        val job = launch { e.unlocked.collect { events.add(Unit) } }
        advanceUntilIdle()
        e.refresh()
        advanceUntilIdle()
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        assertEquals(1, events.size)
        job.cancel()
    }

    @Test fun aLeaseOlderThanItsExpiryPlusTheGraceNoLongerMakesASupporterOffline() = runTest {
        store.value = signer.lease(now)
        now += 22 * Entitlements.RENEW_AFTER_MS
        play.answer = purchased
        server.result = VerifyResult.Unreachable
        val e = entitlements()
        e.refresh()
        assertEquals(Tier.FREE, e.state.value.tier)
        // Online again: a fresh lease from the server restores it.
        server.result = VerifyResult.Granted(signer.lease(now))
        e.refresh(force = true)
        assertEquals(Tier.SUPPORTER, e.state.value.tier)
        // A lease the server hands out already expired is not accepted.
        val old = entitlements()
        store.value = null
        server.result = VerifyResult.Granted(signer.lease(now - 30 * Entitlements.RENEW_AFTER_MS))
        old.refresh(force = true)
        assertEquals(Tier.FREE, old.state.value.tier)
    }

    @Test fun noDonationStartsWithoutAPlayIntegrityToken() = runTest {
        integrityToken = null
        val e = entitlements()
        e.donate(Activity(), "donate_2")
        advanceUntilIdle()
        assertEquals(emptyList<String>() to DonationStatus.VERIFY_FAILED, play.bought to e.state.value.notice)
        // With a token it starts.
        integrityToken = "integrity"
        e.donate(Activity(), "donate_2")
        advanceUntilIdle()
        assertEquals(listOf("donate_2"), play.bought)
    }

    @Test fun anyOfTheFourProductsIsAcceptedInALeaseAndNothingElse() {
        for (id in listOf("donate_1", "donate_2", "donate_3", "donate_5")) {
            assertNotNull(id, LeaseVerifier.read(signer.lease(now, product = id), APP, Entitlements.PRODUCTS, signer.publicKey))
        }
        assertNull(LeaseVerifier.read(signer.lease(now, product = "remove_ads"), APP, Entitlements.PRODUCTS, signer.publicKey))
        assertNull(LeaseVerifier.read(signer.lease(now, product = "donate_4"), APP, Entitlements.PRODUCTS, signer.publicKey))
    }

    @Test fun cancelledOfflineAndPendingAreReported() = runTest {
        val e = entitlements()
        e.refresh()
        e.donate(Activity(), "donate_1")
        advanceUntilIdle()
        play.onFailed(DonationOutcome.USER_CANCELED)
        assertEquals(DonationStatus.CANCELLED, e.state.value.notice)
        play.onFailed(DonationOutcome.NETWORK_ERROR)
        assertEquals(DonationStatus.OFFLINE, e.state.value.notice)
        play.onFailed(DonationOutcome.BILLING_UNAVAILABLE)
        assertEquals(DonationStatus.UNAVAILABLE, e.state.value.notice)
        e.donate(Activity(), "donate_1")
        advanceUntilIdle()
        play.answer = PlayPurchase.Pending
        play.onChanged()
        advanceUntilIdle()
        assertEquals(DonationStatus.PENDING, e.state.value.notice)
        assertEquals(Tier.FREE, e.state.value.tier)
    }

    @Test fun oneAnonymousCountPerDayWithWeekAndMonthFlags() = runTest {
        val e = entitlements()
        e.refresh()
        e.countOpen()
        e.countOpen()
        now += Entitlements.RENEW_AFTER_MS // Thursday: same week and month
        e.countOpen()
        now += 5 * Entitlements.RENEW_AFTER_MS // next Tuesday
        store.value = signer.lease(now)
        play.answer = purchased
        server.result = VerifyResult.Unreachable
        e.refresh()
        e.countOpen()
        assertEquals(listOf(listOf("ads", true, true, false), listOf("ads", false, false, false), listOf("adfree", true, false, true)), server.pings)
    }

    @Test fun minorsAndNoAgeAreCountedApartAndWinOverAPurchase() = runTest {
        store.value = signer.lease(now)
        play.answer = purchased
        audience = AdAudience.MINOR
        val e = entitlements()
        e.refresh()
        e.countOpen()
        now += Entitlements.RENEW_AFTER_MS
        audience = AdAudience.NO_AGE
        e.countOpen()
        // No lease is sent with a minor or no-age count.
        assertEquals(listOf(listOf("minor", true, true, false), listOf("noage", false, false, false)), server.pings)
    }

    @Test fun nothingIsCountedBeforeTheAgeScreenIsAnswered() = runTest {
        audience = AdAudience.NOT_ANSWERED
        val e = entitlements()
        e.refresh()
        e.countOpen()
        assertEquals(emptyList<List<Any?>>(), server.pings)
        assertNull(store.day)
        // Answered later the same day: that day is counted.
        audience = AdAudience.MINOR
        e.countOpen()
        assertEquals(listOf(listOf("minor", true, true, false)), server.pings)
    }
}
