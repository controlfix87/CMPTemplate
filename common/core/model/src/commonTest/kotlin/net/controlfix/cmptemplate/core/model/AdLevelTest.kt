package net.controlfix.cmptemplate.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdLevelTest {
    @Test fun `normal shows every place - few only the bottom ones - off none`() {
        assertTrue(AdVisibility.shows(AdLevel.NORMAL, adFree = false, BannerLocations.SETTINGS_TOP))
        assertFalse(AdVisibility.shows(AdLevel.FEW, adFree = false, BannerLocations.SETTINGS_TOP))
        assertTrue(AdVisibility.shows(AdLevel.FEW, adFree = false, BannerLocations.SETTINGS_BOTTOM))
        assertFalse(AdVisibility.shows(AdLevel.OFF, adFree = false, BannerLocations.SETTINGS_BOTTOM))
    }

    @Test fun `a purchase wins over the chosen level`() {
        assertFalse(AdVisibility.shows(AdLevel.NORMAL, adFree = true, BannerLocations.SETTINGS_BOTTOM))
    }

    @Test fun `an unknown saved name is the default`() {
        assertEquals(AdLevel.DEFAULT, AdLevel.fromSaved("LOTS"))
        assertEquals(AdLevel.OFF, AdLevel.fromSaved("OFF"))
    }
}
