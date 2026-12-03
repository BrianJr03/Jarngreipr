package jr.brian.jarnfe.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val EPS = 0.001f

class LibraryStacksMapGeometryTest {
    private val groups = listOf("#", "A", "A", "B", "D", "D", "D", "Z")
    private val stops = stacksMapStops(groups.size) { groups[it] }

    @Test
    fun `in Name order each letter's first game is a stop`() {
        assertEquals(listOf(0 to "#", 1 to "A", 3 to "B", 4 to "D", 7 to "Z"), stops.map { it.index to it.label })
    }

    @Test
    fun `another order stops at even points instead`() {
        val even = stacksMapStops(2000, groupAt = null)
        assertEquals(STACKS_MAP_EVEN_STOPS, even.size)
        assertEquals(0, even.first().index)
        assertEquals(76, even[1].index)
        assertEquals(listOf(0, 1, 2), stacksMapStops(3, groupAt = null).map { it.index })
    }

    @Test
    fun `no games and one game`() {
        assertTrue(stacksMapStops(0) { "A" }.isEmpty())
        assertEquals(listOf(StacksMapStop(0, "A")), stacksMapStops(1) { "A" })
        assertNull(stacksMapStep(emptyList(), 0, forward = true))
    }

    @Test
    fun `the caret steps letter by letter and stops at the ends`() {
        assertEquals(3, stacksMapStep(stops, 1, forward = true)?.index)
        assertEquals(3, stacksMapStep(stops, 2, forward = true)?.index)
        assertEquals(1, stacksMapStep(stops, 3, forward = false)?.index)
        assertEquals(4, stacksMapStep(stops, 6, forward = false)?.index)
        assertNull(stacksMapStep(stops, 7, forward = true))
        assertNull(stacksMapStep(stops, 0, forward = false))
    }

    @Test
    fun `a game's stop is the start of its letter`() {
        assertEquals("D", stacksMapStopOf(stops, 6)?.label)
        assertEquals("A", stacksMapStopOf(stops, 2)?.label)
        assertEquals("#", stacksMapStopOf(stops, 0)?.label)
    }

    @Test
    fun `x and the game under it agree`() {
        assertEquals(5f, stacksMapX(0f, 10, 100f), EPS)
        assertEquals(95f, stacksMapX(9f, 10, 100f), EPS)
        (0 until 10).forEach { assertEquals(it, stacksMapIndexAt(stacksMapX(it.toFloat(), 10, 100f), 10, 100f)) }
        assertEquals(0, stacksMapIndexAt(-20f, 10, 100f))
        assertEquals(9, stacksMapIndexAt(500f, 10, 100f))
        assertEquals(0, stacksMapIndexAt(50f, 0, 100f))
    }

    @Test
    fun `a short list gets a bar per game and a long one shares bars`() {
        assertEquals(48, stacksMapBars(48, 600f))
        assertEquals(300, stacksMapBars(2000, 600f))
        assertEquals(0, stacksMapBars(0, 600f))
    }

    @Test
    fun `buckets cover two thousand games with no gaps or overlaps`() {
        val bars = stacksMapBars(2000, 600f)
        val starts = (0..bars).map { stacksMapBucketStart(it, bars, 2000) }
        assertEquals(0, starts.first())
        assertEquals(2000, starts.last())
        assertTrue(starts.zipWithNext().all { (a, b) -> b - a in 6..7 })
    }

    @Test
    fun `bar heights stay inside the slim track and are steady`() {
        listOf("", "a", "snes/mario.sfc", "x".repeat(40)).forEach { key ->
            val height = stacksMapBarHeightDp(key)
            assertTrue(height in 26f..43f)
            assertTrue(height + STACKS_MAP_BAR_INSET_DP <= STACKS_MAP_TRACK_DP)
            assertEquals(height, stacksMapBarHeightDp(key), 0f)
        }
    }

    @Test
    fun `the bracket covers the Stage's spines and stays in the list`() {
        val window = stacksMapWindow(100f, 10, 22, 2000)
        assertEquals(90f, window.start, EPS)
        assertEquals(122f, window.endInclusive, EPS)
        val start = stacksMapWindow(2f, 10, 22, 2000)
        assertEquals(0f, start.start, EPS)
        val end = stacksMapWindow(1995f, 10, 22, 2000)
        assertEquals(1999f, end.endInclusive, EPS)
    }

    @Test
    fun `letter marks are thinned so they never crowd`() {
        val crowded = stacksMapMarks(stops, groups.size, width = 80f, minGap = 16f)
        assertEquals(listOf(0, 3, 7), crowded.map { it.index })
        assertEquals(stops, stacksMapMarks(stops, groups.size, width = 800f, minGap = 16f))
    }
}
