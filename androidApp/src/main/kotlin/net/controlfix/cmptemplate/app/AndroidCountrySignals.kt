package net.controlfix.cmptemplate.app

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale
import net.controlfix.cmptemplate.feature.ads.domain.CountrySignals

/** SIM, network and locale countries for the age screen. No permission; never IP geolocation, never sent. */
class AndroidCountrySignals(private val context: Context) : CountrySignals {
    override fun countries(): Set<String> {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val locales = context.resources.configuration.locales
        return buildSet {
            telephony?.simCountryIso?.let(::add)
            telephony?.networkCountryIso?.let(::add)
            for (i in 0 until locales.size()) add(locales[i].country)
            add(Locale.getDefault().country)
        }.map { it.trim().uppercase() }.filter { it.length == 2 }.toSet()
    }
}
