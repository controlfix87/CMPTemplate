package net.controlfix.cmptemplate.feature.ads.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import net.controlfix.cmptemplate.core.designsystem.components.SectionCard
import net.controlfix.cmptemplate.core.designsystem.components.AppMark
import net.controlfix.cmptemplate.core.designsystem.components.brandOutlinedButtonColors
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_install_id
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_install_id_copied
import net.controlfix.cmptemplate.core.designsystem.generated.resources.about_install_id_hint
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_few
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_few_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_normal
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_normal_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_off
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_off_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_level_title
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_off_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_off_donate
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_off_not_now
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ad_off_title
import net.controlfix.cmptemplate.core.designsystem.generated.resources.ads_section
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_again
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_amount_desc
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_cancelled
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_card_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_card_title
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_offline
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_pending
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_retry
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_sheet_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_thanks
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_unavailable
import net.controlfix.cmptemplate.core.designsystem.generated.resources.donate_verify_failed
import net.controlfix.cmptemplate.core.designsystem.generated.resources.removeads_close
import net.controlfix.cmptemplate.core.designsystem.generated.resources.supporter_badge
import net.controlfix.cmptemplate.core.designsystem.generated.resources.supporter_body
import net.controlfix.cmptemplate.core.designsystem.generated.resources.supporter_title
import net.controlfix.cmptemplate.core.model.AdFreeState
import net.controlfix.cmptemplate.core.model.AdLevel
import net.controlfix.cmptemplate.core.model.AgeGate
import net.controlfix.cmptemplate.core.model.DonationStatus
import org.jetbrains.compose.resources.stringResource

/**
 * Settings > Ads: the free ad level, and the ad-removal purchase (adults only) or the Supporter's thank-you.
 * Choosing Off suggests the purchase once; Off applies either way.
 */
@Composable
fun AdsSettings(state: AdsState, onLevel: (AdLevel) -> Unit, onRemoveAds: () -> Unit, modifier: Modifier = Modifier) {
    val payments = state.adFree.supported && AgeGate.removeAdsOffered(state.audience)
    val supporter = state.adFree.supporter
    var offPopup by rememberSaveable { mutableStateOf(false) }
    SectionCard(modifier.testTag("settings_ads")) {
        Text(stringResource(Res.string.ads_section), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        // A Supporter's ads are off for good: there is nothing left to choose.
        if (!supporter) {
            Text(stringResource(Res.string.ad_level_title), style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.selectableGroup()) {
                for (level in AdLevel.entries) {
                    val (label, body) = when (level) {
                        AdLevel.NORMAL -> Res.string.ad_level_normal to Res.string.ad_level_normal_body
                        AdLevel.FEW -> Res.string.ad_level_few to Res.string.ad_level_few_body
                        AdLevel.OFF -> Res.string.ad_level_off to Res.string.ad_level_off_body
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = level == state.level, role = Role.RadioButton) {
                                if (level == AdLevel.OFF && state.level != AdLevel.OFF && payments) offPopup = true
                                onLevel(level)
                            }
                            .testTag("ad_level_${level.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = level == state.level, onClick = null)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (payments) {
            if (supporter) {
                Text(stringResource(Res.string.supporter_badge), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(Res.string.supporter_body), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onRemoveAds, Modifier.testTag("remove_ads"), colors = brandOutlinedButtonColors()) {
                    Text(stringResource(Res.string.donate_again))
                }
            } else {
                Text(stringResource(Res.string.donate_card_body), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onRemoveAds, Modifier.heightIn(min = 48.dp).testTag("remove_ads")) {
                    Text(stringResource(Res.string.donate_card_title))
                }
            }
        }
    }
    if (offPopup) {
        AlertDialog(
            onDismissRequest = { offPopup = false },
            title = { Text(stringResource(Res.string.ad_off_title)) },
            text = { Text(stringResource(Res.string.ad_off_body)) },
            confirmButton = {
                Button(onClick = { offPopup = false; onRemoveAds() }) { Text(stringResource(Res.string.ad_off_donate)) }
            },
            dismissButton = { TextButton(onClick = { offPopup = false }) { Text(stringResource(Res.string.ad_off_not_now)) } },
        )
    }
}

/** The amount chooser: the fixed amounts the store has a price for, and what the last attempt came to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoveAdsSheet(state: AdFreeState, onBuy: (String) -> Unit, onRetry: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        RemoveAdsContent(state, onBuy, onRetry, onDismiss)
    }
}

/** The chooser's content on its own (also what the screenshots draw). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoveAdsContent(state: AdFreeState, onBuy: (String) -> Unit, onRetry: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp).testTag("remove_ads_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.donate_card_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.donate_sheet_body), style = MaterialTheme.typography.bodyMedium)
        val notice = when (state.notice) {
            DonationStatus.IDLE -> null
            DonationStatus.THANKS -> Res.string.donate_thanks
            DonationStatus.PENDING -> Res.string.donate_pending
            DonationStatus.CANCELLED -> Res.string.donate_cancelled
            DonationStatus.UNAVAILABLE -> Res.string.donate_unavailable
            DonationStatus.OFFLINE -> Res.string.donate_offline
            DonationStatus.VERIFY_FAILED -> Res.string.donate_verify_failed
        }
        if (notice != null) {
            Surface(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(stringResource(notice), Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        val offered = state.offered
        if (offered.isEmpty()) {
            Text(stringResource(Res.string.donate_unavailable), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onRetry, Modifier.heightIn(min = 48.dp), colors = brandOutlinedButtonColors()) {
                Text(stringResource(Res.string.donate_retry))
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (product in offered) {
                    val price = state.prices.getValue(product.id)
                    val label = stringResource(Res.string.donate_amount_desc, price)
                    Button(
                        onClick = { onBuy(product.id) },
                        enabled = !state.pending,
                        modifier = Modifier.heightIn(min = 56.dp).testTag(product.id).semantics { contentDescription = label },
                    ) { Text(price, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
        OutlinedButton(onClick = onClose, Modifier.fillMaxWidth().heightIn(min = 48.dp), colors = brandOutlinedButtonColors()) {
            Text(stringResource(Res.string.removeads_close))
        }
    }
}

/** Shown once, right after a purchase or a VIP grant turned ads off. */
@Composable
fun SupporterCelebration(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SupporterCelebrationContent(onDismiss)
    }
}

@Composable
fun SupporterCelebrationContent(onDismiss: () -> Unit) {
    Surface(Modifier.fillMaxSize().testTag("supporter_celebration"), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().clickable(onClick = onDismiss).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            AppMark(size = 140.dp)
            Text(
                stringResource(Res.string.supporter_title),
                Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(stringResource(Res.string.supporter_body), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

/** About: this install's id, tapped to copy, so the user can send it to the owner for VIP ad-free access. */
@Composable
fun InstallIdLine(state: AdsState, modifier: Modifier = Modifier) {
    val id = state.adFree.installId
    if (id.isEmpty() || !AgeGate.removeAdsOffered(state.audience)) return
    val clipboard = LocalClipboardManager.current
    var copied by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(id)); copied = true }.padding(8.dp).testTag("install_id"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(Res.string.about_install_id, id), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Text(
            stringResource(if (copied) Res.string.about_install_id_copied else Res.string.about_install_id_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
