package jr.brian.jarnfe.library

import jr.brian.core.ui.focus.jarnFocusBorderReach
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ANCHOR = 302f
private const val EPS = 0.01f
private const val THOR_DENSITY = 369f / 160f

/** The Stacks template boxes' heights: games on the 860px game list, systems on the 805px stage. */
private const val GAMES_BOX = 0.643f
private const val SYSTEMS_BOX = 0.535f

class LibraryStacksGeometryTest {
    @Test
    fun `the focused item faces out and its neighbours stay spines`() {
        assertEquals(1f, stacksPull(4, 4f), EPS)
        assertEquals(0f, stacksPull(3, 4f), EPS)
        assertEquals(0f, stacksPull(5, 4f), EPS)
        assertEquals(0.5f, stacksPull(4, 4.5f), EPS)
        assertEquals(0.5f, stacksPull(5, 4.5f), EPS)
    }

    @Test
    fun `widths run from a spine to a cover with border room`() {
        assertEquals(STACKS_SPINE, stacksWidth(0f), EPS)
        assertEquals(STACKS_COVER + STACKS_FOCUS_ROOM, stacksWidth(1f), EPS)
        assertEquals(STACKS_SPINE / STACKS_COVER, stacksCoverScale(0f), EPS)
        assertEquals(1f, stacksCoverScale(1f), EPS)
    }

    @Test
    fun `an empty range lays out nothing`() {
        assertEquals(0, stacksLefts(0f, 0, -1, ANCHOR).size)
        assertTrue(stacksWindow(0f, 0, 5, 5).isEmpty())
    }

    @Test
    fun `one item sits on the anchor`() {
        val lefts = stacksLefts(0f, 0, 0, ANCHOR)
        val cover = lefts[0] - STACKS_FOCUS_ROOM / 2
        assertEquals(ANCHOR, cover + stacksWidth(1f) / 2, EPS)
        assertEquals(0..0, stacksWindow(0f, 1, 9, 19))
    }

    @Test
    fun `two items keep a gap and the second follows the first`() {
        val lefts = stacksLefts(0f, 0, 1, ANCHOR)
        val firstRight = lefts[0] - STACKS_FOCUS_ROOM / 2 + stacksWidth(1f)
        assertEquals(firstRight + STACKS_GAP, lefts[1], EPS)
    }

    @Test
    fun `the focused middle stays on the anchor at every step`() {
        for (index in 0 until 10) {
            val lefts = stacksLefts(index.toFloat(), 0, 9, ANCHOR)
            val middle = lefts[index] - STACKS_FOCUS_ROOM / 2 + stacksWidth(1f) / 2
            assertEquals(ANCHOR, middle, EPS)
        }
    }

    @Test
    fun `the shelf slides without jumping between items`() {
        var previous = stacksLefts(3f, 0, 9, ANCHOR)[6]
        var position = 3f
        while (position < 5f) {
            position += 0.01f
            val now = stacksLefts(position, 0, 9, ANCHOR)[6]
            assertTrue("jumped at $position", abs(now - previous) < 4f)
            assertTrue("moved the wrong way at $position", now <= previous + EPS)
            previous = now
        }
    }

    @Test
    fun `far spines slide one spine per item at a steady speed`() {
        val pitch = STACKS_SPINE + STACKS_GAP
        listOf(3.1f, 3.37f, 3.5f, 3.9f).forEach { position ->
            val lefts = stacksLefts(position, 0, 12, ANCHOR)
            val start = stacksLefts(3f, 0, 12, ANCHOR)
            assertEquals(start[9] - (position - 3f) * pitch, lefts[9], EPS)
            assertEquals(start[0] - (position - 3f) * pitch, lefts[0], EPS)
        }
    }

    @Test
    fun `items never overlap`() {
        listOf(0f, 0.3f, 4.5f, 8.99f, 9f).forEach { position ->
            val lefts = stacksLefts(position, 0, 9, ANCHOR)
            for (index in 1 until lefts.size) assertTrue(lefts[index] > lefts[index - 1] + STACKS_SPINE - EPS)
        }
    }

    @Test
    fun `a range lagging behind the position still lines up`() {
        val full = stacksLefts(12.4f, 0, 30, ANCHOR)
        val behind = stacksLefts(12.4f, 0, 10, ANCHOR)
        val ahead = stacksLefts(12.4f, 14, 30, ANCHOR)
        for (index in 0..10) assertEquals(full[index], behind[index], EPS)
        for (index in 14..30) assertEquals(full[index], ahead[index - 14], EPS)
    }

