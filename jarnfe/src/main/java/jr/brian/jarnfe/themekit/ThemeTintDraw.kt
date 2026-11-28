package jr.brian.jarnfe.themekit

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeTint

/**
 * [ThemeTint] as a brush for [systemId]'s colors: one color, or a gradient from start to end
 * along the tint's axis.
 */
internal fun ThemeTint.brushFor(systemId: String?): Brush {
    val colors = forSystem(systemId)
    val start = Color(colors.color.argb)
    val end = colors.end?.let { Color(it.argb) } ?: return SolidColor(start)
    return when (axis) {
        ThemeAxis.Horizontal -> Brush.horizontalGradient(listOf(start, end))
        ThemeAxis.Vertical -> Brush.verticalGradient(listOf(start, end))
    }
}

/**
 * Multiplies everything this draws by [brush], alpha included, as ES-DE colors its images. It
 * works on any picture, SVGs too, since it tints the drawn pixels rather than the decoded file.
 * Null draws as it is.
 */
internal fun Modifier.themeTint(brush: Brush?): Modifier {
    if (brush == null) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(brush, blendMode = BlendMode.Modulate)
        }
}

/** The tint the theme's list puts on each item's logo, provided around the list. */
internal val LocalThemeArtTint = staticCompositionLocalOf<ThemeTint?> { null }
