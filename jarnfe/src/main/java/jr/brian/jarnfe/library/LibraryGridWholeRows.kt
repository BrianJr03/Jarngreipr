package jr.brian.jarnfe.library

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect

/** One shown grid row's top and bottom, in the grid's item offsets. */
internal data class GridRowSpan(val top: Int, val bottom: Int)

/** The part of the grid that is drawn, in its own pixels from the top. */
internal data class GridBand(val top: Float, val bottom: Float)

/**
 * The band that hides rows only part shown at the viewport's [start] or [end]: it ends where such
 * a row ends, so nothing of it shows, while whole rows keep the gap beside them for their focus
 * border. An edge with no part row isn't cut. Offsets follow the lazy grid's, where [start] can be
 * negative under its top padding.
 */
internal fun wholeRowsBand(rows: List<GridRowSpan>, start: Int, end: Int): GridBand {
    val cutAbove = rows.filter { it.top < start && it.bottom > start }.maxOfOrNull { it.bottom }
    val cutBelow = rows.filter { it.bottom > end && it.top < end }.minOfOrNull { it.top }
    return GridBand(
        top = cutAbove?.let { (it - start).toFloat() } ?: Float.NEGATIVE_INFINITY,
        bottom = cutBelow?.let { (it - start).toFloat() } ?: Float.POSITIVE_INFINITY,
    )
}

/** With [enabled], [state]'s grid draws only rows that fit whole (see [wholeRowsBand]); focus and scrolling are untouched. */
internal fun Modifier.wholeGridRows(state: LazyGridState, enabled: Boolean): Modifier {
    if (!enabled) return this
    return drawWithContent {
        val layout = state.layoutInfo
        val rows = layout.visibleItemsInfo.map { GridRowSpan(it.offset.y, it.offset.y + it.size.height) }
        val band = wholeRowsBand(rows, layout.viewportStartOffset, layout.viewportEndOffset)
        clipRect(
            left = -size.width,
            top = band.top.coerceAtLeast(-size.height),
            right = size.width * 2f,
            bottom = band.bottom.coerceAtMost(size.height * 2f),
        ) { this@drawWithContent.drawContent() }
    }
}
