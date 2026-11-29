package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.model.theme.stack
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** The shelf's room above the card for its focus float (20dp on the reference stage)... */
private const val FOCUS_MARGIN = 0.06f

/** ...under it with no caption (20dp) and with one (48dp)... */
private const val NO_CAPTION_ROOM = 0.057f
private const val CAPTION_ROOM = 0.14f

/** ...where the card's middle sits in a row's height when it fits... */
private const val CARD_CENTER_Y = 0.42f

/** ...and how far the focused card's float and ring reach past it, up and to the sides. */
private const val FOCUS_RISE = 0.03f
private const val FOCUS_SIDE = 0.015f

private const val CLEAR_GAP = 0.005f

/** How far an icon may sit from the label it belongs with. */
private const val ICON_GAP = 0.03f

/**
 * ES-DE places labels for its own focused item; Jarn's focused card is bigger (it floats and has a
 * ring), so a label laid just above, below or beside it ends up on the card. Text that would sit
 * on the focused card moves just off it, away from its middle, with its icons and the rest of its
 * stack, pushing details beyond it along. Text that can't move without leaving [top] to [bottom],
 * or without going under a picture drawn over it (a marquee), stays; a fixed label that has to
 * stay on the card goes instead, as the card would cover it.
 */
internal fun ViewSpec.clearOfFocusedTile(top: Float, bottom: Float, view: EsdeView, report: EsdeReportBuilder): ViewSpec {
    val shelf = primary as? ThemePrimary.Shelf ?: return this
    val focused = shelf.focusedRect() ?: return this
    val vertical = shelf.axis == ThemeAxis.Vertical
    val groupOf = layers.associate { it.id to it.groupKey(layers) }
    val groups = detailGroups(groupOf)
    if (groups.isEmpty()) return this
    val lowestZ = layers.filter { groupOf[it.id] != null }.groupBy { groupOf.getValue(it.id)!! }.mapValues { (_, members) -> members.minOf { it.z } }
    val obstacles = layers.filter { groupOf[it.id] == null && it.coversText() }
    val push = ClearancePush(groups, vertical, if (vertical) EDGE_LIMIT else top, if (vertical) 1f - EDGE_LIMIT else bottom) { key, rect ->
        obstacles.any { it.z > lowestZ.getValue(key) && it.rect.overlapsBox(rect) && !it.rect.overlapsBox(groups.getValue(key)) }
    }
    groups.filter { (_, rect) -> rect.overlapsBox(focused) }.entries
        .sortedBy { (_, rect) -> if (vertical) abs(rect.middleX() - focused.middleX()) else abs(rect.middleY() - focused.middleY()) }
        .forEach { (key, _) -> push.offFocus(key, focused) }
    val shifts = push.shifts
    val covered = groups.filter { (key, rect) -> key !in shifts && rect.overlapsBox(focused) }.keys
        .filter { key -> layers.filter { groupOf[it.id] == key }.all { it is ThemeLayer.Picture || (it is ThemeLayer.Text && it.content is ThemeText.Static) } }
        .toSet()
    if (shifts.isEmpty() && covered.isEmpty()) return this
    shifts.keys.forEach { key ->
        val members = layers.filter { groupOf[it.id] == key }
        (members.firstOrNull { it !is ThemeLayer.Picture } ?: members.firstOrNull())
            ?.let { report.adjusted(view, it.elementKey(), EsdeTranslationNote.KeptClearOfFocus) }
    }
    layers.filter { groupOf[it.id] in covered && it !is ThemeLayer.Picture }
        .forEach { report.dropped(view, it.elementKey(), EsdeTranslationNote.LabelUnderFocus) }
    return copy(
        layers = layers.filterNot { groupOf[it.id] in covered }.map { layer ->
            val by = groupOf[layer.id]?.let { shifts[it] } ?: return@map layer
            val moved = if (vertical) layer.rect.copy(x = layer.rect.x + by) else layer.rect.copy(y = layer.rect.y + by)
            layer.withRect(moved)
        },
    )
}

