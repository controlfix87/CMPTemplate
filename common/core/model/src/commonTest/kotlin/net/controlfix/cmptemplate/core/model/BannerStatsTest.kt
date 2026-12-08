package net.controlfix.cmptemplate.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class BannerStatsTest {
    private val today = LocalDate.parse("2026-11-22")
    private fun banner(id: String = "b1", location: String = "settings.top") =
        PromoBanner(id, location, "T", "x", null, null, null)
    private fun key(day: String, id: String = "b1", location: String = "settings.top") = BannerStatKey(day, id, location)

    @Test fun aVisitCountsABannerOnce() {
        val visit = BannerVisit()
        assertTrue(visit.firstView(banner()))
        assertFalse(visit.firstView(banner()))
        assertTrue(visit.firstView(banner(location = "about")))
        assertTrue(visit.firstView(banner(id = "b2")))
    }

    @Test fun aNewVisitCountsAgain() {
        val visit = BannerVisit()
        visit.firstView(banner())
        visit.reset()
        assertTrue(visit.firstView(banner()))
    }

    @Test fun aggregatesPerDayBannerAndLocation() {
        val c = BannerCounters()
            .add(key("2026-11-22"), 1, 0).add(key("2026-11-22"), 1, 0).add(key("2026-11-22"), 0, 1)
            .add(key("2026-11-21"), 1, 0).add(key("2026-11-22", location = "about"), 1, 0)
        assertEquals(BannerStatCount(2, 1), c.counts[key("2026-11-22")])
        assertEquals(BannerStatCount(1, 0), c.counts[key("2026-11-21")])
        assertEquals(3, c.counts.size)
    }

    @Test fun theDayIsUtc() {
        // 2026-11-22 23:59:59 UTC and one second later
        val end = LocalDate.parse("2026-11-22").toEpochDays() * 86_400_000L + 86_399_000L
        assertEquals("2026-11-22", BannerCounters.keyOf(banner(), end)!!.day)
        assertEquals("2026-11-23", BannerCounters.keyOf(banner(), end + 1_000)!!.day)
    }

    @Test fun noKeyWithoutIdOrLocation() {
        assertNull(BannerCounters.keyOf(banner(id = ""), 0))
        assertNull(BannerCounters.keyOf(banner(location = ""), 0))
    }

    @Test fun dropsDaysOlderThan14AndInTheFuture() {
        val c = BannerCounters()
            .add(key("2026-11-22"), 1, 0).add(key("2026-11-08"), 1, 0) // 14 days: kept
            .add(key("2026-11-07"), 1, 0) // 15 days: dropped
            .add(key("2026-11-23"), 1, 0) // future: dropped
            .add(key("garbage"), 1, 0)
        assertEquals(setOf(key("2026-11-22"), key("2026-11-08")), c.prune(today).counts.keys)
        assertEquals(1, c.batches(today).size)
        assertEquals(2, c.batches(today).single().size)
    }

    @Test fun splitsIntoBatchesOf50() {
        var c = BannerCounters()
        repeat(120) { c = c.add(key("2026-11-22", id = "b$it"), 1, 0) }
        assertEquals(listOf(50, 50, 20), c.batches(today).map { it.size })
    }

    @Test fun cutsACountToTheServerLimitAndKeepsTheRest() {
        val c = BannerCounters().add(key("2026-11-22"), 25_000, 3)
        val batch = c.batches(today).single()
        assertEquals(10_000, batch.single().views)
        val left = c.minus(batch)
        assertEquals(BannerStatCount(15_000, 0), left.counts[key("2026-11-22")])
    }

    @Test fun subtractingWhatWasSentKeepsNewerCounts() {
        val sent = BannerCounters().add(key("2026-11-22"), 3, 1).batches(today).single()
        val now = BannerCounters().add(key("2026-11-22"), 5, 1).add(key("2026-11-21"), 2, 0)
        val left = now.minus(sent)
        assertEquals(BannerStatCount(2, 0), left.counts[key("2026-11-22")])
        assertEquals(BannerStatCount(2, 0), left.counts[key("2026-11-21")])
        assertTrue(BannerCounters().add(key("2026-11-22"), 3, 1).minus(sent).isEmpty)
    }

    @Test fun encodesAndDecodes() {
        val c = BannerCounters().add(key("2026-11-22"), 2, 1).add(key("2026-11-21", "b2", "about"), 1, 0)
        assertEquals(c, BannerCounters.decode(c.encode()))
        assertTrue(BannerCounters.decode(null).isEmpty)
        assertTrue(BannerCounters.decode("broken\nline\t1").isEmpty)
    }

    @Test fun flushOnlyWhenSomethingIsPendingAndSixHoursPassed() {
        val h = 60 * 60 * 1000L
        assertFalse(BannerFlush.isDue(false, 0, 100 * h))
        assertTrue(BannerFlush.isDue(true, 0, 100 * h))
        assertFalse(BannerFlush.isDue(true, 100 * h, 105 * h))
        assertTrue(BannerFlush.isDue(true, 100 * h, 106 * h))
        assertTrue(BannerFlush.isDue(true, 100 * h, 99 * h)) // clock went back
    }
}
