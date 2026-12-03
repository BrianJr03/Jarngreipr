package jr.brian.jarnfe.library

import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.session.StageRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lane building, focus memory, and the offset math Lanes scrolls by. */
class LibraryLanesModelTest {

    private val snes = JarnLibrarySystem("snes", "Super NES", 3)
    private val n64 = JarnLibrarySystem("n64", "Nintendo 64", 2)
    private val empty = JarnLibrarySystem("gb", "Game Boy", 0)
    private fun game(id: String, system: String, title: String = id) = JarnLibraryGame(id, system, title)
    private val all = listOf(
        game("a1", "snes", "Alpha"),
        game("b1", "n64", "Bravo"),
        game("a2", "snes", "Axe"),
        game("c1", "snes", "Comet"),
        game("d1", "n64", "Delta"),
    )

    @Test
    fun `recent comes first, then systems with games in systems order`() {
        val lanes = libraryLanes(listOf(snes, empty, n64), all, listOf(all[3]), "Recently played")

        assertEquals(listOf(RECENT_LANE_KEY, "snes", "n64"), lanes.map { it.key })
        assertTrue(lanes[0].isRecent)
        assertEquals(listOf("a1", "a2", "c1"), lanes[1].games.map { it.id })
        assertEquals(listOf("b1", "d1"), lanes[2].games.map { it.id })
    }

    @Test
    fun `no recent lane until something is played`() {
        assertEquals(listOf("snes", "n64"), libraryLanes(listOf(snes, n64), all, emptyList(), "R").map { it.key })
    }

    @Test
    fun `the open lane is the remembered one, else the focused system, else the first system`() {
        val lanes = libraryLanes(listOf(snes, n64), all, listOf(all[0]), "R")

        assertEquals(0, laneIndexFor(lanes, RECENT_LANE_KEY, "n64"))
        assertEquals(2, laneIndexFor(lanes, null, "n64"))
        assertEquals(1, laneIndexFor(lanes, "gone", null))
        assertEquals(-1, laneIndexFor(emptyList(), null, null))
    }

    @Test
    fun `a lane focuses its remembered game, or its first when that game is gone`() {
        val lane = libraryLanes(listOf(snes), all, emptyList(), "R").single()

        assertEquals(1, laneFocusIndex(lane, "a2"))
        assertEquals(0, laneFocusIndex(lane, "missing"))
        assertEquals(0, laneFocusIndex(lane, null))
    }

    @Test
    fun `steps stop at the ends`() {
        assertEquals(1, laneStep(0, 1, 3))
        assertNull(laneStep(0, -1, 3))
        assertNull(laneStep(2, 1, 3))
    }

    @Test
    fun `an open lane keeps one tile before the focused one and never scrolls past its end`() {
        assertEquals(0, laneRowOffset(count = 38, focused = 0, visible = 5))
        assertEquals(0, laneRowOffset(count = 38, focused = 1, visible = 5))
        assertEquals(3, laneRowOffset(count = 38, focused = 4, visible = 5))
        assertEquals(33, laneRowOffset(count = 38, focused = 37, visible = 5))
        assertEquals(0, laneRowOffset(count = 3, focused = 2, visible = 5))
    }

    @Test
    fun `the lane list shows one lane above the open one, more near the end`() {
        assertEquals(0, laneListFirst(count = 6, open = 0, closedAfterOpen = 2))
        assertEquals(0, laneListFirst(count = 6, open = 1, closedAfterOpen = 2))
        assertEquals(2, laneListFirst(count = 6, open = 3, closedAfterOpen = 2))
        assertEquals(2, laneListFirst(count = 6, open = 4, closedAfterOpen = 2))
        assertEquals(2, laneListFirst(count = 6, open = 5, closedAfterOpen = 2))
        assertEquals(0, laneListFirst(count = 2, open = 1, closedAfterOpen = 4))
    }

    @Test
    fun `a closed strip draws a window around the left off game`() {
        assertEquals(0 until 25, laneStripRange(count = 100, focused = 3))
        assertEquals(44 until 69, laneStripRange(count = 100, focused = 50))
        assertEquals(75 until 100, laneStripRange(count = 100, focused = 99))
        assertEquals(0 until 10, laneStripRange(count = 10, focused = 9))
        assertTrue(laneStripRange(count = 0, focused = 0).isEmpty())
    }

    @Test
    fun `a newly opened lane brings its tiles' art in a step apart`() {
        assertEquals(0L, laneTileArtDelay(index = 3, firstShown = 3, visible = 5))
        assertEquals(2 * LANE_TILE_STAGGER_MS, laneTileArtDelay(index = 5, firstShown = 3, visible = 5))
        assertEquals(5 * LANE_TILE_STAGGER_MS, laneTileArtDelay(index = 30, firstShown = 3, visible = 5))
        assertEquals(0L, laneTileArtDelay(index = 1, firstShown = 3, visible = 5))
    }

    @Test
    fun `a strip holds the thumbnails its width shows`() {
        assertEquals(5, laneStripFit(width = 100f, miniWidth = 22f, gap = 3f))
        assertEquals(0, laneStripFit(width = 0f, miniWidth = 22f, gap = 3f))
        assertEquals(1, laneStripFit(width = 10f, miniWidth = 22f, gap = 3f))
    }

    @Test
    fun `letter jumps skip a letter group and do nothing on recent`() {
        val lanes = libraryLanes(listOf(snes), all, listOf(all[0], all[3]), "R")

        assertEquals(2, laneLetterTarget(lanes[1], from = 0, forward = true) { it })
        assertEquals(0, laneLetterTarget(lanes[1], from = 2, forward = false) { it })
        assertNull(laneLetterTarget(lanes[0], from = 0, forward = true) { it })
    }

    @Test
    fun `a lane game is the systems tab's selection and plays on A`() {
        val state = JarnLibraryState(systems = JarnLibraryFeed.ready(listOf(snes, n64)))
        val focused = state.focusLaneGame(all[1], recentLane = false)

        assertEquals(LibrarySelection.Game(all[1]), focused.selection(StageRoute.Library, LibrarySection.Systems))
        assertEquals(LibraryConfirm.Play, focused.confirmFor(StageRoute.Library, LibrarySection.Systems, canPlay = true))
        assertEquals("n64", focused.focusedSystemId)
        assertEquals("b1", focused.focusedGameBySystem["n64"])
        assertEquals(LibraryConfirm.Open, focused.clearLaneFocus().confirmFor(StageRoute.Library, LibrarySection.Systems, true))
    }

    @Test
    fun `the recent lane remembers its own game and leaves the focused system alone`() {
        val state = JarnLibraryState(focusedSystemId = "snes").focusLaneGame(all[1], recentLane = true)

        assertEquals("b1", state.focusedRecentId)
        assertEquals("snes", state.focusedSystemId)
        assertTrue(state.focusedGameBySystem.isEmpty())
    }
}
