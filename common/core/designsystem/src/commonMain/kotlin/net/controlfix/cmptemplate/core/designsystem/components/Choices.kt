package net.controlfix.cmptemplate.core.designsystem.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.controlfix.cmptemplate.core.model.ThemeMode
import net.controlfix.cmptemplate.core.designsystem.generated.resources.Res
import net.controlfix.cmptemplate.core.designsystem.generated.resources.language
import net.controlfix.cmptemplate.core.designsystem.generated.resources.theme
import net.controlfix.cmptemplate.core.designsystem.generated.resources.theme_dark
import net.controlfix.cmptemplate.core.designsystem.generated.resources.theme_light
import net.controlfix.cmptemplate.core.designsystem.generated.resources.theme_system
import net.controlfix.cmptemplate.core.designsystem.i18n.AppLocale
import org.jetbrains.compose.resources.stringResource

private val LanguageCardMinWidth = 76.dp

/**
 * Language as flag cards. Same component in onboarding and About, so the two cannot drift.
 * Languages show as autonyms (never translated): see LanguagePickerDialog.
 */
@Composable
fun LanguageChoices(current: AppLocale, onSelect: (AppLocale) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(Res.string.language), AppIcons.Language)
        // All five side by side only where each name still fits on one line; otherwise three and two.
        BoxWithConstraints {
            val count = AppLocale.entries.size
            ChoiceRows(perRow = if (maxWidth >= LanguageCardMinWidth * count + 8.dp * (count - 1)) count else 3) {
                AppLocale.entries.forEach { locale ->
                    OptionCard(
                        selected = locale == current,
                        label = locale.displayName,
                        onClick = { if (locale != current) onSelect(locale) },
                        modifier = Modifier.weight(1f).testTag("language_${locale.code}"),
                    ) { Text(locale.flag, fontSize = 26.sp, modifier = Modifier.clearAndSetSemantics {}) }
                }
            }
        }
    }
}

/**
 * Option cards in one row; with large text (font scale 1.5 and up) two per row, so labels wrap on
 * word boundaries instead of breaking inside a word. Children use `Modifier.weight(1f)`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRows(perRow: Int = Int.MAX_VALUE, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.5f) 2 else perRow,
        content = content,
    )
}

/** Follow the device, light or dark. */
@Composable
fun ThemeChoices(current: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(Res.string.theme), AppIcons.ThemeAuto)
        ChoiceRows {
            listOf(
                Triple(ThemeMode.SYSTEM, Res.string.theme_system, AppIcons.ThemeAuto),
                Triple(ThemeMode.LIGHT, Res.string.theme_light, AppIcons.LightMode),
                Triple(ThemeMode.DARK, Res.string.theme_dark, AppIcons.DarkMode),
            ).forEach { (mode, label, icon) ->
                OptionCard(
                    selected = mode == current,
                    label = stringResource(label),
                    onClick = { onSelect(mode) },
                    modifier = Modifier.weight(1f).testTag("theme_${mode.name.lowercase()}"),
                ) { Icon(icon, contentDescription = null, Modifier.size(28.dp)) }
            }
        }
    }
}
