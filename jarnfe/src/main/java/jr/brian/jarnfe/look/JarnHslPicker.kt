package jr.brian.jarnfe.look

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.ui.components.JarnSliderRow
import jr.brian.jarnfe.R
import jr.brian.jarnfe.editor.hsl
import jr.brian.jarnfe.editor.toThemeColor
import kotlin.math.roundToInt

private const val HUE_MAX = 360f
private const val HUE_STEPS = 72
private const val SHADE_STEPS = 50
private const val PERCENT = 100

/**
 * A colour picker as hue, saturation and lightness sliders, shared by the theme editor and the
 * Stacks box colours. [hueModifier] goes on the first slider, for a page that focuses it.
 */
@Composable
internal fun JarnHslPicker(value: ThemeColor, onChange: (ThemeColor) -> Unit, hueModifier: Modifier = Modifier) {
    val hsl = value.hsl
    JarnSliderRow(
        label = stringResource(R.string.jarnfe_systems_color_hue),
        value = hsl.hue,
        valueText = hsl.hue.roundToInt().toString(),
        onValueChange = { onChange(hsl.copy(hue = it).toThemeColor()) },
        modifier = hueModifier.fillMaxWidth(),
        valueRange = 0f..HUE_MAX,
        steps = HUE_STEPS,
    )
    ShadeRow(R.string.jarnfe_systems_color_saturation, hsl.saturation) { onChange(hsl.copy(saturation = it).toThemeColor()) }
    ShadeRow(R.string.jarnfe_editor_lightness, hsl.lightness) { onChange(hsl.copy(lightness = it).toThemeColor()) }
}

@Composable
private fun ShadeRow(@StringRes labelRes: Int, value: Float, onChange: (Float) -> Unit) {
    JarnSliderRow(
        label = stringResource(labelRes),
        value = value,
        valueText = stringResource(R.string.jarnfe_settings_percent, (value * PERCENT).roundToInt()),
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        steps = SHADE_STEPS,
    )
}
