package net.controlfix.cmptemplate.feature.ads.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.PromoBanner
import net.controlfix.cmptemplate.feature.ads.domain.AdPlacements

class PlaceContentTest {
    private fun banner(location: String, allAges: Boolean = false) =
        PromoBanner("id", location, "Title", "", null, null, null, allAges = allAges)

    private fun content(location: String, audience: AdAudience, placements: AdPlacements = AdPlacements()) =
        placeContent(location, AdsState(audience, placements))

    @Test fun `nothing before the age screen is answered`() {
        val all = AdPlacements(listOf(banner("settings.top")), admob = setOf("settings.top"))
        assertEquals(PlaceContent.None, content("settings.top", AdAudience.NOT_ANSWERED, all))
    }

    @Test fun `no ad by default, AdMob only where the server lists the place and did not remove it`() {
        assertEquals(PlaceContent.None, content("settings.top", AdAudience.ADULT))
        val admob = AdPlacements(admob = setOf("settings.top"))
        assertEquals(PlaceContent.Network, content("settings.top", AdAudience.ADULT, admob))
        assertEquals(PlaceContent.None, content("settings.top", AdAudience.ADULT, admob.copy(removed = setOf("settings.top"))))
    }

    @Test fun `the owner banner wins over AdMob`() {
        val own = banner("settings.top")
        val placements = AdPlacements(listOf(own), admob = setOf("settings.top"))
        assertEquals(PlaceContent.Own(own), content("settings.top", AdAudience.ADULT, placements))
    }

    @Test fun `a minor gets one place per screen and only banners for all ages`() {
        val placements = AdPlacements(listOf(banner("settings.bottom")), admob = setOf("settings.top", "settings.bottom", "about"))
        assertEquals(PlaceContent.None, content("settings.top", AdAudience.MINOR, placements))
        assertEquals(PlaceContent.None, content("about", AdAudience.MINOR, placements))
        assertEquals(PlaceContent.Network, content("settings.bottom", AdAudience.MINOR, placements))
        val safe = banner("settings.bottom", allAges = true)
        assertEquals(PlaceContent.Own(safe), content("settings.bottom", AdAudience.MINOR, AdPlacements(listOf(safe))))
    }
}
