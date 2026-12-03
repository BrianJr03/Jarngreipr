package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import kotlin.math.floor

/** A list not in Name order has no letters, so the map stops at this many even points instead. */
internal const val STACKS_MAP_EVEN_STOPS = 26

/** The narrowest a bar gets on the map, in pixels; past that, neighbouring games share a bar. */
internal const val STACKS_MAP_MIN_BAR_PX = 2f

/** The map's track and its bars, in dp: bars run from the shortest to the tallest so the map reads as boxes. */
internal const val STACKS_MAP_TRACK_DP = 56f
internal const val STACKS_MAP_BAR_INSET_DP = 4f
private const val STACKS_MAP_BAR_MIN_DP = 26f
private const val STACKS_MAP_BAR_STEPS = 18

/** A place the map's caret stops at: the first game of a letter, with the letter shown for it. */
@Immutable
internal data class StacksMapStop(val index: Int, val label: String)

/**
 * The map's stops for [count] games. In Name order each letter group's first game is a stop
 * ([groupAt] gives the group). Otherwise [STACKS_MAP_EVEN_STOPS] even points stand in, labelled by
 * their position, since the letters of another order say nothing about where a game sits.
 */
internal fun stacksMapStops(count: Int, groupAt: ((Int) -> String)?): List<StacksMapStop> {
    if (count <= 0) return emptyList()
    if (groupAt != null) {
        return (0 until count).filter { stacksStartsGroup(it, groupAt) }.map { StacksMapStop(it, groupAt(it)) }
    }
    return (0 until minOf(count, STACKS_MAP_EVEN_STOPS))
        .map { it * count / minOf(count, STACKS_MAP_EVEN_STOPS) }
        .distinct()
        .map { StacksMapStop(it, (it + 1).toString()) }
}

/**
 * The stop the caret moves to from game [from]: the next stop after it, or going back, the last
 * stop before it (the start of its own letter when it sits inside one). Null at either end.
 */
internal fun stacksMapStep(stops: List<StacksMapStop>, from: Int, forward: Boolean): StacksMapStop? =
    if (forward) stops.firstOrNull { it.index > from } else stops.lastOrNull { it.index < from }

/** The stop whose letter [index] belongs to: the last one at or before it. */
internal fun stacksMapStopOf(stops: List<StacksMapStop>, index: Int): StacksMapStop? =
    stops.lastOrNull { it.index <= index } ?: stops.firstOrNull()

/** The middle of [index]'s slot on a [width] wide map of [count] games. */
internal fun stacksMapX(index: Float, count: Int, width: Float): Float =
    if (count <= 0) 0f else (index + 0.5f) / count * width

/** The game under [x] on a [width] wide map of [count] games, kept inside the list. */
internal fun stacksMapIndexAt(x: Float, count: Int, width: Float): Int {
    if (count <= 0 || width <= 0f) return 0
    return floor(x / width * count).toInt().coerceIn(0, count - 1)
}

/**
 * How many bars a [width] pixel map of [count] games draws: one per game while each gets at
 * least [STACKS_MAP_MIN_BAR_PX], otherwise one per bucket of neighbouring games.
 */
internal fun stacksMapBars(count: Int, width: Float): Int =
    minOf(count, (width / STACKS_MAP_MIN_BAR_PX).toInt()).coerceAtLeast(0)

/** The first game of [bar] out of [bars] over [count] games; bar `bars` gives the end. */
internal fun stacksMapBucketStart(bar: Int, bars: Int, count: Int): Int =
    if (bars <= 0) 0 else (bar.toLong() * count / bars).toInt()

/** A bar's height in dp, steady for a game's [key]: 26 to 43, so it always clears the inset and the track. */
internal fun stacksMapBarHeightDp(key: String): Float =
    STACKS_MAP_BAR_MIN_DP + Math.floorMod(key.hashCode(), STACKS_MAP_BAR_STEPS)

/** The games the Stage shows around [position]: [before] spines to the left and [after] to the right. */
internal fun stacksMapWindow(position: Float, before: Int, after: Int, count: Int): ClosedFloatingPointRange<Float> {
    val last = (count - 1).coerceAtLeast(0).toFloat()
    return (position - before).coerceIn(0f, last)..(position + after).coerceIn(0f, last)
}

/** The letter marks drawn under the map: a stop is skipped when it would sit closer than [minGap] to the one before. */
internal fun stacksMapMarks(stops: List<StacksMapStop>, count: Int, width: Float, minGap: Float): List<StacksMapStop> {
    var last = Float.NEGATIVE_INFINITY
    return stops.filter { stop ->
        val x = stacksMapX(stop.index.toFloat(), count, width)
        (x - last >= minGap).also { if (it) last = x }
    }
}
