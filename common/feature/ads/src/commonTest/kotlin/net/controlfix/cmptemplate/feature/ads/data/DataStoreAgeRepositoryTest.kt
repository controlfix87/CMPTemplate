package net.controlfix.cmptemplate.feature.ads.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AgeAnswer
import net.controlfix.cmptemplate.core.model.Day
import net.controlfix.cmptemplate.feature.ads.MemoryStore

class DataStoreAgeRepositoryTest {
    private val repository = DataStoreAgeRepository(MemoryStore(), { emptySet() }, { Day(2026, 12, 1) })

    @Test fun `nothing stored means not answered`() = runTest {
        assertNull(repository.answer.first())
        assertEquals(AdAudience.NOT_ANSWERED, repository.audience.first())
        assertEquals(18, repository.askedAge())
    }

    @Test fun `the first answer is final`() = runTest {
        assertTrue(repository.save(AgeAnswer.Below))
        assertFalse(repository.save(AgeAnswer.AtLeast(18)))
        assertEquals(AgeAnswer.Below, repository.answer.first())
        assertEquals(AdAudience.MINOR, repository.audience.first())
    }

    @Test fun `an impossible age is not stored`() = runTest {
        assertFalse(repository.save(AgeAnswer.AtLeast(5)))
        assertNull(repository.answer.first())
    }
}