    @Test
    fun `the window stays inside the list at both ends`() {
        assertEquals(0..21, stacksWindow(0f, 2000, 9, 19))
        assertEquals(1989..1999, stacksWindow(1999f, 2000, 9, 19))
        assertEquals(990..1021, stacksWindow(1000.5f, 2000, 9, 19))
    }

    @Test
    fun `two thousand items cost only the window`() {
        val window = stacksWindow(1500.25f, 2000, 9, 19)
        val lefts = stacksLefts(1500.25f, window.first, window.last, ANCHOR)
        assertEquals(window.count(), lefts.size)
        val middle = lefts[1500 - window.first] - STACKS_FOCUS_ROOM / 2 + stacksWidth(stacksPull(1500, 1500.25f)) / 2
        assertTrue(middle < ANCHOR)
    }

    @Test
    fun `steps stop at the ends`() {
        assertEquals(0, stacksStep(0, -1, 2000))
        assertEquals(1999, stacksStep(1999, 1, 2000))
        assertEquals(0, stacksStep(0, 1, 1))
        assertEquals(1, stacksStep(0, 1, 2))
        assertEquals(0, stacksStep(0, 1, 0))
    }

    @Test
    fun `neighbours lean away and level out with distance`() {
        assertEquals(0f, stacksLean(0f, 0f, 1f), EPS)
        assertTrue(stacksLean(1f, 0f, 0f) > 0f)
        assertTrue(stacksLean(-1f, 0f, 0f) < 0f)
        assertTrue(stacksLean(3f, 0f, 0f) < stacksLean(1f, 0f, 0f))
        assertEquals(0f, stacksLean(7f, 0f, 0f), EPS)
    }

    @Test
    fun `speed tilts the spines near the focus back but not the facing cover and is capped`() {
        assertEquals(-5f, stacksLean(0.5f, 100f, 0f), EPS)
        assertEquals(5f, stacksLean(-0.5f, -100f, 0f), EPS)
        assertEquals(0f, stacksLean(0f, 100f, 1f), EPS)
    }

    @Test
    fun `spines far from the focus ignore the scroll speed`() {
        assertEquals(stacksLean(STACKS_SPEED_LEAN_REACH + 1f, 0f, 0f), stacksLean(STACKS_SPEED_LEAN_REACH + 1f, 100f, 0f), EPS)
        assertEquals(0f, stacksLean(10f, 100f, 0f), EPS)
    }

    @Test
    fun `a fast sweep holds every cover in`() {
        assertEquals(1f, stacksPull(4, 4f, scale = 1f), EPS)
        assertEquals(0f, stacksPull(4, 4f, scale = 0f), EPS)
        assertEquals(0.25f, stacksPull(4, 4.5f, scale = 0.5f), EPS)
    }

    @Test
    fun `only a facing cover lifts and bobs`() {
        assertEquals(0f, stacksLift(0f, 1f, 450L), EPS)
        assertEquals(-STACKS_LIFT, stacksLift(1f, 0f, 450L), EPS)
        assertEquals(-STACKS_LIFT - STACKS_BOB, stacksLift(1f, 1f, 450L), EPS)
        assertEquals(-STACKS_LIFT, stacksLift(1f, 1f, 900L), EPS)
    }

    @Test
    fun `letter tabs sit on the first item of each group`() {
        val groups = listOf("A", "A", "B", "#", "#")
        assertEquals(listOf(true, false, true, true, false), groups.indices.map { stacksStartsGroup(it) { i -> groups[i] } })
    }

    @Test
    fun `moves glide for steps, ease or spin for letters and snap from far away`() {
        assertEquals(StacksMove.Glide, stacksMoveFor(3f, 9, StacksCause.Step))
        assertEquals(StacksMove.Jump, stacksMoveFor(3f, 9, StacksCause.Letter))
        assertEquals(StacksMove.Spin, stacksMoveFor(3f, 40, StacksCause.Letter))
        assertEquals(StacksMove.Glide, stacksMoveFor(3f, 4, StacksCause.Elsewhere))
        assertEquals(StacksMove.Snap, stacksMoveFor(3f, 40, StacksCause.Elsewhere))
    }

    @Test
    fun `the unit fits the height and caps the cover width`() {
        val tall = STACKS_COVER_HEIGHT + STACKS_CAPTION_GAP
        assertEquals(1f, stacksUnit(4000f, tall + 92f, 20f, 72f), EPS)
        assertEquals(1000f * STACKS_MAX_COVER_FRACTION / STACKS_COVER, stacksUnit(1000f, 5000f, 20f, 72f), EPS)
        assertEquals(0f, stacksUnit(1000f, 10f, 20f, 72f), EPS)
    }

