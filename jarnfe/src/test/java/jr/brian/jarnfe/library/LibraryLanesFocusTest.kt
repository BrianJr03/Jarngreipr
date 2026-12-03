package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.ui.components.JarnTabs
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Switching lanes removes the focused tile's row, so focus used to fall to the tab row and stay
 * there. Down and Up must land on the new lane's selected tile instead.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h720dp")
class LibraryLanesFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val testSystems = listOf(JarnLibrarySystem("snes", "Super NES", 2), JarnLibrarySystem("n64", "Nintendo 64", 2))
    private val testGames = listOf(
        JarnLibraryGame("a", "snes", "Alpha"),
        JarnLibraryGame("b", "snes", "Bravo"),
        JarnLibraryGame("c", "n64", "Charlie"),
        JarnLibraryGame("d", "n64", "Delta"),
    )

    @Before
    fun forgetLane() {
        LibraryLanesMemory.laneKey = null
        LibraryLanesMemory.jump = null
    }

    private fun show(): JarnLibraryStore {
        val library = JarnLibraryStore().apply {
            onPlay = {}
            update { copy(systems = JarnLibraryFeed.ready(testSystems), allGames = JarnLibraryFeed.ready(testGames)) }
        }
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Stage) {
                    Column(Modifier.fillMaxSize()) {
                        JarnTabs(labels = listOf("Systems", "Favorites"), selectedIndex = 0, onSelect = {})
                        Box(Modifier.weight(1f)) { LibraryLanes(library, ThemePrimary.Lanes(ThemeRect(0f, 0f, 1f, 1f))) }
                    }
                }
            }
        }
        rule.waitForIdle()
        return library
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun assertFocusedOn(title: String) {
        rule.onNode(isFocused()).assert(hasContentDescription(title))
    }

    @Test
    fun `the first lane's first game takes focus`() {
        show()
        assertFocusedOn("Alpha")
    }

    @Test
    fun `down lands on the next lane's tile, not the tab row`() {
        val library = show()
        press(Key.DirectionDown)
        assertFocusedOn("Charlie")
        assert(library.state.focusedLaneGame?.id == "c")
    }

    @Test
    fun `a letter jump from the lane map moves the open lane to its game`() {
        show()
        rule.runOnUiThread { LibraryLanesMemory.jump = LaneJump("snes", "b") }
        rule.waitForIdle()
        assertFocusedOn("Bravo")
        assert(LibraryLanesMemory.jump == null)
    }

    @Test
    fun `up returns to the game the lane was left on`() {
        show()
        press(Key.DirectionRight)
        assertFocusedOn("Bravo")
        press(Key.DirectionDown)
        assertFocusedOn("Charlie")
        press(Key.DirectionUp)
        assertFocusedOn("Bravo")
    }
}
