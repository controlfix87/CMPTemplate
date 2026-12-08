package net.controlfix.cmptemplate.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class LocationRegistrationTest {
    private val day = LocationRegistration.MIN_GAP_MS
    private val fp = LocationRegistration.fingerprint("1.0", BannerLocations.ALL)

    @Test fun firstRunIsDue() {
        assertTrue(LocationRegistration.isDue(fp, RegistrationState(), nowMs = 1_000))
    }

    @Test fun unchangedListAndVersionIsNeverSentAgain() {
        assertFalse(LocationRegistration.isDue(fp, RegistrationState(sent = fp, attemptAtMs = 1), nowMs = 10 * day))
    }

    @Test fun changedVersionOrListWaitsForTheDailyLimit() {
        val state = RegistrationState(sent = fp, attemptAtMs = 1_000)
        val newVersion = LocationRegistration.fingerprint("1.1", BannerLocations.ALL)
        assertFalse(LocationRegistration.isDue(newVersion, state, nowMs = 1_000 + day - 1))
        assertTrue(LocationRegistration.isDue(newVersion, state, nowMs = 1_000 + day))
        val moreLocations = LocationRegistration.fingerprint("1.0", BannerLocations.ALL + BannerLocation("extra", "Extra"))
        assertTrue(LocationRegistration.isDue(moreLocations, state, nowMs = 1_000 + day))
    }

    @Test fun aFailedTryIsRepeatedOnlyAfterADay() {
        val failed = RegistrationState(sent = "", attemptAtMs = 5_000)
        assertFalse(LocationRegistration.isDue(fp, failed, nowMs = 5_000 + 3_600_000))
        assertTrue(LocationRegistration.isDue(fp, failed, nowMs = 5_000 + day))
    }

    @Test fun aClockSetBackDoesNotBlockForever() {
        assertTrue(LocationRegistration.isDue(fp, RegistrationState(attemptAtMs = 9_000_000), nowMs = 1_000))
    }

    @Test fun fingerprintIgnoresOrderButNotContent() {
        assertEquals(fp, LocationRegistration.fingerprint("1.0", BannerLocations.ALL.reversed()))
        assertNotEquals(fp, LocationRegistration.fingerprint("1.0", BannerLocations.ALL.drop(1)))
        assertNotEquals(fp, LocationRegistration.fingerprint("1.0", BannerLocations.ALL.map { it.copy(label = it.label + "!") }))
    }

    @Test fun theDeclaredListFitsWhatTheServerAccepts() {
        assertTrue(LocationRegistration.isValid(BannerLocations.ALL))
        assertFalse(BannerLocations.ALL.any { it.key.startsWith("dashboard") || it.key.contains("lock") })
    }

    @Test fun invalidListsAreRejected() {
        assertFalse(LocationRegistration.isValid(emptyList()))
        assertFalse(LocationRegistration.isValid(listOf(BannerLocation("Bad Key", "x"))))
        assertFalse(LocationRegistration.isValid(listOf(BannerLocation("a", ""))))
        assertFalse(LocationRegistration.isValid(listOf(BannerLocation("a", "x".repeat(61)))))
        assertFalse(LocationRegistration.isValid(listOf(BannerLocation("a", "x"), BannerLocation("a", "y"))))
        assertFalse(LocationRegistration.isValid((1..51).map { BannerLocation("k$it", "x") }))
        assertFalse(LocationRegistration.isValid(listOf(BannerLocation("k".repeat(41), "x"))))
    }

    @Test fun legacyPlacementNamesMapToKeys() {
        assertEquals("settings.top", BannerLocations.fromLegacy("settings_top"))
        assertEquals("detail.bottom", BannerLocations.fromLegacy("detail_bottom"))
        assertNull(BannerLocations.fromLegacy("dashboard_top"))
        assertNull(BannerLocations.fromLegacy(""))
    }
}
