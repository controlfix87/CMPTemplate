package net.controlfix.cmptemplate.app.play

import android.content.Context
import android.content.res.Resources
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FirebaseUsageAnalyticsTest {
    private var calls = 0

    private fun analytics(configured: Boolean): FirebaseUsageAnalytics {
        val config = mockk<Resources> { every { getIdentifier(any(), any(), any()) } returns if (configured) 1 else 0 }
        val context = mockk<Context>(relaxed = true) {
            every { applicationContext } returns this@mockk
            every { this@mockk.resources } returns config
        }
        return FirebaseUsageAnalytics(context) { calls++ }
    }

    @Test fun `off is passed on even if this process never switched statistics on`() {
        analytics(configured = true).setEnabled(false)
        assertEquals(1, calls)
    }

    @Test fun `without a Firebase config nothing is ever called`() {
        analytics(configured = false).run {
            setEnabled(true)
            setEnabled(false)
        }
        assertEquals(0, calls)
    }
}
