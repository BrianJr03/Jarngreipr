package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import kotlin.math.abs

private const val OFFSET_SLACK = 0.0001f

/** A point on the screen, in screen fractions. */
internal data class EsdeScreenPoint(val x: Float?, val y: Float?)

/**
 * Where a horizontal carousel puts its selected item's middle on the screen inside [box]: moved
 * across by `horizontalOffset` of the box width, and down by its `itemVerticalAlignment` and
 * `verticalOffset` of the box height. An axis the theme leaves centered is null, so Jarn keeps
 * its own spot there. [scale] grows the item to its focused size.
 */
internal fun EsdeElementAcrossSystems.carouselFocus(box: ThemeRect, scale: Float, defaultItemHeight: Float): EsdeScreenPoint {
    val horizontal = float("horizontalOffset")?.takeIf { abs(it) > OFFSET_SLACK }
    val vertical = float("verticalOffset")?.takeIf { abs(it) > OFFSET_SLACK }
    val alignment = props["itemVerticalAlignment"]?.trim()?.lowercase()?.takeIf { it == "top" || it == "bottom" }
    val x = horizontal?.let { box.left() + box.width * (0.5f + it) }
    if (alignment == null && vertical == null) return EsdeScreenPoint(x, null)
    val itemHeight = (pair("itemSize")?.second?.takeIf { it > 0f } ?: defaultItemHeight) * scale
    val aligned = when (alignment) {
        "top" -> itemHeight / 2f
        "bottom" -> box.height - itemHeight / 2f
        else -> box.height / 2f
    }
    return EsdeScreenPoint(x, box.top() + aligned + (vertical ?: 0f) * box.height)
}

/** The shelf with its focus at [point], as fractions of its own box. */
internal fun ThemePrimary.Shelf.focusedAt(point: EsdeScreenPoint): ThemePrimary.Shelf = copy(
    focusX = point.x?.let { ((it - box.left()) / box.width).coerceIn(0f, 1f) },
    focusY = point.y?.let { ((it - box.top()) / box.height).coerceIn(0f, 1f) },
)

/** The shelf moved to [next], with its focus kept on the same screen point. */
internal fun ThemePrimary.Shelf.movedTo(next: ThemeRect): ThemePrimary.Shelf {
    val point = EsdeScreenPoint(
        x = focusX?.let { box.left() + it * box.width },
        y = focusY?.let { box.top() + it * box.height },
    )
    return copy(box = next).focusedAt(point)
}

/** ES-DE's `imageFit` for carousel and grid items: contain (its default), cover or fill. */
internal fun EsdeElementAcrossSystems.itemFit(): ThemeFit = when (props["imageFit"]?.trim()?.lowercase()) {
    "cover" -> ThemeFit.Crop
    "fill" -> ThemeFit.Fill
    else -> ThemeFit.Fit
}

/**
 * A theme's own selector picture marks the focused item at a fixed spot. Jarn draws focus on the
 * item itself, so the theme's copy would be a second frame.
 */
internal fun EsdeElementAcrossSystems.isFocusSelector(): Boolean =
    key.type == "image" && "selector" in key.name.lowercase() && !varies("path")