/**
 * A stack's rows grow taller than the theme's small font needs, so its last row (often the
 * description) is left less room than the theme gave it. That row reaches down to whatever is
 * next below it (other details, art, the focused card or the list), or to [bottom].
 */
internal fun ViewSpec.withLastRowsReachingDown(bottom: Float): ViewSpec {
    val primaryTop = ((primary as? ThemePrimary.Shelf)?.focusedRect() ?: primary.box)
    val stacks = layers.filter { it.stack != null && it !is ThemeLayer.Picture }.groupBy { it.stack!! }
    var out = layers
    stacks.forEach { (name, members) ->
        val lastTop = members.maxOf { it.rect.top() }
        val last = members.filter { it.rect.top() >= lastTop - LAST_ROW_SLACK }.singleOrNull() as? ThemeLayer.Text ?: return@forEach
        if (last.maxLines < 2) return@forEach
        val lastBottom = last.rect.top() + last.rect.height
        val below = out.filter { it.stack != name && !it.isBackdrop() && it.rect.top() >= lastBottom - LAST_ROW_SLACK && it.sharesColumnWith(last.rect) }
            .map { it.rect.top() } + listOf(primaryTop).filter { it.top() >= last.rect.top() && it.sharesColumnWith(last.rect) }.map { it.top() }
        val reach = min(below.minOrNull() ?: bottom, bottom) - CLEAR_GAP
        if (reach <= lastBottom) return@forEach
        out = out.map { if (it.id == last.id) last.copy(rect = last.rect.placed(last.rect.left(), last.rect.top(), last.rect.width, reach - last.rect.top())) else it }
    }
    return if (out === layers) this else copy(layers = out)
}

private const val LAST_ROW_SLACK = 0.005f

private fun ThemeLayer.sharesColumnWith(other: ThemeRect): Boolean = rect.sharesColumnWith(other)

private fun ThemeRect.sharesColumnWith(other: ThemeRect): Boolean =
    left() < other.left() + other.width && other.left() < left() + width

/** Art drawn as its own picture or video, which hides text moved under it. */
private fun ThemeLayer.coversText(): Boolean =
    (this is ThemeLayer.Picture && !isDecor() || this is ThemeLayer.Video) && !isBackdrop()

private const val EDGE_LIMIT = 0.01f

/**
 * Jarn's focused card, placed the way its shelf places it: a row fits the item size under the
 * focus float and over the caption room, near [CARD_CENTER_Y] of its height, shrinking when it
 * has to; a column centers it. Grown by the float and the ring.
 */
private fun ThemePrimary.Shelf.focusedRect(): ThemeRect? {
    val item = itemSize ?: return null
    if (item.width <= 0f || item.height <= 0f) return null
    val vertical = axis == ThemeAxis.Vertical
    val room = if (vertical) box.height - 2f * FOCUS_MARGIN else box.height - FOCUS_MARGIN - if (showTitle) CAPTION_ROOM else NO_CAPTION_ROOM
    val height = min(item.height, room.coerceAtLeast(0f))
    if (height <= 0f) return null
    val width = item.width * height / item.height
    val themeY = focusY?.let { box.top() + it * box.height }
    val centerY = if (vertical) {
        themeY ?: (box.top() + box.height / 2f)
    } else {
        val highest = box.top() + FOCUS_MARGIN + height / 2f
        (themeY ?: (box.top() + box.height * CARD_CENTER_Y)).coerceIn(highest, max(highest, highest + room - height))
    }
    val centerX = focusX?.let { box.left() + it * box.width } ?: (box.left() + box.width / 2f)
    return ThemeRect(
        x = centerX - width / 2f - FOCUS_SIDE,
        y = centerY - height / 2f - FOCUS_RISE,
        width = width + 2f * FOCUS_SIDE,
        height = height + 2f * FOCUS_RISE,
    )
}

