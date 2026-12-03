package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.jarnfe.R

/** Columns in the box colour grid; the presets fill two rows. */
internal const val STACKS_BOX_PRESET_COLUMNS = 5

/**
 * The box colours a player can pick, in grid order, each with the text colour that reads on it
 * (4.5:1 or better). Picking one sets that text colour; the player can still flip it.
 */
internal enum class StacksBoxPreset(@param:StringRes val nameRes: Int, val argb: Int, val darkText: Boolean) {
    White(R.string.jarnfe_stacks_box_preset_white, 0xFFF4F4F4.toInt(), darkText = true),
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
        /** Every preset as a box colour, in grid order: the palette systems are assigned from. */
        val palette: List<JarnBoxColor> by lazy { entries.map { it.picked() } }

        /** What a box colour is called in a row's value: Default, its preset, or Custom for a colour saved before presets. */
        @StringRes
        fun nameResOf(color: JarnBoxColor?): Int = when {
            color == null -> R.string.jarnfe_stacks_box_color_default
            else -> of(color)?.nameRes ?: R.string.jarnfe_stacks_box_color_custom
        }

        /** The preset [color] came from, whatever its text colour; null for Default or a colour saved before presets. */
        fun of(color: JarnBoxColor?): StacksBoxPreset? = color?.let { saved -> entries.firstOrNull { it.argb == saved.argb } }
    }
}
