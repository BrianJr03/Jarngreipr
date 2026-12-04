package jr.brian.jarnfe.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCardFileDrawerTest {
    /** "#" and A to Z, six to a row: row 0 is # A B C D E, row 1 F to K, ... row 4 is X Y Z. */
    private fun at(letter: String) = CardFileRailLetters.indexOf(letter)

    private fun presentOnly(vararg letters: String): (Int) -> Boolean {
        val set = letters.map(::at).toSet()
        return { it in set }
    }

    private val all: (Int) -> Boolean = { true }

    private fun move(from: String, key: CardFileDrawerKey, present: (Int) -> Boolean = all) =
        cardFileDrawerMove(at(from), key, present)

    private fun letter(name: String) = CardFileDrawerMove.Letter(at(name))

    @Test
    fun `left and right step along the row and stop at its end`() {
        assertEquals(letter("B"), move("C", CardFileDrawerKey.Left))
        assertEquals(letter("D"), move("C", CardFileDrawerKey.Right))
        assertEquals(CardFileDrawerMove.Stay, move("E", CardFileDrawerKey.Right))
        assertEquals(CardFileDrawerMove.Stay, move("Z", CardFileDrawerKey.Right))
    }

    @Test
    fun `left from the first column goes to Play`() {
        assertEquals(CardFileDrawerMove.ToPlay, move("#", CardFileDrawerKey.Left))
        assertEquals(CardFileDrawerMove.ToPlay, move("F", CardFileDrawerKey.Left))
        assertEquals(CardFileDrawerMove.ToPlay, move("C", CardFileDrawerKey.Left, presentOnly("C", "D")))
    }

    @Test
    fun `left and right skip letters with no games`() {
        val present = presentOnly("A", "D", "E")
        assertEquals(letter("A"), move("D", CardFileDrawerKey.Left, present))
        assertEquals(letter("D"), move("A", CardFileDrawerKey.Right, present))
    }

    @Test
    fun `up and down keep the column and stop at the top and bottom`() {
        assertEquals(letter("I"), move("C", CardFileDrawerKey.Down))
        assertEquals(letter("C"), move("I", CardFileDrawerKey.Up))
        assertEquals(CardFileDrawerMove.Stay, move("C", CardFileDrawerKey.Up))
        assertEquals(CardFileDrawerMove.Stay, move("Y", CardFileDrawerKey.Down))
    }

    @Test
    fun `down onto the short last row lands on its nearest letter`() {
        assertEquals(letter("Z"), move("W", CardFileDrawerKey.Down))
        assertEquals(letter("Y"), move("S", CardFileDrawerKey.Down))
    }

    @Test
    fun `up and down skip to the nearest letter with games, and past empty rows`() {
        assertEquals(letter("K"), move("D", CardFileDrawerKey.Down, presentOnly("D", "F", "K")))
        assertEquals(letter("R"), move("D", CardFileDrawerKey.Down, presentOnly("D", "R")))
        assertEquals(CardFileDrawerMove.Stay, move("D", CardFileDrawerKey.Down, presentOnly("D")))
        assertEquals(letter("I"), move("O", CardFileDrawerKey.Up, presentOnly("H", "I", "O")))
    }

    @Test
    fun `the grid is entered at the current letter, or the nearest one with games`() {
        assertEquals(at("M"), cardFileDrawerEntry("M", all))
        assertEquals(at("N"), cardFileDrawerEntry("M", presentOnly("A", "N", "Z")))
        assertEquals(at("A"), cardFileDrawerEntry("B", presentOnly("A", "C")))
        assertNull(cardFileDrawerEntry("M", present = { false }))
    }

    @Test
    fun `a letter jump lands on the letter's first game`() {
        val letters = CardFileLetters(listOf("#", "A", "A", "C", "C", "C", "Z"))
        assertEquals(1, cardFileLetterStart(letters, "A"))
        assertEquals(3, cardFileLetterStart(letters, "C"))
        assertEquals(6, cardFileLetterStart(letters, "Z"))
        assertNull(cardFileLetterStart(letters, "B"))
    }

    @Test
    fun `the rail hides while the Drawer shows, and never shows for a list without letter jumps`() {
        assertTrue(cardFileRailVisible(letterJump = true, drawerShown = false))
        assertFalse(cardFileRailVisible(letterJump = true, drawerShown = true))
        assertFalse(cardFileRailVisible(letterJump = false, drawerShown = false))
    }

    @Test
    fun `the Drawer asks the drum for letters in order`() {
        CardFileDrawerLink.jumpTo("M")
        val first = CardFileDrawerLink.request!!
        CardFileDrawerLink.jumpTo("M")
        val second = CardFileDrawerLink.request!!
        assertEquals("M", second.letter)
        assertTrue(second.id > first.id)
    }

    @Test
    fun `the Drawer reads the drum's current letter`() {
        val view = CardFileDrawerView(CardFileLetters(listOf("A", "B", "B")), index = 2, count = 3)
        assertEquals("B", view.letter)
    }
}
