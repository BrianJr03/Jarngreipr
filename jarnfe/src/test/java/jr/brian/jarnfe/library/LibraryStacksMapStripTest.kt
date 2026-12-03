package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PLAY_TAG = "play"
private const val FAVORITE_TAG = "favorite"

/**
 * The Shelf map strip's controller rules (companion controller spec, section 4): Left and Right
 * step by letter without moving the shelf, A opens the caret's game, Down reaches Play, and Up
 * from Play and Favourite comes back to the map.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryStacksMapStripTest {
    @get:Rule
    val rule = createComposeRule()

    private val titles = listOf("Alpha", "Amber", "Bolt", "Brook", "Cinder", "Dusk", "Dune", "Echo")
    private val opened = ArrayList<Int>()
    private val moves = ArrayList<Pair<Int, Boolean>>()

    private fun setStrip() {
        val map = StacksShelfMap()
        map.update(
            keys = titles,
            stops = stacksMapStops(titles.size) { titles[it].take(1) },
            before = 2,
            after = 4,
            center = 1,
            scroll = StacksScroll(1f),
            mover = { index, eased -> moves += index to eased },
        )
        rule.setContent {
            JarnTheme {
                val mapFocus = remember { FocusRequester() }
                val playEntry = remember { FocusRequester() }
                Column(Modifier.width(400.dp)) {
                    StacksMapStrip(map, mapFocus, playEntry, onOpen = { opened += it }, onFocused = {})
                    Box(
                        Modifier
                            .testTag(PLAY_TAG)
                            .focusRequester(playEntry)
                            .focusProperties { up = mapFocus }
                            .size(40.dp)
                            .focusable(),
                    )
                    Box(
                        Modifier
                            .testTag(FAVORITE_TAG)
                            .focusProperties { up = mapFocus }
                            .size(40.dp)
                            .focusable(),
                    )
                }
                LaunchedEffect(Unit) { mapFocus.requestFocus() }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun `right steps to the next letter and A opens it without moving the shelf first`() {
        setStrip()
        rule.onNodeWithTag(STACKS_MAP_TAG).assertIsFocused()
        rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.DirectionRight) }
        assertTrue("stepping the caret moved the shelf: $moves", moves.isEmpty())
        rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.ButtonA) }
        assertEquals(listOf(4), opened)
    }

    @Test
    fun `left from inside a letter goes to its start, then to the letter before, and stops at the first`() {
        setStrip()
        repeat(3) { rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.DirectionLeft) } }
        rule.onNodeWithTag(STACKS_MAP_TAG).assertIsFocused()
        rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.ButtonA) }
        assertEquals(listOf(0), opened)
    }

    @Test
    fun `down reaches Play and up from Play and Favourite comes back`() {
        setStrip()
        rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNodeWithTag(PLAY_TAG).assertIsFocused()
        rule.onNodeWithTag(PLAY_TAG).performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithTag(STACKS_MAP_TAG).assertIsFocused()
        rule.onNodeWithTag(STACKS_MAP_TAG).performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNodeWithTag(PLAY_TAG).performKeyInput { pressKey(Key.DirectionDown) }
        rule.onNodeWithTag(FAVORITE_TAG).assertIsFocused()
        rule.onNodeWithTag(FAVORITE_TAG).performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithTag(STACKS_MAP_TAG).assertIsFocused()
    }
}
