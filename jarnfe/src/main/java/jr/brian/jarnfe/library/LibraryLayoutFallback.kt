package jr.brian.jarnfe.library

import jr.brian.core.model.theme.ThemePrimary

/** A card file drawn as a grid: four tall covers across, or three wide cards. */
private const val DRUM_FALLBACK_COLUMNS = 4
private const val DRUM_FALLBACK_WIDE_COLUMNS = 3

/**
 * The list a layout draws as until its own renderer lands: lanes as a shelf, a card file as a
 * grid. Shelves, grids and lists draw as themselves; a spine shelf draws as a plain shelf.
 */
internal fun ThemePrimary.drawnAs(): ThemePrimary = when (this) {
    is ThemePrimary.Shelf, is ThemePrimary.Grid, is ThemePrimary.List -> this
    is ThemePrimary.Lanes -> ThemePrimary.Shelf(box = box, art = art)
    is ThemePrimary.Drum -> ThemePrimary.Grid(
        box = box,
        art = art,
        columns = if (itemAspect > 1f) DRUM_FALLBACK_WIDE_COLUMNS else DRUM_FALLBACK_COLUMNS,
        itemAspect = itemAspect,
    )
}
