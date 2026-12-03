package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import jr.brian.core.ui.components.JarnCheckGlyph
import jr.brian.core.ui.components.JarnChoiceRow
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.jarnInteractive
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.jarnfe.R

private const val SWATCH_ASPECT = 1.6f

/**
 * A Stacks box's colour, for a game or a system: Default keeps the automatic colour, or one of the
 * [StacksBoxPreset] colours, which sets its own text colour that the player can still flip. A
 * colour saved before presets keeps showing, with no preset checked. [firstModifier] goes on
 * Default, for the page's first focus.
 */
@Composable
internal fun StacksBoxColorRows(
    current: JarnBoxColor?,
    @StringRes defaultHintRes: Int,
    onChange: (JarnBoxColor?) -> Unit,
    firstModifier: Modifier = Modifier,
) {
    BoxColorChoice(R.string.jarnfe_stacks_box_color_default, defaultHintRes, current == null, firstModifier) { onChange(null) }
    JarnText(stringResource(R.string.jarnfe_stacks_box_color_presets), JarnTheme.type.label, JarnTheme.colors.textMid, maxLines = 2)
    StacksBoxPresetGrid(StacksBoxPreset.of(current)) { onChange(it.picked()) }
    if (current != null) {
        BoxTextColorRows(current.darkText) { dark -> onChange(current.copy(darkText = dark)) }
    }
}

@Composable
private fun StacksBoxPresetGrid(chosen: StacksBoxPreset?, onPick: (StacksBoxPreset) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
        StacksBoxPreset.entries.chunked(STACKS_BOX_PRESET_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
                row.forEach { preset ->
                    StacksBoxPresetSwatch(preset, preset == chosen, Modifier.weight(1f)) { onPick(preset) }
                }
            }
        }
    }
}

@Composable
private fun StacksBoxPresetSwatch(preset: StacksBoxPreset, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = JarnTheme.radius.smShape
    val text = if (preset.darkText) JarnCaseDark else JarnCaseLight
    Box(
        modifier = modifier
            .aspectRatio(SWATCH_ASPECT)
            .semantics { selected = chosen }
            .jarnInteractive(shape, source, role = Role.RadioButton, onClick = onClick)
            .background(Color(preset.argb), shape)
            .padding(JarnTheme.space.xs),
    ) {
        JarnText(stringResource(preset.nameRes), JarnTheme.type.label, text, maxLines = 1, modifier = Modifier.align(Alignment.BottomStart))
        if (chosen) JarnCheckGlyph(text, Modifier.align(Alignment.TopEnd))
    }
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