    @Test
    fun `with no caption the covers take its gap`() {
        assertEquals(1f, stacksUnit(4000f, STACKS_COVER_HEIGHT + 40f, 20f, 20f, withCaption = false), EPS)
        assertTrue(stacksUnit(4000f, 400f, 20f, 20f, withCaption = false) > stacksUnit(4000f, 400f, 20f, 20f, withCaption = true))
    }

    @Test
    fun `the anchor keeps the cover inside the margin`() {
        assertEquals(302f, stacksAnchor(960f, 1f, 24f), EPS)
        assertEquals(24f + (STACKS_COVER + STACKS_FOCUS_ROOM) / 2, stacksAnchor(300f, 1f, 24f), EPS)
    }

    @Test
    fun `a theme's rest width and lean shape the shelf`() {
        val shape = stacksShape(restWidth = 0.15f, lean = 2.4f)
        assertEquals(0.15f * STACKS_COVER, shape.spine, EPS)
        assertEquals(shape.spine, stacksWidth(0f, shape), EPS)
        assertEquals(STACKS_COVER + STACKS_FOCUS_ROOM, stacksWidth(1f, shape), EPS)
        val lefts = stacksLefts(5f, 0, 9, ANCHOR, shape)
        assertEquals(lefts[7] + shape.spine + STACKS_GAP, lefts[8], EPS)
        assertEquals(0f, stacksLean(1f, 0f, 0f, degrees = 0f), EPS)
        assertEquals(1f, stacksShape(restWidth = 0f, lean = -3f).spine, EPS)
        assertEquals(0f, stacksShape(restWidth = 0f, lean = -3f).leanDegrees, EPS)
    }

    @Test
    fun `a spine is widened to the minimum, never past a cover`() {
        val shape = StacksShape(spine = 29.4f)
        assertEquals(shape, shape.withMinSpine(20f))
        assertEquals(39f, shape.withMinSpine(39f).spine, EPS)
        assertEquals(STACKS_COVER, shape.withMinSpine(500f).spine, EPS)
        assertEquals(2.4f, shape.withMinSpine(39f).leanDegrees, EPS)
    }

    @Test
    fun `on the Thor the games shelf keeps 22dp spines under 16dp tabs`() {
        val bare = thorGames(minSpineDp = 0f)
        assertEquals(0.696f, bare.unit / THOR_DENSITY, 0.001f)
        assertEquals(20.5f, bare.shape.spine * bare.unit / THOR_DENSITY, 0.1f)
        assertEquals(11 to 23, bare.before to bare.after)
        val fitted = thorGames(minSpineDp = STACKS_MIN_SPINE_DP)
        assertEquals(STACKS_MIN_SPINE_DP, fitted.shape.spine * fitted.unit / THOR_DENSITY, 0.01f)
        assertEquals(bare.unit, fitted.unit, EPS)
        assertEquals(194.8f, STACKS_COVER_HEIGHT * fitted.unit / THOR_DENSITY, 0.5f)
        assertEquals(136.3f, STACKS_COVER * fitted.unit / THOR_DENSITY, 0.5f)
        assertEquals(10 to 22, fitted.before to fitted.after)
    }

    @Test
    fun `tabs off gives their height back to the covers`() {
        val withTabs = thorFit(860f * GAMES_BOX, STACKS_MIN_SPINE_DP, letterTabs = true)
        val without = thorFit(860f * GAMES_BOX, STACKS_MIN_SPINE_DP, letterTabs = false)
        val grown = (without.unit - withTabs.unit) * STACKS_COVER_HEIGHT / THOR_DENSITY
        assertEquals(stacksTabRoomDp(letterTabs = true) * STACKS_COVER_HEIGHT / tall(), grown, 0.1f)
        assertEquals(0f, stacksTabRoomDp(letterTabs = false), EPS)
        assertEquals(STACKS_TAB_HEIGHT_DP + STACKS_TAB_GAP_DP, stacksTabRoomDp(letterTabs = true), EPS)
    }

    @Test
    fun `the reserve under the covers fits the caption, never the letter`() {
        assertEquals(STACKS_NO_CAPTION_DP, stacksReserveDp(showsCaption = false), EPS)
        assertEquals(SHELF_TWO_LINE_CAPTION, stacksReserveDp(showsCaption = true), EPS)
    }

