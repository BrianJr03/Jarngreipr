package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.narrowView
import jr.brian.core.model.theme.withNarrowEdit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Room kept between a value and whatever stops it, and from the screen's edges. */
private const val ROW_GAP = 0.005f
private const val EDGE_MARGIN = 0.01f

/** Growing along its row, a value stops at this share of the screen; longer values are cut, as in ES-DE. */
private const val MAX_ROW_WIDTH = 0.4f

/** A value is at least this many characters wide on its plate, so "1999" and "1-4" never end in "...". */
internal const val MIN_VALUE_GLYPHS = 5

/** Text whose tops are this close sits on one row, as a stack draws it. */
private const val SAME_TOP = 0.01f

/**
 * ES-DE sizes a value's box for the theme's small font; Jarn's plated text needs more. A one-line
 * value grows along its row into free room, the way its alignment reads (right for start, left
 * for end, both ways for center), and stops at the next thing on that row. A value whose box
 * reaches into the next value, or into a fixed label on its row, is cut to end where that one
 * starts. A value narrower than a few characters also takes room on its other side, and when
 * that isn't enough it pushes the next value along instead of being cut.
 */
internal fun ViewSpec.withRowRoom(view: EsdeView, report: EsdeReportBuilder): ViewSpec {
    val out = layers.toMutableList()
    var changed = false
    layers.filter { it.growsAlongRow() }.forEach { layer ->
        val index = out.indexOfFirst { it.id == layer.id }
        val current = out[index]
        val others = out.filterIndexed { i, _ -> i != index }
        val room = current.roomAlongRow(others, primary.box)
        room.pushed?.let { pushed ->
            out[out.indexOfFirst { it.id == pushed.id }] = pushed
            report.adjusted(view, pushed.elementKey(), EsdeTranslationNote.TextRoomShared)
        }
        if (room.rect == current.rect) return@forEach
        out[index] = current.withRect(room.rect)
        report.adjusted(view, current.elementKey(), EsdeTranslationNote.TextRoomGrown)
        changed = true
    }
    return if (changed) copy(layers = out) else this
}

private fun ThemeLayer.growsAlongRow(): Boolean =
    ((this is ThemeLayer.Text && content !is ThemeText.Static && maxLines == 1) || this is ThemeLayer.Date) && !isDecorText() && !inSlot

/** A value's room on its row, and the next value when it had to move along to make that room. */
private class RowRoom(val rect: ThemeRect, val pushed: ThemeLayer? = null)

private fun ThemeLayer.roomAlongRow(others: List<ThemeLayer>, primary: ThemeRect): RowRoom {
    val left = rect.left()
    val right = left + rect.width
    val onRow = others.filter { verticalOverlap(it.rect, rect) > 0f && !it.isDecorText() && it.stopsRowOf(this) }
    val stops = onRow.map { it.rect } + listOf(primary).filter { verticalOverlap(it, rect) > 0f && !it.overlapsBox(rect) }
    val reached = onRow.filter { it.rect.left() > left + ROW_GAP && it.rect.left() < right }
    val next = (reached.filter { it.isValue() } + reached.filter { it.isFixedText() && abs(it.rect.top() - rect.top()) <= SAME_TOP })
        .minByOrNull { it.rect.left() }
    val rightLimit = next?.rect?.left()?.minus(ROW_GAP) ?: stops.filter { it.left() >= right - ROW_GAP }
        .minOfOrNull { it.left() - ROW_GAP }.let { min(it ?: 1f, 1f - EDGE_MARGIN) }.coerceAtLeast(right)
    val leftLimit = stops.filter { it.left() + it.width <= left + ROW_GAP }
        .maxOfOrNull { it.left() + it.width + ROW_GAP }.let { max(it ?: 0f, EDGE_MARGIN) }.coerceAtMost(left)
    var newLeft = left
    var newRight = min(right, rightLimit)
    val growth = (MAX_ROW_WIDTH - rect.width).coerceAtLeast(0f)
    if (next == null) {
        when (textAlign) {
            ThemeAlign.Start -> newRight = min(rightLimit, right + growth)
            ThemeAlign.End -> newLeft = max(leftLimit, left - growth)
            ThemeAlign.Center -> minOf(rightLimit - right, left - leftLimit, growth / 2f).let { grow ->
                newLeft = left - grow
                newRight = right + grow
            }
        }
    }
    val minWidth = wordsWidth(MIN_VALUE_GLYPHS, textRole)
    if (newRight - newLeft < minWidth) {
        newRight = min(rightLimit, newLeft + minWidth)
        newLeft = max(leftLimit, newRight - minWidth)
    }
    val beside = onRow.filter { it.isValue() && it.rect.left() > left + ROW_GAP }.minByOrNull { it.rect.left() }
    val pushed = beside?.takeIf { newRight - newLeft < minWidth && it.rect.left() - ROW_GAP <= newRight + ROW_GAP }
        ?.movedAlongTo(newLeft + minWidth + ROW_GAP)
    if (pushed != null) newRight = newLeft + minWidth
    if (newLeft == left && newRight == right) return RowRoom(rect, pushed)
    return RowRoom(rect.placed(newLeft, rect.top(), newRight - newLeft, rect.height), pushed)
}

/** This value starting at [newLeft] instead, its end kept, or null when it would no longer have room for a few characters. */
private fun ThemeLayer.movedAlongTo(newLeft: Float): ThemeLayer? {
    val right = rect.left() + rect.width
    if (right - newLeft < wordsWidth(MIN_VALUE_GLYPHS, textRole)) return null
    return withRect(rect.placed(newLeft, rect.top(), right - newLeft, rect.height))
}

private fun ThemeLayer.isFixedText(): Boolean = this is ThemeLayer.Text && content is ThemeText.Static

/**
 * What a value growing along its row stops at: other text and ratings, and pictures, videos and
 * panels it doesn't sit on. Full-width backdrops never stop it.
 */
private fun ThemeLayer.stopsRowOf(value: ThemeLayer): Boolean = when {
    isBackdrop() -> false
    isDetail() || this is ThemeLayer.Rating -> true
    else -> !rect.overlapsBox(value.rect)
}

/**
 * A text list keeps the theme's width share, which on a narrow screen cuts names short while the
 * room beside it sits empty. On narrow screens the list grows sideways into that free room.
 */
internal fun ViewSpec.withNarrowListRoom(view: EsdeView, report: EsdeReportBuilder): ViewSpec {
    val narrow = narrowView()
    val list = narrow.primary as? ThemePrimary.List ?: return this
    val box = list.box
    val beside = narrow.layers.filter { !it.isBackdrop() && verticalOverlap(it.rect, box) > 0f && !it.rect.overlapsBox(box) }
    val left = beside.filter { it.rect.left() + it.rect.width <= box.left() }
        .maxOfOrNull { it.rect.left() + it.rect.width + ROW_GAP }.let { max(it ?: 0f, EDGE_MARGIN) }
    val right = beside.filter { it.rect.left() >= box.left() + box.width }
        .minOfOrNull { it.rect.left() - ROW_GAP }.let { min(it ?: 1f, 1f - EDGE_MARGIN) }
    if (left >= box.left() && right <= box.left() + box.width) return this
    val widened = box.placed(min(left, box.left()), box.top(), max(right, box.left() + box.width) - min(left, box.left()), box.height)
    report.adjusted(view, null, EsdeTranslationNote.NarrowListWidened)
    return withNarrowEdit(narrow.copy(primary = list.copy(box = widened)))
}
