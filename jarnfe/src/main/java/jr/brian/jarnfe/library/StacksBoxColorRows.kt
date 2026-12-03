package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.ui.components.JarnChoiceRow
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.jarnfe.R
import jr.brian.jarnfe.look.JarnHslPicker

/**
 * A Stacks box's colour, for a game or a system: Default keeps the automatic colour, Custom shows
 * the colour picker and the text colour. Custom starts from the last custom colour picked here,
 * else [systemId]'s case band. [firstModifier] goes on Default, for the page's first focus.
 */
@Composable
internal fun StacksBoxColorRows(
    current: JarnBoxColor?,
    systemId: String,
    @StringRes defaultHintRes: Int,
    onChange: (JarnBoxColor?) -> Unit,
    firstModifier: Modifier = Modifier,
) {
    var lastCustom by remember(systemId) { mutableStateOf(current) }
    val pick = { next: JarnBoxColor? ->
        if (next != null) lastCustom = next
        onChange(next)
    }
    BoxColorChoice(R.string.jarnfe_stacks_box_color_default, defaultHintRes, current == null, firstModifier) { pick(null) }
    BoxColorChoice(R.string.jarnfe_stacks_box_color_custom, R.string.jarnfe_stacks_box_color_custom_hint, current != null) {
        if (current == null) pick(lastCustom ?: JarnBoxColor(jarnSystemCase(systemId).band.toArgb()))
    }
    if (current != null) {
        JarnHslPicker(ThemeColor(current.argb), onChange = { pick(current.copy(argb = it.argb)) })
        BoxTextColorRows(current.darkText) { dark -> pick(current.copy(darkText = dark)) }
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