    @Test
    fun `on the Thor the systems shelf has no tabs and keeps 22dp spines`() {
        val bare = thorFit(805f * SYSTEMS_BOX, minSpineDp = 0f, letterTabs = false)
        assertEquals(0.567f, bare.unit / THOR_DENSITY, 0.001f)
        assertEquals(13 to 28, bare.before to bare.after)
        val fitted = thorFit(805f * SYSTEMS_BOX, minSpineDp = STACKS_MIN_SPINE_DP, letterTabs = false)
        assertEquals(158.7f, STACKS_COVER_HEIGHT * fitted.unit / THOR_DENSITY, 0.5f)
        assertEquals(111.1f, STACKS_COVER * fitted.unit / THOR_DENSITY, 0.5f)
        assertEquals(10 to 22, fitted.before to fitted.after)
    }

    @Test
    fun `the focused cover's border stays inside the room kept under it`() {
        listOf(136.3f to 194.8f, 111.1f to 158.7f).forEach { (width, height) ->
            assertTrue(jarnFocusBorderReach(width, height).bottom <= STACKS_NO_CAPTION_DP)
        }
    }

    @Test
    fun `a box too short for a cover fits nothing`() {
        val fit = stacksFit(800f, 10f, 20f, 20f, 24f, 22f, StacksShape())
        assertEquals(0f, fit.unit, EPS)
        assertEquals(0 to 0, fit.before to fit.after)
    }

    private fun tall() = STACKS_COVER_HEIGHT

    /** The Stacks games box on the Thor's game list: 860px tall at 369 dpi, the box GAMES_BOX of it. */
    private fun thorGames(minSpineDp: Float) = thorFit(860f * GAMES_BOX, minSpineDp, letterTabs = true)

    /** A Stacks template box [heightPx] tall on the Thor's 1920px wide screen, 94% of its width. */
    private fun thorFit(heightPx: Float, minSpineDp: Float, letterTabs: Boolean) = stacksFit(
        width = 1920f * 0.94f,
        height = heightPx,
        top = 20f * THOR_DENSITY,
        reserve = stacksReserveDp(showsCaption = false) * THOR_DENSITY,
        margin = 24f * THOR_DENSITY,
        minSpine = minSpineDp * THOR_DENSITY,
        shape = stacksShape(restWidth = 0.15f, lean = 2.4f),
        tab = stacksTabRoomDp(letterTabs) * THOR_DENSITY,
    )

    @Test
    fun `the cover pool wants the focus, the glide's pair and the focus's neighbours`() {
        assertEquals(listOf(100, 101, 99), stacksCoverWants(center = 100, base = 100, count = 2000, rapid = false, held = 100))
        assertEquals(listOf(101, 100, 102), stacksCoverWants(center = 101, base = 100, count = 2000, rapid = false, held = 100))
        assertEquals(listOf(0, 1), stacksCoverWants(center = 0, base = 0, count = 2000, rapid = false, held = 0))
        assertEquals(listOf(0), stacksCoverWants(center = 0, base = 0, count = 1, rapid = false, held = 0))
        assertEquals(listOf(40), stacksCoverWants(center = 57, base = 55, count = 2000, rapid = true, held = 40))
    }

    @Test
    fun `a step keeps every slot's game but the one that left reach`() {
        val rest = stacksAssignSlots(intArrayOf(-1, -1, -1), listOf(100, 101, 99), 2000)
        assertEquals(listOf(100, 101, 99), rest.toList())
        val right = stacksAssignSlots(rest, listOf(101, 100, 102), 2000)
        assertEquals(listOf(100, 101, 102), right.toList())
        val back = stacksAssignSlots(right, listOf(100, 101, 99), 2000)
        assertEquals(listOf(100, 101, 99), back.toList())
    }

    @Test
    fun `a fast sweep keeps the pool as it is and a shorter list drops what fell off`() {
        val rest = intArrayOf(100, 101, 99)
        assertEquals(rest.toList(), stacksAssignSlots(rest, listOf(100), 2000).toList())
        assertEquals(listOf(5, -1, -1), stacksAssignSlots(rest, listOf(5), 50).toList())
    }

    @Test
    fun `spine hues are steady and on the wheel`() {
        assertEquals(stacksSpineHue("snes/mario.sfc"), stacksSpineHue("snes/mario.sfc"), 0f)
        listOf("", "a", "zzzz", "snes/mario.sfc").forEach { assertTrue(stacksSpineHue(it) in 0f..359f) }
        assertEquals(10f, stacksBandHue(220f), EPS)
    }
}
