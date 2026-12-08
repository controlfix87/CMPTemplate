package net.controlfix.cmptemplate.feature.onboarding.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import net.controlfix.cmptemplate.core.designsystem.components.AppIcons
import net.controlfix.cmptemplate.core.designsystem.components.brandOutlinedButtonColors
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.onb_back
import net.controlfix.cmptemplate.core.designsystem.generated.resources.onb_next
import net.controlfix.cmptemplate.core.designsystem.generated.resources.onb_skip
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_body_1
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_body_2
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_body_3
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_page
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_start
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_title_1
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_title_2
import net.controlfix.cmptemplate.core.designsystem.generated.resources.tour_title_3
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private data class TourPage(val icon: ImageVector, val title: StringResource, val body: StringResource)

/** One feature a page. Replace with the product's own features, and only ones that exist. */
private fun tourPages() = listOf(
    TourPage(AppIcons.ThemeAuto, Res.string.tour_title_1, Res.string.tour_body_1),
    TourPage(AppIcons.Language, Res.string.tour_title_2, Res.string.tour_body_2),
    TourPage(AppIcons.Mail, Res.string.tour_title_3, Res.string.tour_body_3),
)

/**
 * The feature tour before setup: swipe or tap Next; Skip (every page but the last) and the last page's button both
 * lead to setup. The page survives rotation and Android closing the app (the pager state is saved).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FeatureTour(onDone: () -> Unit) {
    val pages = tourPages()
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val last = page == pages.lastIndex
    BackHandler(enabled = page > 0) { scope.launch { pager.animateScrollToPage(page - 1) } }
    Box(Modifier.fillMaxSize().testTag("tour").background(MaterialTheme.colorScheme.background).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().widthIn(max = 720.dp).padding(horizontal = 24.dp, vertical = 16.dp)) {
            // Skip at the top end, out of the way of the main button.
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                if (!last) TextButton(onClick = onDone, Modifier.testTag("tour_skip")) { Text(stringResource(Res.string.onb_skip)) }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { index ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                ) {
                    Icon(pages[index].icon, contentDescription = null, Modifier.size(112.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(pages[index].title),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        stringResource(pages[index].body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            // The dots are a picture; the description says "page 2 of 3" and is announced on a swipe.
            val label = stringResource(Res.string.tour_page, page + 1, pages.size)
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                repeat(pages.size) { i ->
                    Box(
                        Modifier.size(width = if (i == page) 24.dp else 8.dp, height = 8.dp).clip(CircleShape)
                            .background(if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (page > 0) {
                    OutlinedButton(onClick = { scope.launch { pager.animateScrollToPage(page - 1) } }, colors = brandOutlinedButtonColors()) {
                        Text(stringResource(Res.string.onb_back))
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(page + 1) } },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("tour_next"),
                ) { Text(stringResource(if (last) Res.string.tour_start else Res.string.onb_next)) }
            }
        }
    }
}
