package jr.brian.jarnfe.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private const val EPS = 0.01f
private const val ANCHOR = 302f

class LibraryStacksCaseSizeTest {
    private fun dpOf(units: Float) = units * JARN_CASE_SLOT_HEIGHT_DP / STACKS_COVER_HEIGHT

    @Test
    fun `cases map to the spec's spine widths`() {
        assertEquals(22.44f, jarnCaseSpineDp(jarnCaseSize("psx")), EPS)
        assertEquals(26.4f, jarnCaseSpineDp(jarnCaseSize("ps2")), EPS)
        assertEquals(36.3f, jarnCaseSpineDp(jarnCaseSize("gba")), EPS)
        assertEquals(46.2f, jarnCaseSpineDp(jarnCaseSize("snes")), EPS)
        assertEquals(48f, jarnCaseSpineDp(jarnCaseSize("neogeo")), EPS)
        assertEquals(22f, jarnCaseSpineDp(jarnCaseSize("switch")), EPS)
    }

    @Test
    fun `heights scale from a DVD filling the slot and stay between 96 and 195dp`() {
        assertEquals(195f, jarnCaseHeightDp(jarnCaseSize("ps2")), EPS)
        assertEquals(128.3f, jarnCaseHeightDp(jarnCaseSize("psx")), 0.1f)
        assertEquals(97.5f, jarnCaseHeightDp(jarnCaseSize("pokemini")), 0.1f)
        assertEquals(195f, jarnCaseHeightDp(jarnCaseSize("3do")), EPS)
        assertEquals(195f, jarnCaseHeightDp(jarnCaseSize("segacd")), EPS)
        assertEquals(195f, jarnCaseHeightDp(jarnCaseSize("unknownbox")), EPS)
    }

    @Test
    fun `a focused cover takes its case's shape, capped at 1_4 slots wide`() {
        assertEquals(138.6f, jarnCaseCoverDp(jarnCaseSize("ps2")), 0.1f)
        val snes = jarnCaseSize("snes")
        assertEquals(jarnCaseHeightDp(snes) * 178f / 127f, jarnCaseCoverDp(snes), 0.1f)
        assertTrue(jarnCaseCoverDp(snes) > jarnCaseHeightDp(snes))
        assertTrue(jarnCaseCoverDp(jarnCaseSize("neogeo")) <= 1.4f * 136f + EPS)
    }

    @Test
    fun `a DVD case is the slot in design units`() {
        val dvd = jarnCaseItemSize(jarnCaseSize("ps2"))
        assertEquals(STACKS_COVER_HEIGHT, dvd.height, EPS)
        assertEquals(26.4f, dpOf(dvd.spine), EPS)
    }

    @Test
    fun `the band is 40dp on a full spine, shorter on small ones but never under 28, and taller on Switch 2`() {
        assertEquals(40f, jarnCaseBandDp(STACKS_COVER_HEIGHT), EPS)
        assertEquals(28f, jarnCaseBandDp(STACKS_COVER_HEIGHT / 2), EPS)
        assertEquals(64f, jarnCaseBandDp(STACKS_COVER_HEIGHT, bandScale = 1.6f), EPS)
    }

    private val mixed = listOf("ps2", "psx", "snes", "gba", "neogeo", "switch", "ps2", "psx", "n64", "3do").map { jarnCaseItemSize(jarnCaseSize(it)) }
    private fun sizeAt(index: Int) = mixed[Math.floorMod(index, mixed.size)]

    @Test
    fun `on a mixed shelf the focused case sits on the anchor at every rest`() {
        for (index in 0 until 10) {
            val lefts = stacksLefts(index.toFloat(), 0, 9, ANCHOR) { sizeAt(it) }
            val slot = lefts[index] - STACKS_FOCUS_ROOM / 2
            assertEquals(ANCHOR, slot + stacksSlotWidth(1f, sizeAt(index)) / 2, EPS)
        }
    }

    @Test
    fun `slots on a mixed shelf never overlap or open gaps while it glides`() {
        var position = 0f
        while (position <= 9f) {
            val lefts = stacksLefts(position, 0, 9, ANCHOR) { sizeAt(it) }
            for (index in 1 until 10) {
                val prevSlot = lefts[index - 1] - STACKS_FOCUS_ROOM / 2 * stacksOpen(index - 1, position)
                val slot = lefts[index] - STACKS_FOCUS_ROOM / 2 * stacksOpen(index, position)
                val expected = prevSlot + stacksSlotWidth(stacksOpen(index - 1, position), sizeAt(index - 1)) + STACKS_GAP
                assertEquals("at $position item $index", expected, slot, 0.05f)
            }
            position += 0.05f
        }
    }

    @Test
    fun `a mixed shelf glides without jumps across each rest`() {
        for (index in 1 until 9) {
            val before = stacksLefts(index - 0.0005f, 0, 9, ANCHOR) { sizeAt(it) }
            val after = stacksLefts(index + 0.0005f, 0, 9, ANCHOR) { sizeAt(it) }
            before.indices.forEach { assertTrue("item $it at $index", abs(before[it] - after[it]) < 1f) }
        }
    }

    @Test
    fun `cases far from the focus slide at a steady speed`() {
        val start = stacksLefts(3f, 0, 9, ANCHOR) { sizeAt(it) }
        val end = stacksLefts(4f, 0, 9, ANCHOR) { sizeAt(it) }
        listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
            val now = stacksLefts(3f + fraction, 0, 9, ANCHOR) { sizeAt(it) }
            assertEquals(start[8] + (end[8] - start[8]) * fraction, now[8], EPS)
            assertEquals(start[0] + (end[0] - start[0]) * fraction, now[0], EPS)
        }
    }

    @Test
    fun `a fast sweep holds every slot shut, so the shelf is all spines`() {
        val lefts = stacksLefts(4f, 0, 9, ANCHOR, openScale = 0f) { sizeAt(it) }
        for (index in 1 until 10) assertEquals(lefts[index - 1] + sizeAt(index - 1).spine + STACKS_GAP, lefts[index], EPS)
    }

    @Test
    fun `a uniform shelf lays out as before`() {
        val shape = StacksShape()
        val sized = stacksLefts(4.3f, 0, 20, ANCHOR) { shape.uniformSize() }
        val plain = stacksLefts(4.3f, 0, 20, ANCHOR, shape)
        sized.indices.forEach { assertEquals(plain[it], sized[it], EPS) }
    }
}
