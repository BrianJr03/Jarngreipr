package jr.brian.frontend.look.esde

import kotlin.math.abs

/** A shadow sits at most this far from the text it shadows, as a fraction of the screen. */
private const val SHADOW_OFFSET = 0.012f

/** A copy at most this opaque is a shadow... */
private const val SHADOW_MAX_ALPHA = 0x80

/** ...and so is an opaque one at most this bright next to the text it copies. */
private const val SHADOW_DARKER = 0.5f

private const val HEX_RGB = 6
private const val HEX_RGBA = 8
private const val OPAQUE = 0xFF
private const val RED_WEIGHT = 0.2126f
private const val GREEN_WEIGHT = 0.7152f
private const val BLUE_WEIGHT = 0.0722f
private const val CHANNEL = 255f
private val TEXT_TYPES = setOf("text", "datetime")
private val ANY_SIZE = 0.1f to 0.05f

/**
 * ES-DE themes draw a text shadow as a second copy of the text a few pixels off, in a dark or
 * see-through color. Jarn puts its text on a readable plate instead, so a copy would show as the
 * same text twice. The copies are the elements with the same text or field as another text, laid
 * almost on it, in a color that is mostly transparent or much darker than the other's.
 */
internal fun List<EsdeElementAcrossSystems>.shadowCopies(): Set<EsdeElementKey> {
    val texts = filter { it.key.type in TEXT_TYPES && it.bool("visible") != false && it.binding() != null }
    return texts.filter { copy -> texts.any { main -> main.key != copy.key && copy.shadows(main) } }.mapTo(HashSet()) { it.key }
}

private fun EsdeElementAcrossSystems.binding(): String? =
    props["metadata"]?.let { "metadata:${it.trim().lowercase()}" }
        ?: props["systemdata"]?.let { "systemdata:${it.trim().lowercase()}" }
        ?: props["text"]?.let { "text:$it" }

private fun EsdeElementAcrossSystems.shadows(main: EsdeElementAcrossSystems): Boolean {
    if (binding() != main.binding()) return false
    val mine = rect(ANY_SIZE).rect
    val theirs = main.rect(ANY_SIZE).rect
    if (abs(mine.left() - theirs.left()) > SHADOW_OFFSET || abs(mine.top() - theirs.top()) > SHADOW_OFFSET) return false
    val color = textColor(props["color"])
    val mainColor = textColor(main.props["color"])
    if (color.alpha <= SHADOW_MAX_ALPHA) return mainColor.alpha > SHADOW_MAX_ALPHA
    return mainColor.alpha > SHADOW_MAX_ALPHA && color.luminance < mainColor.luminance * SHADOW_DARKER
}

private class TextColor(val luminance: Float, val alpha: Int)

/** `RRGGBB` or `RRGGBBAA`; anything unreadable counts as opaque white, ES-DE's usual text. */
private fun textColor(value: String?): TextColor {
    val hex = value?.trim()?.removePrefix("#")
    val bits = hex?.takeIf { it.length == HEX_RGB || it.length == HEX_RGBA }?.toLongOrNull(16) ?: return TextColor(1f, OPAQUE)
    val alpha = if (hex.length == HEX_RGBA) (bits and 0xFF).toInt() else OPAQUE
    val rgb = if (hex.length == HEX_RGBA) bits ushr 8 else bits
    val red = ((rgb shr 16) and 0xFF) / CHANNEL
    val green = ((rgb shr 8) and 0xFF) / CHANNEL
    val blue = (rgb and 0xFF) / CHANNEL
    return TextColor(RED_WEIGHT * red + GREEN_WEIGHT * green + BLUE_WEIGHT * blue, alpha)
}
