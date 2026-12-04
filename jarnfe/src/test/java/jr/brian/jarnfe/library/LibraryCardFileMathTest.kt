package jr.brian.jarnfe.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCardFileMathTest {

    @Test
    fun `an empty list shows nothing and fills no pool slot`() {
        assertTrue(cardFileVisibleRange(0f, 0).isEmpty())
        (0 until CARD_FILE_POOL).forEach { assertNull(cardFilePoolIndex(it, 0f, 0)) }
        assertEquals(0, cardFileStep(0, 1, 0))
        assertEquals(0f, cardFileProgress(0f, 0))
        assertEquals(0, cardFileShownNumber(0f, 0))
    }

    @Test
    fun `one card shows alone and stays put`() {
        assertEquals(0..0, cardFileVisibleRange(0f, 1))
        assertEquals(0, cardFilePoolIndex(0, 0f, 1))
        assertEquals(0, cardFileStep(0, 1, 1))
        assertEquals(0, cardFileStep(0, -1, 1))
        assertEquals(1f, cardFileProgress(0f, 1))
    }

    @Test
    fun `two cards step between each other and stop at the ends`() {
        assertEquals(0..1, cardFileVisibleRange(0f, 2))
        assertEquals(1, cardFileStep(0, 1, 2))
        assertEquals(1, cardFileStep(1, 1, 2))
        assertEquals(0, cardFileStep(1, -1, 2))
        assertTrue(cardFileLeavesUp(0, -1))
        assertFalse(cardFileLeavesUp(1, -1))
        assertFalse(cardFileLeavesUp(0, 1))
    }

    @Test
    fun `the visible range keeps the passing card and the ones fading in`() {
        assertEquals(0..9, cardFileVisibleRange(0f, 2048))
        assertEquals(98..109, cardFileVisibleRange(100f, 2048))
        assertEquals(2045..2047, cardFileVisibleRange(2047f, 2048))
        assertEquals(2038..2047, cardFileVisibleRange(2040f, 2048))
    }

    @Test
    fun `every visible card has its own pool slot, on a 2,048 game list`() {
        var position = 0f
        while (position <= 2047f) {
            val range = cardFileVisibleRange(position, 2048)
            assertTrue(range.count() <= CARD_FILE_POOL)
            val shown = (0 until CARD_FILE_POOL).mapNotNull { cardFilePoolIndex(it, position, 2048) }
            assertEquals(range.toList(), shown.sorted())
            position += 0.37f
        }
    }

    @Test
    fun `a card keeps its pool slot as the drum turns`() {
        val before = (0 until CARD_FILE_POOL).first { cardFilePoolIndex(it, 500f, 2048) == 503 }
        val after = (0 until CARD_FILE_POOL).first { cardFilePoolIndex(it, 501.4f, 2048) == 503 }
        assertEquals(before, after)
    }

    @Test
    fun `the front card is flat, full and ringed`() {
        val front = cardFileSlot(0f, reduced = false)
        assertEquals(0f, front.lift, 0.0001f)
        assertEquals(0f, front.rotationX, 0.0001f)
        assertEquals(1f, front.alpha)
        assertEquals(0f, front.dim)
        assertEquals(1f, front.ring)
        assertFalse(front.pivotBottom)
    }

    @Test
    fun `cards behind rise one strip each, unscaled, tilt and dim, and the last fades`() {
        val one = cardFileSlot(1f, reduced = false)
        val three = cardFileSlot(3f, reduced = false)
        assertEquals(-CARD_FILE_STRIP, one.lift, 0.0001f)
        assertEquals(-3 * CARD_FILE_STRIP, three.lift, 0.0001f)
        assertEquals(0f, three.depth)
        assertEquals(1f, cardFileDepthScale(three.depth, 216f), 0.0001f)
        assertEquals(7f, one.rotationX, 0.0001f)
        assertEquals(7f, three.rotationX, 0.0001f)
        assertTrue(three.dim > one.dim)
        assertEquals(0f, one.ring)
        assertEquals(1f, cardFileSlot(CARD_FILE_BEHIND - 1f, reduced = false).alpha)
        assertEquals(0.5f, cardFileSlot(CARD_FILE_BEHIND - 0.5f, reduced = false).alpha, 0.0001f)
        assertEquals(0f, cardFileSlot(CARD_FILE_BEHIND.toFloat(), reduced = false).alpha)
        assertEquals(0.6f, cardFileSlot(20f, reduced = false).dim, 0.0001f)
    }

    @Test
    fun `a passed card flips forward around its bottom edge and fades out`() {
        val passed = cardFileSlot(-1f, reduced = false)
        assertTrue(passed.pivotBottom)
        assertEquals(-75f, passed.rotationX, 0.0001f)
        assertEquals(196f * 120f / 196f, cardFileSlot(-1f, reduced = false, cardHeight = 196f).lift, 0.001f)
        assertTrue(cardFileDepthScale(passed.depth, 216f) > 1f)
        assertEquals(0f, passed.alpha, 0.0001f)
        assertEquals(1f, cardFileSlot(-0.1f, reduced = false).alpha, 0.0001f)
    }

    @Test
    fun `reduced motion only stacks whole strips and drops a passed card`() {
        val behind = cardFileSlot(1.4f, reduced = true)
        assertEquals(-CARD_FILE_STRIP, behind.lift, 0.0001f)
        assertEquals(0f, behind.rotationX)
        assertEquals(0f, behind.depth)
        assertEquals(1f, cardFileSlot(-0.4f, reduced = true).alpha)
        assertEquals(0f, cardFileSlot(-0.6f, reduced = true).alpha)
        assertEquals(0f, cardFileSlot(-0.6f, reduced = true).rotationX)
    }

    @Test
    fun `idle bobs only the front card and sways only the ones behind`() {
        val still = cardFileSlot(0f, reduced = false)
        val bobbing = cardFileSlot(0f, reduced = false, idle = 1f, nowMs = CARD_FILE_IDLE_BOB_PERIOD_MS / 4)
        assertEquals(still.lift - 2.5f, bobbing.lift, 0.0001f)
        assertEquals(still.rotationX, bobbing.rotationX, 0.0001f)
        val behind = cardFileSlot(2f, reduced = false, idle = 1f, nowMs = 1000f, index = 3)
        assertEquals(cardFileSlot(2f, reduced = false).lift, behind.lift, 0.0001f)
        assertTrue(behind.rotationX != 7f)
    }

    @Test
    fun `camera distance follows the card's height`() {
        assertEquals(900f / 196f * 196f / 72f, cardFileCameraDistance(196f), 0.001f)
        assertEquals(1f, cardFileCameraDistance(0f), 0.0001f)
    }

    @Test
    fun `short letter moves jump and long ones spin`() {
        assertFalse(cardFileSpins(CARD_FILE_SPIN_FROM))
        assertFalse(cardFileSpins(-CARD_FILE_SPIN_FROM))
        assertTrue(cardFileSpins(CARD_FILE_SPIN_FROM + 1))
        assertTrue(cardFileSpins(-150))
    }

    @Test
    fun `a spin longer than the cap starts the cap short of its target`() {
        assertEquals(0, cardFileJumpStart(0, 40))
        assertEquals(0, cardFileJumpStart(0, CARD_FILE_SPIN_MAX_STEPS))
        assertEquals(2047 - CARD_FILE_SPIN_MAX_STEPS, cardFileJumpStart(0, 2047))
        assertEquals(CARD_FILE_SPIN_MAX_STEPS, cardFileJumpStart(2047, 0))
        assertEquals(500, cardFileJumpStart(500, 500))
    }

    @Test
    fun `letter tabs step across four columns, A first`() {
        assertEquals(0, cardFileTabColumn("A"))
        assertEquals(1, cardFileTabColumn("B"))
        assertEquals(0, cardFileTabColumn("E"))
        assertEquals(3, cardFileTabColumn("#"))
        assertEquals(196f, cardFileTabX("A", 420f), 0.001f)
        assertEquals(248f, cardFileTabX("B", 420f), 0.001f)
        assertEquals(46f, cardFileTabWidth(420f), 0.001f)
        assertEquals(32f, cardFileTabWidth(200f), 0.001f)
        assertEquals(196f - 16f - 8f, cardFileStripTitleWidth(420f), 0.001f)
    }

    @Test
    fun `the rail lists # then A to Z`() {
        assertEquals(27, CardFileRailLetters.size)
        assertEquals(0, cardFileRailIndex("#"))
        assertEquals(1, cardFileRailIndex("A"))
        assertEquals(26, cardFileRailIndex("Z"))
        assertEquals(0, cardFileRailIndex("?"))
    }

    @Test
    fun `letters mark group starts and count each letter`() {
        val letters = CardFileLetters(listOf("#", "A", "A", "B", "B", "B", "Z"))
        assertTrue(letters.startsGroup(0))
        assertTrue(letters.startsGroup(1))
        assertFalse(letters.startsGroup(2))
        assertTrue(letters.startsGroup(3))
        assertFalse(letters.startsGroup(5))
        assertTrue(letters.startsGroup(6))
        assertFalse(letters.startsGroup(7))
        assertEquals(3, letters.counts["B"])
        assertTrue(letters.has("Z"))
        assertFalse(letters.has("Q"))
    }

    @Test
    fun `a 2,048 game letter jump lands on each letter start and spins between far ones`() {
        val titles = (0 until 2048).map { "${'A' + it * 26 / 2048}game$it" }
        val letters = CardFileLetters(titles.map { letterJumpGroup(it) })
        var at = 0
        var jumps = 0
        while (true) {
            val next = letterJumpTarget(titles.size, at, forward = true) { letters.groups[it] } ?: break
            assertTrue(letters.startsGroup(next))
            assertTrue(cardFileSpins(next - at))
            assertTrue(next - cardFileJumpStart(at, next) <= CARD_FILE_SPIN_MAX_STEPS)
            at = next
            jumps++
        }
        assertEquals(25, jumps)
        assertEquals("Z", letters.groups[at])
    }

    @Test
    fun `progress and card number follow the drum`() {
        assertEquals(1, cardFileShownNumber(0.4f, 2048))
        assertEquals(2, cardFileShownNumber(0.6f, 2048))
        assertEquals(2048, cardFileShownNumber(4000f, 2048))
        assertEquals(1f, cardFileProgress(2047f, 2048), 0.0001f)
        assertEquals(0.5f, cardFileProgress(0f, 2), 0.0001f)
    }

    @Test
    fun `Thor games box fits the width first with two strips`() {
        val layout = cardFileLayout(thorWidth, 0.84f * thorStage)
        assertEquals(460f, layout.cardWidth, 0.001f)
        assertEquals(460f * 0.47f, layout.cardHeight, 0.001f)
        assertEquals(2, layout.strips)
        assertEquals(CARD_FILE_TAB_HEIGHT + 2 * CARD_FILE_STRIP, layout.cardTop, 0.001f)
        assertTrue(layout.drumHeight <= 0.84f * thorStage)
        assertEquals(460f + 32f, layout.sideLeft, 0.001f)
        assertEquals(CARD_FILE_TAB_HEIGHT, layout.sideTop, 0.001f)
    }

    @Test
    fun `Thor systems box shortens the card to keep two strips`() {
        val height = (0.90f - (LIBRARY_HEADER_BAND + 0.01f)) * thorStage
        val layout = cardFileLayout(thorWidth, height)
        assertEquals(460f, layout.cardWidth, 0.001f)
        assertEquals(height - CARD_FILE_TAB_HEIGHT - 2 * CARD_FILE_STRIP, layout.cardHeight, 0.001f)
        assertEquals(2, layout.strips)
        assertEquals(height, layout.drumHeight, 0.001f)
    }

    @Test
    fun `a short box stops shrinking the card at 120dp`() {
        val layout = cardFileLayout(500f, 170f)
        assertEquals(120f, layout.cardHeight, 0.001f)
        assertEquals(2, layout.strips)
    }

    @Test
    fun `a wide box caps the card at 460dp and the theme bounds the strips`() {
        val layout = cardFileLayout(1200f, 600f)
        assertEquals(460f, layout.cardWidth, 0.001f)
        assertEquals(6, layout.strips)
        assertEquals(7, layout.behind)
        assertEquals(3, cardFileLayout(1200f, 600f, behindMax = 3).strips)
        val narrow = cardFileLayout(300f, 600f)
        assertEquals(276f, narrow.cardWidth, 0.001f)
        assertTrue(cardFileNarrow(narrow.cardWidth))
        assertFalse(cardFileNarrow(460f))
    }

    @Test
    fun `the side panel fills the room beside the drum, the rail at the box's edge`() {
        val layout = cardFileLayout(900f, 400f)
        val side = cardFileSide(900f, layout, rail = true)
        val rail = side.rail!!
        assertEquals(900f - 28f, rail.left, 0.001f)
        assertEquals(layout.drumHeight - layout.sideTop, rail.height, 0.001f)
        val panel = side.panel!!
        assertEquals(layout.sideLeft, panel.left, 0.001f)
        assertEquals(rail.left - 16f - layout.sideLeft, panel.width, 0.001f)
        assertNull(cardFileSide(900f, layout, rail = false).rail)
        assertEquals(900f - layout.sideLeft, cardFileSide(900f, layout, rail = false).panel!!.width, 0.001f)
        val tight = cardFileSide(thorWidth, cardFileLayout(thorWidth, 300f), rail = true)
        assertNull(tight.rail)
        assertEquals(thorWidth - 492f, tight.panel!!.width, 0.001f)
        val none = cardFileSide(400f, cardFileLayout(400f, 300f), rail = true)
        assertNull(none.panel)
        assertNull(none.rail)
    }

    @Test
    fun `the Thor's 0_80 card file box keeps the panel and its rail, and under 150dp only the rail goes`() {
        val box = 0.80f * 1920f / (369f / 160f)
        val side = cardFileSide(box, cardFileLayout(box, 0.84f * thorStage), rail = true)
        assertEquals(box - 492f, side.panel!!.width + 16f + 28f, 0.001f)
        assertTrue(box - 492f >= 150f)
        assertEquals(box - 28f, side.rail!!.left, 0.001f)
        val under = cardFileSide(492f + 140f, cardFileLayout(492f + 140f, 300f), rail = true)
        assertNull(under.rail)
        assertEquals(140f, under.panel!!.width, 0.001f)
    }

    @Test
    fun `a theme's behind count is kept to what the pool can show`() {
        assertEquals(1, cardFileBehind(0))
        assertEquals(3, cardFileBehind(3))
        assertEquals(CARD_FILE_MAX_BEHIND, cardFileBehind(40))
        assertEquals(98..105, cardFileVisibleRange(100f, 2048, behind = 3))
        assertEquals(0f, cardFileSlot(3f, reduced = false, behind = 3).alpha)
        val far = cardFileVisibleRange(100f, 2048, behind = 40)
        assertTrue(far.count() <= CARD_FILE_POOL)
        val shown = (0 until CARD_FILE_POOL).mapNotNull { cardFilePoolIndex(it, 100f, 2048, behind = 40) }
        assertEquals(far.toList(), shown.sorted())
    }

    @Test
    fun `tall art keeps the cover slot and wide art gets a wide one`() {
        val cover = cardFileArtSlot(null, 460f, 180f)
        assertEquals(160f, cover.height, 0.001f)
        assertEquals(160f * 104f / 140f, cover.width, 0.001f)
        assertEquals(32f + cover.width, cover.textLeft, 0.001f)
        assertEquals(cover, cardFileArtSlot(0.70f, 460f, 180f))
        assertEquals(cover, cardFileArtSlot(1f, 460f, 180f))
        val system = cardFileArtSlot(1.6f, 460f, 180f)
        assertEquals(256f, system.width, 0.001f)
        assertEquals(160f, system.height, 0.001f)
        assertEquals(288f, system.textLeft, 0.001f)
        val banner = cardFileArtSlot(4f, 460f, 180f)
        assertEquals(460f - 48f - 120f, banner.width, 0.001f)
        assertEquals(banner.width / 4f, banner.height, 0.001f)
        assertEquals(460f - 16f - 120f, banner.textLeft, 0.001f)
    }

    @Test
    fun `a game card shows its rating only when the game has one`() {
        fun game(rating: String?) = JarnLibraryGame("g", "s", "Game", metadata = JarnGameMetadata(rating = rating))
        assertEquals(0.8f, gameCardRating(game("0.8"))!!, 0.0001f)
        assertEquals(0.8f, gameCardRating(game("4"))!!, 0.0001f)
        assertNull(gameCardRating(game(null)))
        assertNull(gameCardRating(game("0")))
    }

    @Test
    fun `a system's last played game is its newest one on the Recent list`() {
        fun game(id: String, system: String) = JarnLibraryGame(id, system, id)
        val state = JarnLibraryState(recent = JarnLibraryFeed(listOf(game("a", "snes"), game("b", "n64"), game("c", "snes"))))
        assertEquals("a", state.lastPlayedIn("snes")?.id)
        assertEquals("b", state.lastPlayedIn("n64")?.id)
        assertNull(state.lastPlayedIn("gba"))
    }

    @Test
    fun `the systems panel has no rail and runs to the box's edge`() {
        val box = 0.94f * 1920f / (369f / 160f)
        val layout = cardFileLayout(box, 241f)
        val side = cardFileSide(box, layout, rail = false)
        assertNull(side.rail)
        assertEquals(box - layout.sideLeft, side.panel!!.width, 0.01f)
        assertTrue("panel ${side.panel!!.width}dp", side.panel!!.width > 280f)
    }

    private val thorStage = 805f / (369f / 160f)
    private val thorWidth = 0.62f * 1920f / (369f / 160f)
}
