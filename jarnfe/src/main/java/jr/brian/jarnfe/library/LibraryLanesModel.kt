package jr.brian.jarnfe.library

/** The Recent lane's key; system lanes use their system id. */
internal const val RECENT_LANE_KEY = "lanes.recent"

/** How many thumbnails a closed lane's strip draws around its remembered spot. */
internal const val LANE_STRIP_WINDOW = 25

/** Tiles shown left of the focused one once a lane has scrolled, so the player sees where they came from. */
private const val LANE_TILES_BEFORE = 1

/**
 * One lane: the Recent lane, or one system's games. [systemId] is null for Recent, which never
 * letter jumps since it isn't in name order.
 */
internal data class LibraryLane(
    val key: String,
    val systemId: String?,
    val title: String,
    val games: List<JarnLibraryGame>,
) {
    val isRecent: Boolean get() = systemId == null
}

/**
 * Recent first when anything has been played, then every system that has games, in the systems
 * list's order. A system's games keep [allGames]' order, which is name order.
 */
internal fun libraryLanes(
    systems: List<JarnLibrarySystem>,
    allGames: List<JarnLibraryGame>,
    recent: List<JarnLibraryGame>,
    recentTitle: String,
): List<LibraryLane> {
    val bySystem = allGames.groupBy { it.systemId }
    val systemLanes = systems.mapNotNull { system ->
        bySystem[system.id]?.takeIf { it.isNotEmpty() }?.let { LibraryLane(system.id, system.id, system.title, it) }
    }
    val recentLane = recent.takeIf { it.isNotEmpty() }?.let { LibraryLane(RECENT_LANE_KEY, null, recentTitle, it) }
    return listOfNotNull(recentLane) + systemLanes
}

/** The lane at [key], else the one for [fallbackSystemId], else the first system lane (or Recent when it's all there is). */
internal fun laneIndexFor(lanes: List<LibraryLane>, key: String?, fallbackSystemId: String?): Int {
    if (lanes.isEmpty()) return -1
    lanes.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { return it }
    lanes.indexOfFirst { it.systemId != null && it.systemId == fallbackSystemId }.takeIf { it >= 0 }?.let { return it }
    return lanes.indexOfFirst { !it.isRecent }.takeIf { it >= 0 } ?: 0
}

/** Where a lane's remembered game sits in it, or its first game when that game is gone. */
internal fun laneFocusIndex(lane: LibraryLane, rememberedId: String?): Int =
    lane.games.indexOfFirst { it.id == rememberedId }.coerceAtLeast(0)

/**
 * Up and Down between lanes, and Left and Right along one, stop at the ends rather than wrapping.
 * Null when there is nowhere to go.
 */
internal fun laneStep(current: Int, delta: Int, count: Int): Int? =
    (current + delta).takeIf { it in 0 until count && it != current }

/**
 * The first tile an open lane shows: one tile before the focused one once it has moved, never
 * leaving empty room after the last tile when [visible] tiles fit.
 */
internal fun laneRowOffset(count: Int, focused: Int, visible: Int): Int =
    maxOf(0, minOf(focused - LANE_TILES_BEFORE, count - visible.coerceAtLeast(1)))

/**
 * The first lane the list shows: the one above the open lane, so the player sees where Up goes,
 * except near the end, where earlier lanes fill the room the last lanes leave.
 * [closedAfterOpen] is how many closed lanes fit below the open one with one closed lane above it.
 */
internal fun laneListFirst(count: Int, open: Int, closedAfterOpen: Int): Int {
    val below = count - 1 - open
    val extraAbove = (closedAfterOpen - below).coerceAtLeast(0)
    return (open - 1 - extraAbove).coerceIn(0, maxOf(0, open))
}

/** The thumbnails a closed lane's strip draws: [window] of them, starting a few before [focused]. */
internal fun laneStripRange(count: Int, focused: Int, window: Int = LANE_STRIP_WINDOW): IntRange {
    if (count <= 0) return IntRange.EMPTY
    val start = (focused - LANE_STRIP_LEAD).coerceIn(0, maxOf(0, count - window))
    return start until minOf(count, start + window)
}

/** How far apart a newly opened lane's tiles bring in their art, as the design's tile pop does. */
internal const val LANE_TILE_STAGGER_MS = 28L

/**
 * How long tile [index] waits for its art after a lane opens with [firstShown] as its first tile:
 * a step per place across the row, capped at the [visible] tiles, and none for tiles before it.
 */
internal fun laneTileArtDelay(index: Int, firstShown: Int, visible: Int): Long =
    (index - firstShown).coerceIn(0, visible.coerceAtLeast(0)) * LANE_TILE_STAGGER_MS

/** How many thumbnails of [miniWidth] and [gap] a strip [width] wide shows, the last one whole or cut. */
internal fun laneStripFit(width: Float, miniWidth: Float, gap: Float): Int {
    if (width <= 0f || miniWidth <= 0f) return 0
    return kotlin.math.ceil((width + gap) / (miniWidth + gap)).toInt()
}

/** Thumbnails a strip keeps before its marked game, so the mark sits near the strip's start. */
private const val LANE_STRIP_LEAD = 6

/** The index a letter jump in [lane] lands on from [from], or null for Recent or at an end. */
internal fun laneLetterTarget(lane: LibraryLane, from: Int, forward: Boolean, titleKey: (String) -> String): Int? {
    if (lane.isRecent) return null
    return letterJumpTarget(lane.games.size, from, forward) { letterJumpGroup(lane.games[it].title, titleKey) }
}
