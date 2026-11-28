package jr.brian.frontend.look.esde

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeListColors
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import kotlin.math.max
import kotlin.math.min

private const val COVER_SHARE = 0.5f
private const val SEE_THROUGH_ALPHA = 0.5f

/**
 * The theme's own text list colors: its row text, its filled selector bar and the text on it, and
 * [surface], what the theme draws behind the rows. Null when the theme states none of them.
 */
internal fun EsdeElementAcrossSystems.listColors(surface: Color?): ThemeListColors? {
    val colors = ThemeListColors(
        surface = surface?.let { ThemeColor(it.toArgb()) },
        text = parseEsdeColor(props["primaryColor"])?.let { ThemeColor(it.toArgb()) },
        focusFill = parseEsdeColor(props["selectorColor"])?.let { ThemeColor(it.toArgb()) },
        focusText = parseEsdeColor(props["selectedColor"])?.let { ThemeColor(it.toArgb()) },
    )
    return colors.takeUnless { it == ThemeListColors() }
}

/** [this] list with [listColors] from [element], read against what sits behind its box. */
internal fun ThemePrimary.withListColors(element: EsdeElementAcrossSystems, behind: EsdeListBackdrop): ThemePrimary {
    if (this !is ThemePrimary.List) return this
    return copy(colors = element.listColors(behind.surfaceUnder(box)))
}

/**
 * Finds the color behind a text list from the images drawn under it ([below], the view's elements
 * under the list's zIndex). A plain or sampled file gives its color times its tint; a picture
 * Jarn can't read (an SVG) gives the theme's stated background [themeBg], since a theme draws its
 * panels in its own scheme. Game media or nothing at all gives null, so the list keeps Jarn's text.
 */
internal class EsdeListBackdrop(
    private val below: List<EsdeElementAcrossSystems>,
    private val fills: EsdeTintedFills,
    private val themeBg: Color?,
) {
    fun surfaceUnder(box: ThemeRect): Color? {
        val covering = below
            .filter { it.key.type == "image" && it.bool("visible") != false && !it.isRotated() }
            .filter { it.rect(box.width to box.height).rect.covers(box) }
            .sortedBy { it.zIndex() }
            .asReversed()
        for (element in covering) {
            val tint = EsdeImageTint.of(element.props)
            if (tint != null && tint.alpha < SEE_THROUGH_ALPHA) continue
            val path = element.props["path"]?.ifBlank { null }
            if (path == null || mediaKindsOf(element.props["imageType"]).isNotEmpty()) return null
            val tone = fills.tone(themeFilePath(path))?.let(::Color)
            if (tone == null && fills.isPlain(themeFilePath(path)) != true) return themeBg
            return (tone ?: Color.White).times(tint?.strong)
        }
        return null
    }
}

private fun Color.times(tint: EsdeTint?): Color =
    if (tint == null) this else Color(red * tint.red, green * tint.green, blue * tint.blue)

/** Holds the middle of [box] and at least half its area. */
private fun ThemeRect.covers(box: ThemeRect): Boolean {
    val centerX = box.left() + box.width / 2f
    val centerY = box.top() + box.height / 2f
    val holdsCenter = centerX in left()..(left() + width) && centerY in top()..(top() + height)
    val overlapWidth = min(left() + width, box.left() + box.width) - max(left(), box.left())
    val overlapHeight = min(top() + height, box.top() + box.height) - max(top(), box.top())
    val overlap = overlapWidth.coerceAtLeast(0f) * overlapHeight.coerceAtLeast(0f)
    return holdsCenter && overlap >= box.width * box.height * COVER_SHARE
}
