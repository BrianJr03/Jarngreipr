package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Drawer's focus order on the Deck (companion spec, section 5): Right from Play enters the grid
 * at the drum's letter, the D-pad skips letters with no games, and Left from the first column with
 * games comes back to Play.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryCardFileDrawerFocusTest {
    @get:Rule
    val rule = createComposeRule()

    /** Games under A, M, N and S, with the drum on the first M game. */
    private val groups = listOf("A", "M", "M", "N", "S", "S")
    private val game = JarnLibraryGame("m1", "snes", "Mega Game")

    private companion object {
        /** The Thor's Deck body: its 1240 by 1080 px screen less the tab strip and hint bar, at 369 dpi. */
        val DECK_WIDTH = 538.dp
        val DECK_HEIGHT = 468.dp
    }

    @After
    fun clear() = CardFileDrawerLink.publish(null)

    @Composable
    private fun drawer() {
        JarnTheme {
            ProvideJarnInput(JarnInputRouter(), JarnScreen.Deck) {
                Box(Modifier.size(620.dp, 480.dp)) { LibraryCardFileDrawer(LibrarySelection.Game(game)) }
            }
        }
    }

    private fun cell(letter: String) =
        rule.onNodeWithContentDescription(
            "${groups.count { it == letter }} ${if (groups.count { it == letter } == 1) "game" else "games"} under $letter",
        )

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `play enters the grid at the drum's letter and the grid comes back to play`() {
        CardFileDrawerLink.publish(CardFileDrawerView(CardFileLetters(groups), index = 1, count = groups.size))
        rule.setContent {
            drawer()
        }
        val play = rule.onNodeWithText("Play")
        play.requestFocus()
        play.performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        cell("M").assertIsFocused()
        cell("M").performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        cell("N").assertIsFocused()
        cell("N").performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        cell("S").assertIsFocused()
        cell("S").performKeyInput { pressKey(Key.DirectionUp) }
        rule.waitForIdle()
        cell("M").assertIsFocused()
        cell("M").performKeyInput { pressKey(Key.DirectionLeft) }
        rule.waitForIdle()
        play.assertIsFocused()
    }

    @Test
    fun `the card back fits the Deck with room for Favourite under Play`() {
        CardFileDrawerLink.publish(CardFileDrawerView(CardFileLetters(groups), index = 1, count = groups.size))
        val rich = JarnLibraryGame(
            "m1",
            "snes",
            "A Very Long Game Title That Has To Ellipsize Somewhere",
            metadata = JarnGameMetadata(genre = "Racing, Driving", releaseDate = "2011", players = "1-4", rating = "0.6"),
        )
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Deck) {
                    Box(Modifier.size(DECK_WIDTH, DECK_HEIGHT)) { LibraryCardFileDrawer(LibrarySelection.Game(rich)) }
                }
            }
        }
        val play = rule.onNodeWithText("Play").getUnclippedBoundsInRoot()
        val favouriteBottom = play.bottom + 8.dp + 48.dp
        assertTrue("Play ends at ${play.bottom}, Favourite at $favouriteBottom, of $DECK_HEIGHT", favouriteBottom <= DECK_HEIGHT - 12.dp)
    }

    @Test
    fun `the Deck comes back to the letter it was left on while the game is the same, else to Play`() {
        val spot = CardFileDrawerSpot(cell = 13, gameId = "m1")
        assertEquals(13, cardFileDrawerReturn(spot, "m1"))
        assertNull(cardFileDrawerReturn(spot, "m2"))
        assertNull(cardFileDrawerReturn(null, "m1"))
    }

    @Test
    fun `the Deck's entry focus passes on to the spot it is given`() {
        val entry = FocusRequester()
        val letter = FocusRequester()
        val play = FocusRequester()
        var backToLetter by mutableStateOf(true)
        rule.setContent {
            Column {
                CardFileDrawerEntry(entry) { if (backToLetter) letter else play }
                Box(Modifier.size(10.dp).testTag("letter").focusRequester(letter).focusable())
                Box(Modifier.size(10.dp).testTag("play").focusRequester(play).focusable())
            }
        }
        rule.runOnIdle { entry.requestFocus() }
        rule.onNodeWithTag("letter").assertIsFocused()
        rule.runOnIdle { backToLetter = false }
        rule.runOnIdle { entry.requestFocus() }
        rule.onNodeWithTag("play").assertIsFocused()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `A on a letter asks the drum to jump there and keeps focus on the letter`() {
        CardFileDrawerLink.publish(CardFileDrawerView(CardFileLetters(groups), index = 1, count = groups.size))
        rule.setContent {
            drawer()
        }
        cell("S").requestFocus()
        cell("S").performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()
        cell("S").assertIsFocused()
        assertEquals("S", CardFileDrawerLink.request?.letter)
    }
}
