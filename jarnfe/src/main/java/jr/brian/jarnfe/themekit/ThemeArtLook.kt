package jr.brian.jarnfe.themekit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeTint

private const val LUMA_RED = 0.213f
private const val LUMA_GREEN = 0.715f
private const val LUMA_BLUE = 0.072f
private const val MATRIX_SIZE = 20
private const val MATRIX_ROW = 5
private const val ALPHA_SCALE_INDEX = 18
private const val WHITE_CHANNEL = 0.999f
private const val HALF = 0.5f

/**
 * How a theme's list draws its items' pictures: [tint] multiplies every item, [focusedTint] the
 * focused one instead (null keeps [tint]), and the other items keep [unfocusedSaturation] of their
 * color and [unfocusedDimming] of their brightness, 0 to 1.
 */
internal data class ThemeArtLook(
    val tint: ThemeTint? = null,
    val focusedTint: ThemeTint? = null,
    val unfocusedSaturation: Float = 1f,
    val unfocusedDimming: Float = 1f,
) {
    /**
     * The brush multiplying the art of [systemId]'s item at [focus], 0 unfocused to 1 focused, the
     * two tints blended between; null [focus] is art outside a list item, which takes [tint]. Null
     * when the art draws as it is.
     */
    fun brushAt(systemId: String?, focus: Float?): Brush? {
        val progress = focus?.coerceIn(0f, 1f) ?: 0f
        val other = tint?.forSystem(systemId)
        val focused = (if (focus == null) tint else focusedTint ?: tint)?.forSystem(systemId)
        fun Color?.toward(target: Color?) = lerp(this ?: Color.White, target ?: Color.White, progress)
        val start = other?.color?.let { Color(it.argb) }.toward(focused?.color?.let { Color(it.argb) })
        val end = (other?.end ?: other?.color)?.let { Color(it.argb) }
            .toward((focused?.end ?: focused?.color)?.let { Color(it.argb) })
        val hasEnd = other?.end != null || focused?.end != null
        if (start.isWhite() && (!hasEnd || end.isWhite())) return null
        if (!hasEnd) return SolidColor(start)
        val axis = (if (progress >= HALF) focusedTint ?: tint else tint ?: focusedTint)?.axis ?: ThemeAxis.Horizontal
        return when (axis) {
            ThemeAxis.Horizontal -> Brush.horizontalGradient(listOf(start, end))
            ThemeAxis.Vertical -> Brush.verticalGradient(listOf(start, end))
        }
    }

    /** The saturation and dimming at [focus]; null [focus] keeps the art's own. */
    fun levelsAt(focus: Float?): Pair<Float, Float> {
        val progress = focus?.coerceIn(0f, 1f) ?: return 1f to 1f
        fun Float.toward() = this + (1f - this) * progress
        return unfocusedSaturation.coerceIn(0f, 1f).toward() to unfocusedDimming.coerceIn(0f, 1f).toward()
    }
}

private fun Color.isWhite() = red >= WHITE_CHANNEL && green >= WHITE_CHANNEL && blue >= WHITE_CHANNEL && alpha >= WHITE_CHANNEL

/** The look a theme's shelf gives its items, or null when it leaves them as they are. */
internal fun ThemePrimary.Shelf.artLook(): ThemeArtLook? =
    artLookOf(artTint, focusedArtTint, unfocusedArtSaturation, unfocusedArtDimming)

/** The look a theme's grid gives its tiles, or null when it leaves them as they are. */
internal fun ThemePrimary.Grid.artLook(): ThemeArtLook? =
    artLookOf(artTint, focusedArtTint, unfocusedArtSaturation, unfocusedArtDimming)

private fun artLookOf(tint: ThemeTint?, focusedTint: ThemeTint?, saturation: Float?, dimming: Float?): ThemeArtLook? {
    if (tint == null && focusedTint == null && saturation == null && dimming == null) return null
    return ThemeArtLook(tint, focusedTint, saturation ?: 1f, dimming ?: 1f)
}

/**
 * A color matrix keeping [saturation] of a picture's color and [dimming] of its brightness, alpha
 * as it is, in [ColorMatrix] order.
 */
internal fun artLevelsMatrix(saturation: Float, dimming: Float): FloatArray {
    val grey = 1f - saturation
    val luma = floatArrayOf(LUMA_RED, LUMA_GREEN, LUMA_BLUE)
    val values = FloatArray(MATRIX_SIZE)
    for (row in 0 until 3) {
        for (column in 0 until 3) {
            val own = if (row == column) saturation else 0f
            values[row * MATRIX_ROW + column] = (luma[column] * grey + own) * dimming
        }
    }
    values[ALPHA_SCALE_INDEX] = 1f
    return values
}

/** The look the theme's list gives its items' pictures, provided around the list. */
internal val LocalThemeArtLook = staticCompositionLocalOf<ThemeArtLook?> { null }

/**
 * How focused the list item drawing this art is, 0 to 1, read while drawing so it animates without
 * recomposing; null outside a list item.
 */
internal val LocalThemeArtFocus = staticCompositionLocalOf<(() -> Float)?> { null }

/** Draws a picture with the theme's list look for [systemId]'s item, following its focus. */
@Composable
internal fun Modifier.themeArtLook(systemId: String?): Modifier =
    themeArtLook(LocalThemeArtLook.current, systemId, LocalThemeArtFocus.current)

internal fun Modifier.themeArtLook(look: ThemeArtLook?, systemId: String?, focus: (() -> Float)?): Modifier {
    if (look == null) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            look.brushAt(systemId, focus?.invoke())?.let { drawRect(it, blendMode = BlendMode.Modulate) }
        }
        .themeLevels { look.levelsAt(focus?.invoke()) }
}

/**
 * Draws everything inside with the saturation and dimming [levels] gives, read while drawing. With
 * [overflow] the layer reaches that many sizes past each edge, so a focus border drawn outside stays.
 */
internal fun Modifier.themeLevels(overflow: Float = 0f, levels: () -> Pair<Float, Float>): Modifier =
    drawWithCache {
        val paint = Paint()
        val reach = 1f + overflow
        val bounds = Rect(-size.width * overflow, -size.height * overflow, size.width * reach, size.height * reach)
        onDrawWithContent {
            val (saturation, dimming) = levels()
            if (saturation >= 1f && dimming >= 1f) {
                drawContent()
                return@onDrawWithContent
            }
            paint.colorFilter = ColorFilter.colorMatrix(ColorMatrix(artLevelsMatrix(saturation, dimming)))
            drawContext.canvas.saveLayer(bounds, paint)
            drawContent()
            drawContext.canvas.restore()
        }
    }

/** The look with no saturation or dimming, for art whose whole tile takes those already. */
internal fun ThemeArtLook.tintOnly(): ThemeArtLook = copy(unfocusedSaturation = 1f, unfocusedDimming = 1f)

/** Whether the look greys or dims the items around the focused one. */
internal val ThemeArtLook.hasLevels: Boolean get() = unfocusedSaturation < 1f || unfocusedDimming < 1f
