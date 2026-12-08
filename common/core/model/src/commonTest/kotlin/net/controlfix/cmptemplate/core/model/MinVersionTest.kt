package net.controlfix.cmptemplate.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class MinVersionTest {
    @Test fun coreDropsSuffixes() {
        assertEquals("1.4.2", AppVersion.core("1.4.2-debug"))
        assertEquals("2.10", AppVersion.core(" 2.10 (beta)"))
        assertNull(AppVersion.core("dev"))
        assertNull(AppVersion.core(""))
    }

    @Test fun validMatchesTheServerRule() {
        listOf("1", "1.4", "2.10.3", "1.0.0.7").forEach { assertTrue(AppVersion.isValid(it), it) }
        listOf("", "1.", "v1.2", "1.2-beta", "1.2.3.4.5", "1234567").forEach { assertFalse(AppVersion.isValid(it), it) }
    }

    @Test fun comparesNumerically() {
        assertTrue(AppVersion.compare("1.10", "1.9") > 0)
        assertEquals(0, AppVersion.compare("1.4", "1.4.0"))
        assertTrue(AppVersion.compare("2", "1.99.99") > 0)
        assertTrue(AppVersion.compare("1.4.1", "1.4.2") < 0)
    }

    @Test fun blocksOnlyBelowAValidMinimum() {
        assertEquals(VersionGate.Blocked("1.3.9", "1.4"), MinVersionGate.decide("1.3.9", "1.4"))
        assertEquals(VersionGate.Blocked("1.9", "1.10"), MinVersionGate.decide("1.9-debug", "1.10"))
        assertEquals(VersionGate.Allowed, MinVersionGate.decide("1.4", "1.4.0"))
        assertEquals(VersionGate.Allowed, MinVersionGate.decide("1.5", "1.4"))
    }

    @Test fun everyDoubtLetsTheUserIn() {
        assertEquals(VersionGate.Allowed, MinVersionGate.decide("1.0", null))
        assertEquals(VersionGate.Allowed, MinVersionGate.decide("1.0", "1.2-beta"))
        assertEquals(VersionGate.Allowed, MinVersionGate.decide("dev", "9.0"))
    }
}