/**
 * Details that move as one: a stack with its icons, one value with its icons and labels, or a
 * fixed label on its own. Keyed by group, with their rows' bounds.
 */
private fun ViewSpec.detailGroups(groupOf: Map<String, String?>): Map<String, ThemeRect> =
    layers.mapNotNull { layer -> groupOf[layer.id]?.let { it to layer } }
        .groupBy({ it.first }, { it.second })
        .filterValues { members -> members.any { it.isDetail() || it is ThemeLayer.Rating } }
        .mapValues { (_, members) -> members.filterNot { it is ThemeLayer.Picture }.ifEmpty { members }.map { it.rect }.reduce { a, b -> a.union(b) } }

private fun ThemeLayer.groupKey(layers: List<ThemeLayer>): String? = stack ?: when {
    inSlot -> null
    this is ThemeLayer.Picture && isDecor() -> (decorPartnerIn(layers) ?: labelBeside(layers))?.let { it.stack ?: it.groupKey(layers) }
    isDecor() -> decorPartnerIn(layers).let { partner ->
        when {
            partner == null -> id
            partner.inSlot -> null
            else -> partner.stack ?: partner.id
        }
    }
    isDetail() || this is ThemeLayer.Rating -> id
    else -> null
}

/** The fixed label an icon sits beside when no value is near enough, so the icon moves with the label's value. */
private fun ThemeLayer.labelBeside(layers: List<ThemeLayer>): ThemeLayer? =
    layers.filter { it.id != id && it is ThemeLayer.Text && it.content is ThemeText.Static && it.rect.sharesRowWith(rect) }
        .filter { gapBetween(it.rect, rect) <= ICON_GAP }
        .minByOrNull { gapBetween(it.rect, rect) }

/**
 * Moves groups off the focused card along one axis (down the screen for a row, across for a
 * column), and every group one lands on further the same way, staying between [min] and [max].
 * A move that would leave that range is undone with everything it pushed.
 */
private class ClearancePush(
    groups: Map<String, ThemeRect>,
    private val vertical: Boolean,
    private val min: Float,
    private val max: Float,
    private val blocked: (key: String, moved: ThemeRect) -> Boolean,
) {
    private val current = groups.toMutableMap()
    val shifts = HashMap<String, Float>()

    fun offFocus(key: String, focused: ThemeRect) {
        val rect = current.getValue(key)
        if (!rect.overlapsBox(focused)) return
        val before = if (vertical) rect.middleX() < focused.middleX() else rect.middleY() < focused.middleY()
        val savedRects = HashMap(current)
        val savedShifts = HashMap(shifts)
        if (!push(key, if (before) focused.start() - CLEAR_GAP else focused.end() + CLEAR_GAP, before, current.size)) {
            current.putAll(savedRects)
            shifts.clear()
            shifts.putAll(savedShifts)
        }
    }

    private fun push(key: String, edge: Float, before: Boolean, depth: Int): Boolean {
        if (depth < 0) return false
        val rect = current.getValue(key)
        val by = if (before) min(0f, edge - rect.end()) else max(0f, edge - rect.start())
        if (by == 0f) return true
        val moved = rect.shiftedBy(by)
        if (moved.start() < min || moved.end() > max || blocked(key, moved)) return false
        current[key] = moved
        shifts[key] = (shifts[key] ?: 0f) + by
        val next = if (before) moved.start() - CLEAR_GAP else moved.end() + CLEAR_GAP
        return current.filter { (other, otherRect) -> other != key && otherRect.overlapsBox(moved) }.keys
            .all { other -> push(other, next, before, depth - 1) }
    }

    private fun ThemeRect.start() = if (vertical) left() else top()
    private fun ThemeRect.end() = start() + if (vertical) width else height
    private fun ThemeRect.shiftedBy(by: Float) = if (vertical) copy(x = x + by) else copy(y = y + by)
}

private fun ThemeRect.middleX() = left() + width / 2f
private fun ThemeRect.middleY() = top() + height / 2f
