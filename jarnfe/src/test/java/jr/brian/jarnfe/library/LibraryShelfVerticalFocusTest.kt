package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #593: a vertical shelf (an imported ES-DE wheel down the right side) is no focus trap. Up and
 * Down move it, ending like a row does, and Left and Right leave it for the tabs and come back.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h720dp")
class LibraryShelfVerticalFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val geometry = LibraryShelfKind.Games.geometry.copy(vertical = true, showsCaption = false)
    private val content = LibraryShelfContent<String>(
        itemKey = { it },
        itemTitle = { it },
        onOpen = {},
        itemModifier = { Modifier.testTag(it) },
        art = {},
    )

    /** The tab row across the top left, and the wheel's column down the right side. */
    @Composable
    private fun Screen(ids: List<String>, focusedKey: String) {
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.align(Alignment.TopStart)) {
                Box(Modifier.size(width = 120.dp, height = 40.dp).testTag("tab-systems").focusable())
                Box(Modifier.size(width = 120.dp, height = 40.dp).testTag("tab-games").focusable())
            }
            Box(Modifier.align(Alignment.CenterEnd).width(300.dp).fillMaxHeight()) {
                LibraryShelf(
                    items = ids,
                    kind = LibraryShelfKind.Games,
                    content = content,
                    focusedKey = focusedKey,
                    onFocused = {},
                    geometry = geometry,
                )
            }
        }
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    @Test
    fun `left leaves the vertical shelf for the tabs and right comes back to the same item`() {
        val ids = (1..6).map { "game$it" }
        rule.setContent { JarnTheme { Screen(ids, "game3") } }
        rule.waitForIdle()
        rule.onNodeWithTag("game3").assertIsFocused()
        press(Key.DirectionLeft)
        rule.onNodeWithTag("tab-games").assertIsFocused()
        press(Key.DirectionRight)
        rule.onNodeWithTag("game3").assertIsFocused()
    }

    @Test
    fun `up and down step through the items and wrap with four or more, like left and right on a row`() {
        val ids = (1..6).map { "game$it" }
        rule.setContent { JarnTheme { Screen(ids, "game1") } }
        rule.waitForIdle()
        press(Key.DirectionDown)
        rule.onNodeWithTag("game2").assertIsFocused()
        press(Key.DirectionUp)
        press(Key.DirectionUp)
        rule.onNodeWithTag("game6").assertIsFocused()
    }

    @Test
    fun `three items stop at the ends, like a row`() {
        rule.setContent { JarnTheme { Screen(listOf("a", "b", "c"), "a") } }
        rule.waitForIdle()
        press(Key.DirectionUp)
        rule.onNodeWithTag("a").assertIsFocused()
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        rule.onNodeWithTag("c").assertIsFocused()
    }
}
