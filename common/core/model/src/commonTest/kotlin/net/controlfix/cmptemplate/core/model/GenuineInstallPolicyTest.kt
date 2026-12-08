package net.controlfix.cmptemplate.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class GenuineInstallPolicyTest {
    private fun decide(release: Boolean = true, play: Boolean = true, pinned: Boolean = true, matches: Boolean = true, refused: Boolean = false) =
        GenuineInstallPolicy.decide(release, play, pinned, matches, refused)

    @Test fun `a play install signed by play passes`() = assertEquals(GenuineVerdict.GENUINE, decide())

    @Test fun `a build that is not enforced always passes`() =
        assertEquals(GenuineVerdict.GENUINE, decide(release = false, play = false, matches = false, refused = true))

    @Test fun `a sideload - a re-signed copy and a server refusal are blocked`() {
        assertEquals(GenuineVerdict.NOT_GENUINE, decide(play = false))
        assertEquals(GenuineVerdict.NOT_GENUINE, decide(matches = false))
        assertEquals(GenuineVerdict.NOT_GENUINE, decide(refused = true))
    }

    @Test fun `without a pin the certificate refuses nobody`() = assertEquals(GenuineVerdict.GENUINE, decide(pinned = false, matches = false))
}
