package jr.brian.jarnfe.spotlight

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import jr.brian.core.ui.theme.jarnBlend
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.core.ui.theme.jarnRelativeLuminance

internal const val SPOTLIGHT_WASH_ALPHA = 0.35f
private const val DARK_WASH_LUMINANCE = 0.05
private const val ACCENT_MIN_CONTRAST = 3.0
private const val OPAQUE_ALPHA_MIN = 128

/** The theme colours the wash is judged against. */
@Immutable
internal data class SpotlightPalette(
    val focus: Color,
    val textHigh: Color,
    val raised: Color,
    val artScrim: Color,
)

/** [accent] colours the rule and eyebrow. [platedIcon] puts a dark icon on a plate so it stays visible. */
@Immutable
internal data class SpotlightWash(val wash: Color, val accent: Color, val platedIcon: Boolean)

/**
 * The colour wash behind an app. A dark icon gets the theme's raised colour instead, and the rule
 * and eyebrow fall back to body text when the focus colour would not read on the result.
 */
internal fun spotlightWashFor(dominant: Color?, palette: SpotlightPalette): SpotlightWash {
    val bright = dominant?.takeUnless { jarnRelativeLuminance(it) < DARK_WASH_LUMINANCE }
    val dark = bright == null
    val base = bright ?: palette.raised
    val wash = base.copy(alpha = SPOTLIGHT_WASH_ALPHA)
    return SpotlightWash(wash, spotlightAccent(palette, jarnBlend(wash, Color.Black)), platedIcon = dark)
}

/** The focus colour for the rule and eyebrow, or body text when it would not read over the scrim on [behind]. */
internal fun spotlightAccent(palette: SpotlightPalette, behind: Color = Color.Black): Color {
    val behindText = jarnBlend(palette.artScrim, behind)
    return if (jarnContrastRatio(palette.focus, behindText) < ACCENT_MIN_CONTRAST) palette.textHigh else palette.focus
}

/** The mean of the mostly opaque [pixels] (ARGB), or null when none are. */
internal fun spotlightAverageColor(pixels: IntArray): Color? {
    var red = 0L
    var green = 0L
    var blue = 0L
    var count = 0
    pixels.forEach { pixel ->
        if ((pixel ushr 24) >= OPAQUE_ALPHA_MIN) {
            red += (pixel shr 16) and 0xFF
            green += (pixel shr 8) and 0xFF
            blue += pixel and 0xFF
            count++
        }
    }
    if (count == 0) return null
    return Color(red = (red / count).toInt(), green = (green / count).toInt(), blue = (blue / count).toInt())
}
