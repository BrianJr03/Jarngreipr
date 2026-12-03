package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.jarnfe.R

/** Columns in the box colour grid; LED and the presets fill two rows. */
internal const val STACKS_BOX_PRESET_COLUMNS = 5

/**
 * The fixed box colours a player can pick, in grid order after LED, each with the text colour that
 * reads on it (4.5:1 or better). Picking one sets that text colour; the player can still flip it.
 */
internal enum class StacksBoxPreset(@param:StringRes val nameRes: Int, val argb: Int, val darkText: Boolean) {
    Silver(R.string.jarnfe_stacks_box_preset_silver, 0xFFB8BCC0.toInt(), darkText = true),
    Navy(R.string.jarnfe_stacks_box_preset_navy, 0xFF1C2B5A.toInt(), darkText = false),
    Indigo(R.string.jarnfe_stacks_box_preset_indigo, 0xFF4B3F8C.toInt(), darkText = false),
    Blue(R.string.jarnfe_stacks_box_preset_blue, 0xFF0086C8.toInt(), darkText = true),
    Red(R.string.jarnfe_stacks_box_preset_red, 0xFFD4001C.toInt(), darkText = false),
    Pink(R.string.jarnfe_stacks_box_preset_pink, 0xFFC2185B.toInt(), darkText = false),
    Orange(R.string.jarnfe_stacks_box_preset_orange, 0xFFF26722.toInt(), darkText = true),
    Yellow(R.string.jarnfe_stacks_box_preset_yellow, 0xFFF5C400.toInt(), darkText = true),
    Green(R.string.jarnfe_stacks_box_preset_green, 0xFF3B7A2A.toInt(), darkText = false),
    ;

    /** The box colour this preset gives when picked, with its own text colour. */
    fun picked(): JarnBoxColor = JarnBoxColor(argb, darkText)

    companion object {
        /** Every fixed preset as a box colour: the palette systems are assigned from. LED is pick-only. */
        val palette: List<JarnBoxColor> by lazy { entries.map { it.picked() } }

        /** What a box colour is called in a row's value: Default, LED, its preset, or Custom for any other colour. */
        @StringRes
        fun nameResOf(color: JarnBoxColor?): Int = when {
            color == null -> R.string.jarnfe_stacks_box_color_default
            color.led -> R.string.jarnfe_stacks_box_preset_led
            else -> of(color)?.nameRes ?: R.string.jarnfe_stacks_box_color_custom
        }

        /** The preset [color] came from, whatever its text colour; null for Default, LED, or a colour no preset gives. */
        fun of(color: JarnBoxColor?): StacksBoxPreset? =
            color?.takeUnless { it.led }?.let { saved -> entries.firstOrNull { it.argb == saved.argb } }
    }
}

/**
 * [this] as a spine shows it: an LED box takes [ledArgb], with black text when that reads at least
 * as well as white, unless the player flipped it. Any other box is already what it shows.
 */
internal fun JarnBoxColor.resolved(ledArgb: Int): JarnBoxColor {
    if (!led) return this
    val dark = if (autoText) stacksDarkTextReads(ledArgb) else darkText
    return JarnBoxColor(ledArgb or OPAQUE_ALPHA, darkText = dark)
}

/** Whether the spine's dark text reads at least as well as its light text on [argb]. */
internal fun stacksDarkTextReads(argb: Int): Boolean {
    val body = Color(argb or OPAQUE_ALPHA)
    return jarnContrastRatio(JarnCaseDark, body) >= jarnContrastRatio(JarnCaseLight, body)
}

private const val OPAQUE_ALPHA = 0xFF shl 24
