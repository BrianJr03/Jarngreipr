package jr.brian.jarnfe.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Lane map's letters, where Up and Down go, and where the Deck returns to. */
class LibraryLaneMapModelTest {

    private fun game(id: String, title: String) = JarnLibraryGame(id, "snes", title)
    private val lane = LibraryLane(
        key = "snes",
        systemId = "snes",
        title = "Super NES",
        games = listOf(game("a", "Alpha"), game("b", "Axe"), game("c", "Comet"), game("d", "Zeta"), game("e", "1942")),
    )
    private val recent = LibraryLane(RECENT_LANE_KEY, null, "Recently played", lane.games)
    private val key: (String) -> String = { it }

    @Test
    fun `the grid is A to Z, 13 by 2`() {
        assertEquals(26, LaneMapLetters.size)
        assertEquals(listOf('A', 'N'), LaneMapLetters.chunked(LANE_MAP_COLUMNS).map { it.first() })
    }

    @Test
    fun `only letters with games are enabled, and none on recent`() {
        assertEquals(setOf('A', 'C', 'Z'), laneMapLetters(lane, key))
        assertTrue(laneMapLetters(recent, key).isEmpty())
    }

    @Test
    fun `a letter jumps to its first game`() {
        assertEquals(0, laneMapLetterTarget(lane, 'A', key))
        assertEquals(2, laneMapLetterTarget(lane, 'C', key))
        assertNull(laneMapLetterTarget(lane, 'B', key))
        assertNull(laneMapLetterTarget(recent, 'A', key))
    }

    @Test
    fun `down from play lands on the current letter, or the nearest one with games`() {
        val enabled = laneMapLetters(lane, key)
        assertEquals('C', laneMapEntryLetter('C', enabled))
        assertEquals('A', laneMapEntryLetter('B', enabled))
        assertEquals('Z', laneMapEntryLetter('X', enabled))
        assertEquals('A', laneMapEntryLetter(null, enabled))
        assertNull(laneMapEntryLetter('A', emptySet()))
    }

    @Test
    fun `the current letter is the selected game's, when it is in the grid`() {
        assertEquals('C', laneMapCurrentLetter(lane, 2, key))
        assertNull(laneMapCurrentLetter(lane, 4, key))
        assertNull(laneMapCurrentLetter(recent, 0, key))
    }

    @Test
    fun `up from the top row goes to play, or favourite at the row's end`() {
        assertEquals(LaneMapUp.Play, laneMapUp(0))
        assertEquals(LaneMapUp.Play, laneMapUp(10))
        assertEquals(LaneMapUp.Favorite, laneMapUp(11))
        assertEquals(LaneMapUp.Favorite, laneMapUp(12))
    }

    @Test
    fun `a lane row's dot sits at its remembered game`() {
        assertEquals(0f, laneMapTrack(0, 5), 0f)
        assertEquals(0.5f, laneMapTrack(2, 5), 0f)
        assertEquals(1f, laneMapTrack(4, 5), 0f)
        assertEquals(0f, laneMapTrack(0, 1), 0f)
    }

    @Test
    fun `the deck returns to the spot it left only while the game is the same`() {
        val spot = LaneMapSpot.Letter('C')
        assertEquals(spot, laneMapReturn(spot, leftFrom = "c", gameId = "c"))
        assertNull(laneMapReturn(spot, leftFrom = "c", gameId = "d"))
        assertNull(laneMapReturn(null, leftFrom = "c", gameId = "c"))
    }
}
