package jr.brian.home.data.config

import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import kotlinx.serialization.Serializable

private const val TEXT_WHITE = "white"
private const val TEXT_BLACK = "black"
private const val TEXT_AUTO = "auto"
private const val COLOR_LED = "led"
private const val RGB_MASK = 0xFFFFFF
private const val OPAQUE = 0xFF shl 24
private const val RGB_DIGITS = 6
private const val HEX_RADIX = 16

/**
 * v90: a Stacks box the player coloured. [color] is `#RRGGBB`, [text] is "white" or "black".
 * v92: [color] can be "led", which follows Command Panel's accent, and its [text] can be "auto".
 */
@Serializable
data class JarnBoxColorConfig(
    val color: String = "",
    val text: String = TEXT_WHITE,
)

/**
 * v90: the player's Stacks box colours, by game id and by system id. v91: [assigned], the colour
 * each system was given at random. Null on pre-v91 exports, and restore then keeps the device's.
 */
@Serializable
data class JarnBoxColorsConfig(
    val games: Map<String, JarnBoxColorConfig> = emptyMap(),
    val systems: Map<String, JarnBoxColorConfig> = emptyMap(),
    val assigned: Map<String, JarnBoxColorConfig>? = null,
)

internal fun JarnBoxColors.toConfig() = JarnBoxColorsConfig(
    games = games.mapValues { it.value.toConfig() },
    systems = systems.mapValues { it.value.toConfig() },
    assigned = assigned.mapValues { it.value.toConfig() },
)

/**
 * The player's choices replace the device's. Assignments are only ever kept: the backup's win for
 * the systems it has, and the device keeps the rest. An entry whose colour can't be read is
 * dropped, and an unknown text colour reads as white. A colour no preset gives any more (White, from
 * v91) is kept: a player's pick shows as Custom, and an assignment is re-rolled once when its system
 * is next seen (see [JarnBoxColors.withAssignments]).
 */
internal fun JarnBoxColorsConfig.toBoxColors(deviceAssigned: Map<String, JarnBoxColor> = emptyMap()) = JarnBoxColors(
    games = games.readable(),
    systems = systems.readable(),
    assigned = deviceAssigned + assigned.orEmpty().readable(),
).cleaned()

private fun JarnBoxColor.toConfig() = JarnBoxColorConfig(
    color = if (led) COLOR_LED else "#" + (argb and RGB_MASK).toString(HEX_RADIX).padStart(RGB_DIGITS, '0').uppercase(),
    text = when {
        led && autoText -> TEXT_AUTO
        darkText -> TEXT_BLACK
        else -> TEXT_WHITE
    },
)

private fun Map<String, JarnBoxColorConfig>.readable(): Map<String, JarnBoxColor> =
    entries.mapNotNull { (id, config) -> config.toBoxColor()?.let { id to it } }.toMap()

private fun JarnBoxColorConfig.toBoxColor(): JarnBoxColor? {
    if (color == COLOR_LED) return JarnBoxColor.Led.let { if (text == TEXT_AUTO) it else it.withText(text == TEXT_BLACK) }
    val digits = color.removePrefix("#")
    if (!color.startsWith("#") || digits.length != RGB_DIGITS) return null
    val rgb = digits.toIntOrNull(HEX_RADIX) ?: return null
    return JarnBoxColor(rgb or OPAQUE, darkText = text == TEXT_BLACK)
}
