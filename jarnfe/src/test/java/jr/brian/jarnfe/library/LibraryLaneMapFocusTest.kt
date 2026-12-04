package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Lane map's focus order from the companion spec, section 3: Play to the grid and the lane list,
 * lane rows opening lanes on the Stage, letters skipping empty ones and jumping the lane.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w620dp-h540dp")
class LibraryLaneMapFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val testSystems = listOf(JarnLibrarySystem("snes", "Super NES", 3), JarnLibrarySystem("n64", "Nintendo 64", 2))
    private val testGames = listOf(
        JarnLibraryGame("a", "snes", "Alpha"),
        JarnLibraryGame("c", "snes", "Comet"),
        JarnLibraryGame("e", "snes", "Echo"),
        JarnLibraryGame("m", "n64", "Mango"),
        JarnLibraryGame("z", "n64", "Zulu"),
    )
    private val before = JarnLibrary.state

    @Before
    fun library() {
        LibraryLanesMemory.laneKey = null
        LibraryLanesMemory.jump = null
        JarnLibrary.update {
            copy(
                systems = JarnLibraryFeed.ready(testSystems),
                allGames = JarnLibraryFeed.ready(testGames, sort = JarnGameSort.Name),
                focusedSystemId = "snes",
                focusedGameBySystem = mapOf("snes" to "c"),
            )
        }
    }

    @After
    fun restore() {
        JarnLibrary.update { before }
        LibraryLanesMemory.laneKey = null
        LibraryLanesMemory.jump = null
    }

    private fun show() {
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Deck) {
                    Box(Modifier.fillMaxSize()) { LanesLaneMap(LibrarySelection.Game(testGames[1])) }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun play() = rule.onNodeWithText("Play")

    @Test
    fun `down from play lands on the current letter, up comes back`() {
        show()
        play().requestFocus()
        press(Key.DirectionDown)
        rule.onNodeWithContentDescription("C").assertIsFocused()
        press(Key.DirectionUp)
        play().assertIsFocused()
    }

    @Test
    fun `letters without games are skipped and can't be used`() {
        show()
        rule.onNodeWithContentDescription("B").assertIsNotEnabled()
        rule.onNodeWithContentDescription("C").requestFocus()
        press(Key.DirectionRight)
        rule.onNodeWithContentDescription("E").assertIsFocused()
    }

    @Test
    fun `a on a letter jumps the stage's lane and focus stays`() {
        show()
        rule.onNodeWithContentDescription("E").requestFocus()
        press(Key.Enter)
        assertEquals(LaneJump("snes", "e"), LibraryLanesMemory.jump)
        rule.onNodeWithContentDescription("E").assertIsFocused()
    }

    @Test
    fun `left from play reaches the open lane, and down there opens the next lane on the stage`() {
        show()
        play().requestFocus()
        press(Key.DirectionLeft)
        rule.onNode(isFocused()).assert(hasText("Super NES", substring = true))
        press(Key.DirectionDown)
        assertEquals("n64", LibraryLanesMemory.laneKey)
    }

    @Test
    fun `a lane row keeps a gap between its name and its count`() {
        show()
        val name = rule.onNodeWithText("Super NES", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val count = rule.onNodeWithText("3 games", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("name ends at ${name.right}, count starts at ${count.left}", count.left - name.right >= 12.dp)
    }

    @Test
    fun `left from the first letter goes to the open lane`() {
        show()
        rule.onNodeWithContentDescription("A").requestFocus()
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        play().assertIsFocused()
    }
}
