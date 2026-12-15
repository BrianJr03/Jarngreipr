package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnCheckGlyph
import jr.brian.core.ui.components.JarnChoiceRow
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.jarnInteractive
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.jarnfe.R

private const val SWATCH_ASPECT = 1.6f
private val DOT_SIZE = 24.dp

/** One swatch in the box colour grid: what it is called, how it looks now, and what picking it saves. */
private data class StacksBoxSwatch(@param:StringRes val nameRes: Int, val shown: JarnBoxColor, val picks: JarnBoxColor, val chosen: Boolean)

/**
 * A Stacks box's colour, for a game or a system: Default shows [fallback], the colour it falls back
 * to (the system's), with its swatch and name in [defaultHintRes]; LED, which follows Command
 * Panel's accent; or one of the [StacksBoxPreset] colours, which sets its own text colour that the
 * player can still flip. Any other saved colour keeps showing as Custom, with nothing checked.
 * [firstModifier] goes on Default, for the page's first focus.
 */
@Composable
internal fun StacksBoxColorRows(
    current: JarnBoxColor?,
    fallback: JarnBoxColor?,
    @StringRes defaultHintRes: Int,
    onChange: (JarnBoxColor?) -> Unit,
    firstModifier: Modifier = Modifier,
) {
    val led by rememberStacksLedArgb(enabled = true)
    BoxColorDefaultRow(fallback?.resolved(led), fallback?.let(StacksBoxPreset::nameResOf), defaultHintRes, current == null, firstModifier) {
        onChange(null)
    }
    JarnText(stringResource(R.string.jarnfe_stacks_box_color_presets), JarnTheme.type.label, JarnTheme.colors.textMid, maxLines = 2)
    StacksBoxSwatchGrid(stacksBoxSwatches(current, led)) { onChange(it) }
    JarnText(stringResource(R.string.jarnfe_stacks_box_led_hint), JarnTheme.type.label, JarnTheme.colors.textLow, maxLines = 2)
    if (current != null) {
        BoxTextColorRows(current.resolved(led).darkText) { dark -> onChange(current.withText(dark)) }
    }
}

/** LED first, showing [ledArgb], then every preset, with [current]'s checked. */
private fun stacksBoxSwatches(current: JarnBoxColor?, ledArgb: Int): List<StacksBoxSwatch> {
    val chosenPreset = StacksBoxPreset.of(current)
    val led = StacksBoxSwatch(R.string.jarnfe_stacks_box_preset_led, JarnBoxColor.Led.resolved(ledArgb), JarnBoxColor.Led, current?.led == true)
    return listOf(led) + StacksBoxPreset.entries.map { StacksBoxSwatch(it.nameRes, it.picked(), it.picked(), it == chosenPreset) }
}

@Composable
private fun StacksBoxSwatchGrid(swatches: List<StacksBoxSwatch>, onPick: (JarnBoxColor) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
        swatches.chunked(STACKS_BOX_PRESET_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
                row.forEach { swatch ->
                    StacksBoxSwatchCell(swatch, Modifier.weight(1f)) { onPick(swatch.picks) }
                }
            }
        }
    }
}

@Composable
private fun StacksBoxSwatchCell(swatch: StacksBoxSwatch, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = JarnTheme.radius.smShape
    val text = if (swatch.shown.darkText) JarnCaseDark else JarnCaseLight
    Box(
        modifier = modifier
            .aspectRatio(SWATCH_ASPECT)
            .semantics { selected = swatch.chosen }
            .jarnInteractive(shape, source, role = Role.RadioButton, onClick = onClick)
            .background(Color(swatch.shown.argb), shape)
            .padding(JarnTheme.space.xs),
    ) {
        JarnText(stringResource(swatch.nameRes), JarnTheme.type.label, text, maxLines = 1, modifier = Modifier.align(Alignment.BottomStart))
        if (swatch.chosen) JarnCheckGlyph(text, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun BoxColorDefaultRow(
    fallback: JarnBoxColor?,
    @StringRes fallbackNameRes: Int?,
    @StringRes hintRes: Int,
    chosen: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val name = fallbackNameRes?.let { stringResource(it) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
        fallback?.let { BoxColorDot(Color(it.argb)) }
        JarnChoiceRow(
            label = stringResource(R.string.jarnfe_stacks_box_color_default),
            chosen = chosen,
            onClick = onClick,
            modifier = modifier.weight(1f),
            supporting = name?.let { stringResource(hintRes, it) },
        )
    }
}

@Composable
private fun BoxColorDot(color: Color) {
    Box(
        Modifier
            .size(DOT_SIZE)
            .background(color, CircleShape)
            .border(1.dp, JarnTheme.colors.line, CircleShape),
    )
}

@Composable
private fun BoxTextColorRows(darkText: Boolean, onChange: (Boolean) -> Unit) {
    JarnText(stringResource(R.string.jarnfe_stacks_box_text_color), JarnTheme.type.label, JarnTheme.colors.textMid, maxLines = 1)
    BoxColorChoice(R.string.jarnfe_stacks_box_text_white, null, !darkText) { onChange(false) }
    BoxColorChoice(R.string.jarnfe_stacks_box_text_black, null, darkText) { onChange(true) }
}

@Composable
private fun BoxColorChoice(
    @StringRes labelRes: Int,
    @StringRes hintRes: Int?,
    chosen: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    JarnChoiceRow(
        label = stringResource(labelRes),
        chosen = chosen,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        supporting = hintRes?.let { stringResource(it) },
    )
}
