package jr.brian.jarnfe.themekit

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.stack
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** True inside a stack, where a layer takes only the height its content needs. */
internal val LocalThemeStacked = compositionLocalOf { false }

/** What one slot of a placed view draws: a layer on its own, or a stack of layers as one column. */
internal sealed interface ThemeSlotItem {
    val key: String
    val bounds: ThemePxRect

    data class Single(val placed: PlacedThemeLayer) : ThemeSlotItem {
        override val key: String get() = placed.layer.id
        override val bounds: ThemePxRect get() = placed.bounds
    }

    data class Stack(val name: String, val members: List<PlacedThemeLayer>) : ThemeSlotItem {
        override val key: String get() = STACK_KEY_PREFIX + name

        /** The rows' bounds; pictures riding along may reach past them. */
        override val bounds: ThemePxRect
            get() = members.filterNot { it.isRider() }.ifEmpty { members }.map { it.bounds }.reduce(ThemePxRect::union)
    }
}

/** A picture in a stack: it moves with a row instead of making one. */
internal fun PlacedThemeLayer.isRider(): Boolean = layer is ThemeLayer.Picture

/** Layers in draw order, each stack gathered where its first member draws. */
internal fun List<PlacedThemeLayer>.slotItems(): List<ThemeSlotItem> {
    val stacks = filter { it.layer.stack != null }.groupBy { it.layer.stack!! }
    val seen = HashSet<String>()
    return mapNotNull { placed ->
        val name = placed.layer.stack ?: return@mapNotNull ThemeSlotItem.Single(placed)
        if (seen.add(name)) ThemeSlotItem.Stack(name, stacks.getValue(name)) else null
    }
}

/**
 * Where each row of a stack lands, as tops relative to the stack. Rows are members sharing a top,
 * in top order; a row whose members measured no height is skipped, and the rest keep the gap
 * they had above them in the theme.
 */
internal fun stackRowTops(rows: List<StackRow>): List<Int?> =
    stackRowTops(rows.map { StackSpan(it.top, it.extent) }, height = Int.MAX_VALUE, minRow = 0) { index, _ -> rows[index].measured }

/**
 * [stackRowTops] in a stack [height] tall: each row is measured by [measure] with the room left
 * under it, but never less than [minRow] (one line), so a long description shortens to fit while
 * a one-line row still reads. A row that would start past the bottom is skipped.
 */
internal fun stackRowTops(rows: List<StackSpan>, height: Int, minRow: Int, measure: (index: Int, room: Int) -> Int): List<Int?> {
    var cursor = 0
    var placedAny = false
    var previousBottom: Int? = null
    return rows.mapIndexed { index, row ->
        val gap = previousBottom?.let { max(0, row.top - it) } ?: 0
        previousBottom = row.top + row.extent
        val top = if (placedAny) cursor + gap else cursor
        val room = height - top
        if (room <= 0) return@mapIndexed null
        val measured = measure(index, max(room, minRow))
        if (measured == 0) return@mapIndexed null
        cursor = top + measured
        placedAny = true
        top
    }
}

/** A stack row: its [top] and [extent] in the theme, and the height its members [measured]. */
internal data class StackRow(val top: Int, val extent: Int, val measured: Int)

/** A stack row's [top] and [extent] in the theme. */
internal data class StackSpan(val top: Int, val extent: Int)

/** The row a picture riding in a stack moves with: the one whose middle is nearest its own. */
internal fun riderRow(rider: ThemePxRect, rows: List<StackSpan>): Int {
    val middle = rider.top + rider.height / 2
    return rows.indices.minBy { abs(rows[it].top + rows[it].extent / 2 - middle) }
}

/**
 * Draws [stack]'s members as a column in its bounds, so empty or short members leave no holes.
 * Rows starting past the bottom are left out; pictures move with their row and hide with it.
 */
@Composable
internal fun ThemeStack(stack: ThemeSlotItem.Stack, layer: @Composable (PlacedThemeLayer) -> Unit) {
    val origin = stack.bounds
    CompositionLocalProvider(LocalThemeStacked provides true) {
        Layout(
            content = { stack.members.forEach { key(it.layer.id) { Box { layer(it) } } } },
        ) { measurables, constraints ->
            val all = measurables.zip(stack.members)
            val rows = all.filterNot { it.second.isRider() }.groupBy { it.second.bounds.top }.toSortedMap().values.toList()
            val spans = rows.map { members -> StackSpan(members.first().second.bounds.top, members.maxOf { it.second.bounds.height }) }
            val measuredRows = arrayOfNulls<List<Pair<Placeable, PlacedThemeLayer>>>(rows.size)
            val tops = stackRowTops(spans, constraints.maxHeight, MinStackRow.roundToPx()) { index, room ->
                val placeables = rows[index].map { (measurable, member) ->
                    val b = member.bounds
                    measurable.measure(Constraints(minWidth = b.width, maxWidth = b.width, maxHeight = min(b.height, room))) to member
                }
                measuredRows[index] = placeables
                placeables.maxOf { it.first.height }
            }
            val riders = all.filter { it.second.isRider() && spans.isNotEmpty() }.mapNotNull { (measurable, member) ->
                val row = riderRow(member.bounds, spans)
                val top = tops[row] ?: return@mapNotNull null
                val b = member.bounds
                Triple(measurable.measure(Constraints.fixed(b.width, b.height)), member, top + b.top - spans[row].top)
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                measuredRows.zip(tops).forEach { (members, top) ->
                    if (members == null || top == null) return@forEach
                    members.forEach { (placeable, member) -> placeable.place(member.bounds.left - origin.left, top) }
                }
                riders.forEach { (placeable, member, top) -> placeable.place(member.bounds.left - origin.left, top) }
            }
        }
    }
}

/** A row always gets this much height when it starts inside its stack: one caption line on its plate. */
private val MinStackRow = 24.dp

private const val STACK_KEY_PREFIX = "jarn-theme-stack:"

internal fun ThemePxRect.union(other: ThemePxRect): ThemePxRect {
    val l = min(left, other.left)
    val t = min(top, other.top)
    return ThemePxRect(l, t, max(right, other.right) - l, max(bottom, other.bottom) - t)
}
