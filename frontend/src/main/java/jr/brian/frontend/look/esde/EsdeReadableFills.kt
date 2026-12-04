package jr.brian.frontend.look.esde

import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColorRole
import jr.brian.core.model.theme.ThemeColors
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.forArea
import jr.brian.core.ui.theme.JARN_READABLE_CONTRAST
import jr.brian.core.ui.theme.jarnBlend
import jr.brian.core.ui.theme.jarnContrastRatio
import kotlin.math.max
import kotlin.math.min

/** WCAG's floor for graphics, which a tinted logo is. */
internal const val ESDE_ART_READABLE_CONTRAST = 3.0
private const val WHITE_TINT_CHANNEL = 0.98f
private const val CENTER = 0.5f
private val SAMPLE_STEPS = floatArrayOf(0.1f, 0.5f, 0.9f)
private const val NARROW_WIDTH = 4
private const val NARROW_HEIGHT = 3

/**
 * Accent fills behind or over the list, where Jarn's light item text would be hard to read, take
 * the surface color instead. A list that shows only tinted logos keeps its accent band when the
 * tint reads on it, as ES-DE's dark logos on a gold band do. Whatever ends up behind the logos,
 * a logo tint that doesn't read on it is dropped, so the logos keep their own colors. True in the
 * second value when anything changed.
 */
internal fun JarnThemeSpec.withReadableFills(): Pair<JarnThemeSpec, Boolean> {
    val colors = tokens.colors
    var changed = false
    fun ViewSpec.readable(): ViewSpec = colors.readable(this).also { if (it != this) changed = true }
    val spec = copy(views = views.copy(systems = views.systems?.readable(), games = views.games?.readable()))
    return spec to changed
}

private fun ThemeColors.readable(view: ViewSpec): ViewSpec {
    val narrowBox = view.narrow?.primary?.box ?: view.primary.box
    val unreadable = unreadableIds(view.layers, view.primary.box) + unreadableIds(view.narrow?.layers.orEmpty(), narrowBox)
    val tints = view.logoTints()
    if (tints.isEmpty()) return view.withSurface(unreadable)
    val tries = if (view.showsText()) listOf(unreadable) else listOf(emptySet(), unreadable)
    return tries.asSequence()
        .map(view::withSurface)
        .firstOrNull { tintReadsBehind(tints, it) }
        ?: view.withSurface(unreadable).withoutArtTint()
}

private fun ThemeColors.unreadableIds(layers: List<ThemeLayer>, box: ThemeRect): Set<String> =
    layers.filterIsInstance<ThemeLayer.Panel>().filter { !readsOver(it) && it.rect.overlaps(box) }.map { it.id }.toSet()

private fun ViewSpec.withSurface(ids: Set<String>): ViewSpec {
    fun List<ThemeLayer>.fixed() = map { layer ->
        if (layer is ThemeLayer.Panel && layer.id in ids) layer.copy(color = ThemeColorRole.Surface) else layer
    }
    return copy(layers = layers.fixed(), narrow = narrow?.let { it.copy(layers = it.layers.fixed()) })
}

/**
 * The tints on the list's logos, the focused item's included; art and covers are pictures, which a
 * dark tint shades on purpose.
 */
private fun ViewSpec.logoTints(): List<ThemeTint> = when (val primary = primary) {
    is ThemePrimary.Shelf -> listOfNotNull(primary.artTint, primary.focusedArtTint).takeIf { primary.art.isLogo() }
    is ThemePrimary.Grid -> listOfNotNull(primary.artTint, primary.focusedArtTint).takeIf { primary.art.isLogo() }
    is ThemePrimary.List, is ThemePrimary.Lanes, is ThemePrimary.Drum -> null
}.orEmpty()

private fun ThemePicture?.isLogo() = this is ThemePicture.SystemArt && kind == SystemArtKind.Logo

private fun ViewSpec.showsText(): Boolean = when (val primary = primary) {
    is ThemePrimary.Shelf -> primary.showTitle || narrow?.primary?.showTitle == true
    is ThemePrimary.Grid -> primary.showTitle || narrow?.primary?.showTitle == true
    is ThemePrimary.List, is ThemePrimary.Lanes, is ThemePrimary.Drum -> true
}

