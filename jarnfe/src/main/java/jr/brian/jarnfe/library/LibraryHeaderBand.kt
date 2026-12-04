package jr.brian.jarnfe.library

import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeViews
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.withBox
import jr.brian.jarnfe.editor.withRect

/** Where a list starts when it moves out of the header band, with the small gap templates keep. */
internal const val LIBRARY_BELOW_HEADER = LIBRARY_HEADER_BAND + 0.01f

/**
 * This view with its list starting below [LIBRARY_HEADER_BAND], so the Continue playing strip
 * that spec-driven themes draw there never sits over the first row. A list already below the band
 * is unchanged; one reaching into it keeps its bottom edge and gives up the top.
 *
 * Text and other content layers placed in the band (a layout that puts its title at the very top
 * while there is no strip) move down together, keeping their gaps, so the first of them starts
 * below the band; the list then starts below the lowest of them and keeps its bottom edge. Views
 * with nothing in the band come back unchanged.
 */
internal fun ViewSpec.clearingHeaderBand(): ViewSpec {
    val inBand = layers.filter { it.drawsOverList() && it.rect.top() < LIBRARY_HEADER_BAND }
    if (inBand.isEmpty()) return clearingListOnly()
    val shift = LIBRARY_BELOW_HEADER - inBand.minOf { it.rect.top() }
    val moved = layers.map { layer -> if (layer in inBand) layer.withRect(layer.rect.movedDown(shift)) else layer }
    val lowest = inBand.maxOf { it.rect.top() + it.rect.height + shift }
    val box = primary.box
    val top = maxOf(box.top(), lowest, LIBRARY_BELOW_HEADER)
    val bottom = (box.top() + box.height).coerceAtLeast(top + MIN_LIST_HEIGHT)
    return copy(primary = primary.withBox(box.spanning(top, bottom)), layers = moved)
}

private fun ViewSpec.clearingListOnly(): ViewSpec {
    val box = primary.box
    val top = box.top()
    if (top >= LIBRARY_HEADER_BAND) return this
    val bottom = (top + box.height).coerceAtLeast(LIBRARY_BELOW_HEADER + MIN_LIST_HEIGHT)
    return copy(primary = primary.withBox(box.spanning(LIBRARY_BELOW_HEADER, bottom)))
}

/** Layers that draw over the list rather than behind everything: text, dates, ratings and raised decor. */
private fun ThemeLayer.drawsOverList(): Boolean =
    this is ThemeLayer.Text || this is ThemeLayer.Date || this is ThemeLayer.Rating || z > 0

private fun ThemeRect.top(): Float = y - originY * height

private fun ThemeRect.movedDown(by: Float): ThemeRect = copy(y = y + by)

/** This rect running from [top] to [bottom], keeping its origin and horizontal place. */
private fun ThemeRect.spanning(top: Float, bottom: Float): ThemeRect {
    val height = bottom - top
    return ThemeRect(x = x, y = top + originY * height, width = width, height = height, originX = originX, originY = originY)
}

/**
 * A copy of a built-in (whose list holds its header itself) made ready to stand on its own: its
 * systems list starts below the band, like the templates, so the strip it gets has room.
 */
internal fun JarnThemeSpec.withSystemsBelowHeader(): JarnThemeSpec =
    copy(views = ThemeViews(systems = views.systems?.clearingHeaderBand(), games = views.games))

/** The shortest a list gets when it moves out of the band. */
private const val MIN_LIST_HEIGHT = 0.2f
