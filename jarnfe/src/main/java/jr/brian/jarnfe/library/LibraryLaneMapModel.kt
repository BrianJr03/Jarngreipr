package jr.brian.jarnfe.library

/** The A to Z grid's letters, 13 to a row over 2 rows. */
internal val LaneMapLetters: List<Char> = ('A'..'Z').toList()
internal const val LANE_MAP_COLUMNS = 13

/** From this column on, Up from the grid's top row goes to Favourite, which sits at the row's right end. */
internal const val LANE_MAP_FAVORITE_COLUMN = 11

/** Where Up from a top row letter goes. */
internal enum class LaneMapUp { Play, Favorite }

/** Up from the letter in [column] of the top row: Play under most of the row, Favourite at its end. */
internal fun laneMapUp(column: Int): LaneMapUp =
    if (column >= LANE_MAP_FAVORITE_COLUMN) LaneMapUp.Favorite else LaneMapUp.Play

/** The letters [lane] has games under, read from [titleKey] as the Stage's letter jump does. None on Recent. */
internal fun laneMapLetters(lane: LibraryLane, titleKey: (String) -> String): Set<Char> {
    if (lane.isRecent) return emptySet()
    return lane.games.mapNotNullTo(HashSet()) { game ->
        letterJumpGroup(game.title, titleKey).singleOrNull()?.takeIf { it in 'A'..'Z' }
    }
}

/** The first game in [lane] under [letter], or null when it has none (or the lane is Recent). */
internal fun laneMapLetterTarget(lane: LibraryLane, letter: Char, titleKey: (String) -> String): Int? {
    if (lane.isRecent) return null
    return lane.games.indexOfFirst { letterJumpGroup(it.title, titleKey) == letter.toString() }.takeIf { it >= 0 }
}

/** The letter of [lane]'s game at [index], when it is one of the grid's. */
internal fun laneMapCurrentLetter(lane: LibraryLane, index: Int, titleKey: (String) -> String): Char? {
    if (lane.isRecent) return null
    val game = lane.games.getOrNull(index) ?: return null
    return letterJumpGroup(game.title, titleKey).singleOrNull()?.takeIf { it in 'A'..'Z' }
}

/**
 * Where Down from Play or Favourite lands in the grid: [current] when it has games, else the
 * nearest letter that does (the earlier one on a tie). Null when no letter has games.
 */
internal fun laneMapEntryLetter(current: Char?, enabled: Set<Char>): Char? {
    if (enabled.isEmpty()) return null
    if (current != null && current in enabled) return current
    val from = LaneMapLetters.indexOf(current ?: 'A').coerceAtLeast(0)
    return enabled.minWith(compareBy<Char>({ kotlin.math.abs(LaneMapLetters.indexOf(it) - from) }, { it }))
}

/** How far through its lane [index] sits, 0 at the first game and 1 at the last, for a lane row's dot. */
internal fun laneMapTrack(index: Int, count: Int): Float =
    if (count <= 1) 0f else (index.toFloat() / (count - 1)).coerceIn(0f, 1f)

/** Where the lane map last had focus: a lane row or a letter. Play and Favourite are the default. */
internal sealed interface LaneMapSpot {
    data class Lane(val key: String) : LaneMapSpot
    data class Letter(val letter: Char) : LaneMapSpot
}

/**
 * Coming back to the Deck lands on [spot] when the Stage still shows [gameId], the game the player
 * left from (rule 1 of the companion controller spec); otherwise it lands on Play.
 */
internal fun laneMapReturn(spot: LaneMapSpot?, leftFrom: String?, gameId: String): LaneMapSpot? =
    spot?.takeIf { leftFrom == gameId }
