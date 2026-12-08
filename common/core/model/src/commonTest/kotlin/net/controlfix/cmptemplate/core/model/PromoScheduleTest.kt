package net.controlfix.cmptemplate.core.model

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class PromoScheduleTest {
    private fun ad(id: String, location: String = "about", from: Long? = null, until: Long? = null) =
        PromoBanner(id, location, "T", "x", null, null, null, from, until)

    @Test fun onlyLiveAdsOnePerLocation() {
        val all = listOf(ad("past", until = 100), ad("live", from = 100, until = 200), ad("next", from = 200), ad("other", "apps.top"))
        assertEquals(listOf("live", "other"), PromoSchedule.activeAt(all, 150).map { it.id })
        // the end is exclusive: at 200 the next one takes over
        assertEquals(listOf("next", "other"), PromoSchedule.activeAt(all, 200).map { it.id })
        assertEquals(listOf("past", "other"), PromoSchedule.activeAt(all, 50).map { it.id })
    }

    @Test fun nothingLiveMeansNoOwnAdAtThatPlace() {
        assertEquals(emptyList<PromoBanner>(), PromoSchedule.activeAt(listOf(ad("a", from = 10, until = 20)), 20))
    }

    @Test fun nextChangeIsTheNearestStartOrEnd() {
        val all = listOf(ad("a", from = 100, until = 200), ad("b", from = 300))
        assertEquals(100L, PromoSchedule.nextChange(all, 50))
        assertEquals(200L, PromoSchedule.nextChange(all, 100))
        assertEquals(300L, PromoSchedule.nextChange(all, 250))
        assertNull(PromoSchedule.nextChange(all, 300))
    }
}
