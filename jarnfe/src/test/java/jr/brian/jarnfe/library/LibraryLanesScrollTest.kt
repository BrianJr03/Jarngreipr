package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Frames to let a lane switch play out: well past the list scroll and the tile's focus. */
private const val SETTLE_FRAMES = 120

/**
 * After a lane switch the list ends exactly on the lane above the open one. The open lane here
 * reaches within the theme's focus margin of the list's bottom, as on the Thor, so a focused tile
 * would otherwise nudge the whole list down to clear that margin and cut the lane above.
 */

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp")
class LibraryLanesScrollTest {
    @get:Rule
    val rule = createComposeRule()

    private val testSystems = List(10) { JarnLibrarySystem("sys$it", "System $it", 3) }
    private val testGames = testSystems.flatMap { system ->
        List(3) { JarnLibraryGame("${system.id}-$it", system.id, "${system.title} game $it") }
    }

    @Before
    fun forgetLane() {
        LibraryLanesMemory.laneKey = null
    }

    private fun show() {
        val library = JarnLibraryStore().apply {
            onPlay = {}
            update { copy(systems = JarnLibraryFeed.ready(testSystems), allGames = JarnLibraryFeed.ready(testGames)) }
        }
        val primary = ThemePrimary.Lanes(ThemeRect(0f, 0f, 1f, 1f), openHeight = 0.9f, closedHeight = 0.1f)
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Stage) {
                    Column(Modifier.fillMaxSize()) {
                        JarnTabs(labels = listOf("Systems", "Favorites"), selectedIndex = 0, onSelect = {})
                        Box(Modifier.weight(1f)) { LibraryLanes(library, primary) }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    /** Presses [key] and lets it play out frame by frame, as the device does. */
    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        repeat(SETTLE_FRAMES) { rule.mainClock.advanceTimeByFrame() }
        rule.waitForIdle()
    }

    @Test
    fun `down twice ends with the lane above the open one at the top, whole`() {
        show()
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        rule.onNode(isFocused()).assert(hasContentDescription("System 2 game 0"))
        rule.onNodeWithTag(laneTag("sys0")).assertIsNotDisplayed()
        val above = rule.onNodeWithTag(laneTag("sys1"))
        assertEquals("lane above the open one is cut at the top", above.getUnclippedBoundsInRoot().top, above.getBoundsInRoot().top)
    }
}
