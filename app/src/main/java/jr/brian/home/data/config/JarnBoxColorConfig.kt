package jr.brian.home.data.config

import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import kotlinx.serialization.Serializable

private const val TEXT_WHITE = "white"
private const val TEXT_BLACK = "black"
private const val RGB_MASK = 0xFFFFFF
private const val OPAQUE = 0xFF shl 24
private const val RGB_DIGITS = 6
private const val HEX_RADIX = 16

/** v90: a Stacks box the player coloured. [color] is `#RRGGBB`, [text] is "white" or "black". */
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
 * dropped, and an unknown text colour reads as white.
 */
internal fun JarnBoxColorsConfig.toBoxColors(deviceAssigned: Map<String, JarnBoxColor> = emptyMap()) = JarnBoxColors(
    games = games.readable(),
    systems = systems.readable(),
    assigned = deviceAssigned + assigned.orEmpty().readable(),
).cleaned()

private fun JarnBoxColor.toConfig() = JarnBoxColorConfig(
    color = "#" + (argb and RGB_MASK).toString(HEX_RADIX).padStart(RGB_DIGITS, '0').uppercase(),
    text = if (darkText) TEXT_BLACK else TEXT_WHITE,
)

private fun Map<String, JarnBoxColorConfig>.readable(): Map<String, JarnBoxColor> =
    entries.mapNotNull { (id, config) -> config.toBoxColor()?.let { id to it } }.toMap()

private fun JarnBoxColorConfig.toBoxColor(): JarnBoxColor? {
    val digits = color.removePrefix("#")
    if (!color.startsWith("#") || digits.length != RGB_DIGITS) return null
    val rgb = digits.toIntOrNull(HEX_RADIX) ?: return null
    return JarnBoxColor(rgb or OPAQUE, darkText = text == TEXT_BLACK)
}
