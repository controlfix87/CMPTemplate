package net.controlfix.cmptemplate.feature.ads.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.core.model.AgeAnswer
import net.controlfix.cmptemplate.core.model.AgeGate
import net.controlfix.cmptemplate.core.model.AgeOfMajority
import net.controlfix.cmptemplate.core.model.Day
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import net.controlfix.cmptemplate.feature.ads.domain.CountrySignals

/**
 * Its own DataStore file, never sent and never backed up (the app excludes everything from backup). The answer is
 * FINAL: a child cannot go back and pick the other button; clearing the app's data asks again. An unreadable
 * file counts as not answered, which shows no ad at all.
 */
class DataStoreAgeRepository(
    private val store: DataStore<Preferences>,
    private val countries: CountrySignals,
    private val today: () -> Day,
) : AgeRepository {
    override val answer: Flow<AgeAnswer?> = store.data.catch { emit(emptyPreferences()) }.map(::read).distinctUntilChanged()

    override val audience: Flow<AdAudience> = answer.map { AgeGate.audience(it, today(), countries.countries()) }

    override fun askedAge(): Int = AgeGate.askedAge(countries.countries())

    override suspend fun save(answer: AgeAnswer): Boolean {
        if (answer is AgeAnswer.AtLeast && answer.asked !in AgeOfMajority.DEFAULT..AgeOfMajority.UNKNOWN_COUNTRY) return false
        var saved = false
        store.edit { p ->
            if (read(p) != null) return@edit
            when (answer) {
                is AgeAnswer.AtLeast -> p[AT_LEAST] = answer.asked
                AgeAnswer.Below -> p[BELOW] = true
                // Legacy answers of an older screen: never written.
                is AgeAnswer.Born, AgeAnswer.Declined -> return@edit
            }
            saved = true
        }
        return saved
    }

    private fun read(p: Preferences): AgeAnswer? {
        val atLeast = p[AT_LEAST]
        return when {
            atLeast != null -> AgeAnswer.AtLeast(atLeast)
            p[BELOW] == true -> AgeAnswer.Below
            else -> null
        }
    }

    private companion object {
        val AT_LEAST = intPreferencesKey("age_at_least")
        val BELOW = booleanPreferencesKey("age_below")
    }
}
