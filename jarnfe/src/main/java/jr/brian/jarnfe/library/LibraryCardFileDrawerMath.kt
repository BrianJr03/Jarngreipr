package jr.brian.jarnfe.library

import kotlin.math.abs

/** The Drawer's A to Z grid: the rail's letters, "#" first, six to a row. */
internal const val CARD_FILE_DRAWER_COLUMNS = 6

/** Where a D-pad press on the Drawer's letter grid goes (companion spec, section 5). */
internal sealed interface CardFileDrawerMove {
    /** Focus moves to the letter at [index] in [CardFileRailLetters]. */
    data class Letter(val index: Int) : CardFileDrawerMove

    /** Left from the first column leaves the grid for Play. */
    data object ToPlay : CardFileDrawerMove

    /** Nothing that way; focus stays where it is. */
    data object Stay : CardFileDrawerMove
}

/** A direction on the D-pad, as the grid reads it. */
internal enum class CardFileDrawerKey { Up, Down, Left, Right }

/**
 * The grid move from the letter at [from] for [key], over [count] letters [columns] to a row.
 * [present] says which letters have games; the rest can't take focus. Left and Right step to the
 * next letter with games in the row, and Left past the first one goes to Play. Up and Down go to
 * the nearest row that has a letter with games, landing on its letter nearest this column
 * (the left one on a tie).
 */
internal fun cardFileDrawerMove(
    from: Int,
    key: CardFileDrawerKey,
    present: (Int) -> Boolean,
    count: Int = CardFileRailLetters.size,
    columns: Int = CARD_FILE_DRAWER_COLUMNS,
): CardFileDrawerMove {
    if (from !in 0 until count) return CardFileDrawerMove.Stay
    val row = from / columns
    val column = from % columns
    val rowStart = row * columns
    val rowEnd = minOf(rowStart + columns, count) - 1
    return when (key) {
        CardFileDrawerKey.Left -> (from - 1 downTo rowStart).firstOrNull(present)
            ?.let { CardFileDrawerMove.Letter(it) } ?: CardFileDrawerMove.ToPlay
        CardFileDrawerKey.Right -> (from + 1..rowEnd).firstOrNull(present)
            ?.let { CardFileDrawerMove.Letter(it) } ?: CardFileDrawerMove.Stay
        CardFileDrawerKey.Up, CardFileDrawerKey.Down -> {
            val rows = (count + columns - 1) / columns
            val step = if (key == CardFileDrawerKey.Down) 1 else -1
            generateSequence(row + step) { it + step }
                .takeWhile { it in 0 until rows }
                .firstNotNullOfOrNull { target -> nearestInRow(target, column, present, count, columns) }
                ?.let { CardFileDrawerMove.Letter(it) } ?: CardFileDrawerMove.Stay
        }
    }
}

private fun nearestInRow(row: Int, column: Int, present: (Int) -> Boolean, count: Int, columns: Int): Int? {
    val start = row * columns
    val end = minOf(start + columns, count) - 1
    return (start..end).filter(present).minWithOrNull(compareBy<Int> { abs(it % columns - column) }.thenBy { it })
}

/**
 * The letter focus lands on when it enters the grid: the drum's [current] letter (where the pill
 * is), or the nearest letter with games when that one has none, or null with no games at all.
 */
internal fun cardFileDrawerEntry(current: String, present: (Int) -> Boolean, count: Int = CardFileRailLetters.size): Int? {
    val at = cardFileRailIndex(current)
    if (present(at)) return at
    return (0 until count).filter(present).minWithOrNull(compareBy<Int> { abs(it - at) }.thenBy { it })
}

/** The letter cell focus was on for [gameId] when the player last left the grid side of the Drawer. */
internal data class CardFileDrawerSpot(val cell: Int, val gameId: String)

/**
 * Where the Deck's entry focus goes (companion spec, rule 1): back to the letter cell the player
 * left the Deck from when the settled game is still [gameId], otherwise null for Play.
 */
internal fun cardFileDrawerReturn(spot: CardFileDrawerSpot?, gameId: String): Int? = spot?.takeIf { it.gameId == gameId }?.cell

/** Where a jump to [letter] lands in a list grouped as [letters]: its first game, or null when it has none. */
internal fun cardFileLetterStart(letters: CardFileLetters, letter: String): Int? =
    letters.groups.indexOf(letter).takeIf { it >= 0 }

/** The top screen's A to Z rail shows for a letter-jumping list, and slides away while the Drawer shows. */
internal fun cardFileRailVisible(letterJump: Boolean, drawerShown: Boolean): Boolean = letterJump && !drawerShown
