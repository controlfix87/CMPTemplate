package net.controlfix.cmptemplate.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.core.designsystem.components.SectionCard
import net.controlfix.cmptemplate.core.common.Analytics
import net.controlfix.cmptemplate.core.datastore.UserPreferencesRepository
import net.controlfix.cmptemplate.core.designsystem.components.ToggleRow
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.stats_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.stats_title
import net.controlfix.cmptemplate.core.model.AdAudience
import net.controlfix.cmptemplate.feature.ads.domain.AdFreeRepository
import net.controlfix.cmptemplate.feature.ads.domain.AgeRepository
import org.jetbrains.compose.resources.stringResource

data class UsageStatsState(
    /** Only an adult is asked, and only where something would be sent (analytics, or the anonymous daily count). */
    val offered: Boolean = false,
    val enabled: Boolean = false,
)

class UsageStatsViewModel(
    private val preferences: UserPreferencesRepository,
    age: AgeRepository,
    analytics: Analytics,
    purchases: AdFreeRepository,
) : ViewModel() {
    private val combined = combine(age.audience, preferences.settings, purchases.state) { audience, settings, adFree ->
        val adult = audience == AdAudience.ADULT
        UsageStatsState(offered = adult && (analytics.available || adFree.supported), enabled = adult && settings.shareStats)
    }
    val state: StateFlow<UsageStatsState> = combined.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UsageStatsState())

    init {
        combined.distinctUntilChanged().onEach { analytics.setEnabled(it.enabled) }.launchIn(viewModelScope)
    }

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setShareStats(enabled) }
    }
}

@Composable
internal fun UsageStatsSwitch(state: UsageStatsState, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SectionCard(modifier) {
        ToggleRow(stringResource(Res.string.stats_title), stringResource(Res.string.stats_body), state.enabled, onChange, "share_stats")
    }
}