private fun ViewSpec.withoutArtTint(): ViewSpec = copy(
    primary = when (val primary = primary) {
        is ThemePrimary.Shelf -> primary.copy(artTint = null, focusedArtTint = null)
        is ThemePrimary.Grid -> primary.copy(artTint = null, focusedArtTint = null)
        is ThemePrimary.List, is ThemePrimary.Lanes, is ThemePrimary.Drum -> primary
    },
)

private fun ThemeColors.tintReadsBehind(tints: List<ThemeTint>, view: ViewSpec): Boolean {
    val layouts = listOfNotNull(view, view.narrow?.let { view.forArea(NARROW_WIDTH, NARROW_HEIGHT) })
    val backdrops = layouts.flatMap { layout -> layout.itemRect().samples().map { backdropAt(layout, it) } }
    return tints.flatMap { it.colors() }.all { color -> backdrops.all { tintReads(color, it) } }
}

/** Every color the tint multiplies logos by, leaving out white, which leaves a logo as it is. */
private fun ThemeTint.colors(): List<ThemeColor> =
    (listOfNotNull(color, end) + systems.values.flatMap { listOfNotNull(it.color, it.end) }).filterNot { it.isWhite() }

private fun ThemeColor.isWhite(): Boolean = Color(argb).let { it.red >= WHITE_TINT_CHANNEL && it.green >= WHITE_TINT_CHANNEL && it.blue >= WHITE_TINT_CHANNEL }

/** A white logo multiplied by [tint], over [backdrop], against the backdrop itself. */
internal fun tintReads(tint: ThemeColor, backdrop: Color): Boolean =
    jarnContrastRatio(jarnBlend(Color(tint.argb), backdrop), backdrop) >= ESDE_ART_READABLE_CONTRAST

/** Where the focused item sits: a shelf's item box at its focus point, else the whole box. */
private fun ViewSpec.itemRect(): ThemeRect {
    val primary = primary
    val size = (primary as? ThemePrimary.Shelf)?.itemSize ?: return primary.box
    val box = primary.box
    val centerX = box.left() + (primary.focusX ?: CENTER) * box.width
    val centerY = box.top() + (primary.focusY ?: CENTER) * box.height
    return ThemeRect(centerX, centerY, size.width, size.height, originX = CENTER, originY = CENTER)
}

private fun ThemeRect.samples(): List<Pair<Float, Float>> =
    SAMPLE_STEPS.flatMap { across -> SAMPLE_STEPS.map { down -> left() + across * width to top() + down * height } }

/** The color the panels under the list leave at [point], over the theme's background. */
private fun ThemeColors.backdropAt(view: ViewSpec, point: Pair<Float, Float>): Color =
    view.layers.filterIsInstance<ThemeLayer.Panel>()
        .filter { it.z < 0 && it.rect.contains(point) }
        .sortedBy { it.z }
        .fold(Color(bg.argb)) { under, panel ->
            val fill = Color(colorOf(panel.color).argb)
            jarnBlend(fill.copy(alpha = fill.alpha * panel.opacity.coerceIn(0f, 1f)), under)
        }

private fun ThemeColors.colorOf(role: ThemeColorRole): ThemeColor = when (role) {
    ThemeColorRole.Bg -> bg
    ThemeColorRole.Surface -> surface
    ThemeColorRole.Raised -> raised
    ThemeColorRole.Line -> line ?: surface
    ThemeColorRole.TextHigh -> textHigh
    ThemeColorRole.TextMid -> textMid
    ThemeColorRole.TextLow -> textLow
    ThemeColorRole.Accent -> accent
    ThemeColorRole.Danger -> danger
    ThemeColorRole.Success -> success
}

private fun ThemeColors.readsOver(panel: ThemeLayer.Panel): Boolean {
    if (panel.color != ThemeColorRole.Accent) return true
    val bgColor = Color(bg.argb)
    val fill = jarnBlend(Color(accent.argb).copy(alpha = panel.opacity.coerceIn(0f, 1f)), bgColor)
    return jarnContrastRatio(fill, Color(textHigh.argb)) >= JARN_READABLE_CONTRAST
}

private fun ThemeRect.contains(point: Pair<Float, Float>): Boolean =
    point.first >= left() && point.first <= left() + width && point.second >= top() && point.second <= top() + height

private fun ThemeRect.overlaps(other: ThemeRect): Boolean {
    val width = min(left() + this.width, other.left() + other.width) - max(left(), other.left())
    val height = min(top() + this.height, other.top() + other.height) - max(top(), other.top())
    return width > 0f && height > 0f
}
