package net.controlfix.cmptemplate.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AgeGateTest {
    private val il = listOf("IL")

    private fun audience(year: Int, month: Int, today: Day, countries: List<String?> = il) =
        AgeGate.audience(AgeAnswer.Born(year, month), today, countries)

    // The screen asks one question: "are you N or older?" (N = the ads age of the device's countries).
    @Test fun theScreenAsksTheAdsAgeOfTheCountries() {
        // Ads are not alcohol: 18 everywhere, also the US, Canada and an unknown country.
        assertEquals(18, AgeGate.askedAge(il))
        assertEquals(18, AgeGate.askedAge(listOf("IL", "US", "CA", "SG")))
        assertEquals(18, AgeGate.askedAge(emptyList()))
        assertEquals(18, AgeOfMajority.UNKNOWN_COUNTRY)
    }

    @Test fun olderAnswerIsAnAdultOnlyWhileTheAskedAgeStillCovers() {
        val today = Day(2026, 11, 29)
        assertEquals(AdAudience.ADULT, AgeGate.audience(AgeAnswer.AtLeast(18), today, il))
        assertEquals(AdAudience.ADULT, AgeGate.audience(AgeAnswer.AtLeast(21), today, il)) // asked more than needed
        assertEquals(AdAudience.ADULT, AgeGate.audience(AgeAnswer.AtLeast(18), today, listOf("US")))
        assertEquals(AdAudience.ADULT, AgeGate.audience(AgeAnswer.AtLeast(18), today, emptyList()))
        // An answer to a LOWER age than today's ads age never counts (guards a future higher entry in the table).
        assertEquals(AdAudience.MINOR, AgeGate.audience(AgeAnswer.AtLeast(17), today, il))
    }

    @Test fun youngerAnswerIsAMinorForGood() {
        val today = Day(2026, 11, 29)
        assertEquals(AdAudience.MINOR, AgeGate.audience(AgeAnswer.Below, today, il))
        assertEquals(AdAudience.MINOR, AgeGate.audience(AgeAnswer.Below, Day(2060, 1, 1), il)) // no age is kept: no growing up
    }

    // LEGACY: answers stored by the old month/year screen still read as before.
    @Test fun adultOnlyFromTheMonthAfterTheBirthMonth() {
        val born = AgeAnswer.Born(2008, 11)
        assertFalse(AgeGate.isAdult(born, Day(2026, 10, 31), 18))
        assertFalse(AgeGate.isAdult(born, Day(2026, 11, 1), 18))
        assertFalse(AgeGate.isAdult(born, Day(2026, 11, 30), 18)) // birthday may be the 30th
        assertTrue(AgeGate.isAdult(born, Day(2026, 12, 1), 18))
    }

    @Test fun decemberBirthdayCrossesTheYear() {
        val born = AgeAnswer.Born(2008, 12)
        assertFalse(AgeGate.isAdult(born, Day(2026, 12, 31), 18))
        assertTrue(AgeGate.isAdult(born, Day(2027, 1, 1), 18))
    }

    @Test fun birthYearAloneNeverMakesAnAdult() {
        // The year the user turns 18: minor all year long until the month after the birth month.
        for (month in 1..12) assertEquals(AdAudience.MINOR, audience(2008, month, Day(2026, month, 28)))
    }

    @Test fun childrenTeensAndAdults() {
        val today = Day(2026, 11, 29)
        assertEquals(AdAudience.MINOR, audience(2020, 1, today))
        assertEquals(AdAudience.MINOR, audience(2013, 1, today)) // 13: still a minor
        assertEquals(AdAudience.MINOR, audience(2009, 1, today)) // 17
        assertEquals(AdAudience.ADULT, audience(2008, 1, today))
        assertEquals(AdAudience.ADULT, audience(1950, 6, today))
    }

    @Test fun notAnsweredAndDeclinedAreApart() {
        val today = Day(2026, 11, 29)
        assertEquals(AdAudience.NOT_ANSWERED, AgeGate.audience(null, today, il))
        assertEquals(AdAudience.NO_AGE, AgeGate.audience(AgeAnswer.Declined, today, il))
    }

    @Test fun impossibleAnswersAreNeverAdult() {
        val today = Day(2026, 11, 29)
        assertEquals(AdAudience.MINOR, audience(2027, 1, today))
        assertEquals(AdAudience.MINOR, audience(2026, 12, today))
        assertEquals(AdAudience.MINOR, audience(1800, 1, today))
        assertEquals(AdAudience.MINOR, audience(1990, 0, today))
        assertEquals(AdAudience.MINOR, audience(1990, 13, today))
    }

    @Test fun adModes() {
        assertTrue(AgeGate.MINORS_GET_CHILD_SAFE_ADS)
        assertEquals(AdMode.STANDARD, AgeGate.adMode(AdAudience.ADULT))
        assertEquals(AdMode.CHILD_SAFE, AgeGate.adMode(AdAudience.MINOR))
        assertEquals(AdMode.CHILD_SAFE, AgeGate.adMode(AdAudience.NO_AGE))
        assertEquals(AdMode.NONE, AgeGate.adMode(AdAudience.NOT_ANSWERED))
    }

    @Test fun onlyAdultsGetTheConsentFormAndStandardConfig() {
        assertTrue(AgeGate.consentFormAllowed(AdMode.STANDARD))
        assertFalse(AgeGate.consentFormAllowed(AdMode.CHILD_SAFE))
        assertFalse(AgeGate.consentFormAllowed(AdMode.NONE))
        assertEquals(AdConfig(childDirected = true, maxRating = "G"), AgeGate.adConfig(AdMode.CHILD_SAFE))
        assertEquals(AdConfig(childDirected = false, maxRating = "T"), AgeGate.adConfig(AdMode.STANDARD))
        assertEquals(null, AgeGate.adConfig(AdMode.NONE))
    }

    @Test fun noCountryNeedsAHigherAgeAndUnknownCountryIs18() {
        assertTrue(AgeOfMajority.NOT_18.isEmpty()) // owner 2026-12-02: ads age is 18 everywhere; add an entry only for a law
        // Old month/year answer: an 18th birthday in the US counts the same as anywhere (no 21).
        val justAdult = AgeAnswer.Born(2008, 1)
        for (country in listOf("IL", "US", "CA", "SG", "EG")) {
            assertEquals(AdAudience.ADULT, AgeGate.audience(justAdult, Day(2026, 11, 29), listOf(country)), country)
        }
        assertEquals(18, AgeOfMajority.forCountries(emptyList()))
        assertEquals(18, AgeOfMajority.forCountries(listOf(null, "", "x", "123")))
    }

    @Test fun severalSignalsTakeTheHighestAgeAndCaseDoesNotMatter() {
        assertEquals(18, AgeOfMajority.forCountries(listOf("il", "us")))
        assertEquals(18, AgeOfMajority.forCountries(listOf("il", " IL ")))
        assertEquals(null, AgeOfMajority.forCountry("USA"))
    }

    @Test fun pingTierAndRemoveAds() {
        assertEquals("minor", AgeGate.pingTier(AdAudience.MINOR, adFree = true))
        assertEquals("noage", AgeGate.pingTier(AdAudience.NO_AGE, adFree = true))
        assertEquals("adfree", AgeGate.pingTier(AdAudience.ADULT, adFree = true))
        assertEquals("ads", AgeGate.pingTier(AdAudience.ADULT, adFree = false))
        assertFalse(AgeGate.removeAdsOffered(AdAudience.MINOR))
        assertFalse(AgeGate.removeAdsOffered(AdAudience.NO_AGE))
        assertFalse(AgeGate.removeAdsOffered(AdAudience.NOT_ANSWERED))
        assertEquals(null, AgeGate.pingTier(AdAudience.NOT_ANSWERED, adFree = true))
        assertTrue(AgeGate.removeAdsOffered(AdAudience.ADULT))
    }

    @Test fun ownBannersForNonAdultsNeedBothSwitches() {
        assertTrue(AgeGate.ownBannerAllowed(AdAudience.ADULT, ownBannersForNonAdults = false, bannerForAllAges = false))
        assertFalse(AgeGate.ownBannerAllowed(AdAudience.MINOR, ownBannersForNonAdults = false, bannerForAllAges = true))
        assertFalse(AgeGate.ownBannerAllowed(AdAudience.MINOR, ownBannersForNonAdults = true, bannerForAllAges = false))
        assertTrue(AgeGate.ownBannerAllowed(AdAudience.MINOR, ownBannersForNonAdults = true, bannerForAllAges = true))
        assertFalse(AgeGate.ownBannerAllowed(AdAudience.NO_AGE, ownBannersForNonAdults = true, bannerForAllAges = false))
        val play = "https://play.google.com/store/apps/details?id=com.controlfix.lockie"
        assertTrue(AgeGate.ownBannerAllowed(AdAudience.MINOR, true, true, play))
        assertFalse(AgeGate.ownBannerAllowed(AdAudience.MINOR, true, true, "https://controlfix.net/shop"))
        assertFalse(AgeGate.ownBannerAllowed(AdAudience.MINOR, true, true, "https://play.google.com.evil.net/store/apps/details?id=a"))
        assertTrue(AgeGate.ownBannerAllowed(AdAudience.ADULT, false, false, "https://controlfix.net/shop"))
    }
}
