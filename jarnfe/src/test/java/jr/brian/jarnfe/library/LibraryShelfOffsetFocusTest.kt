package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SHELF_WIDTH_DP = 1000f
private const val FOCUS_X = 0.25f

/** A centered row's focused card measures a few dp off its middle too, from the focus float. */
private const val FOCUS_FLOAT_DRIFT_DP = 8f

/**
 * #606: a row whose focus a theme moved left still steps, wraps and leaves like any row, and the
 * focused card stays at the theme's spot as it moves.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h720dp")
class LibraryShelfOffsetFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val geometry = LibraryShelfKind.Systems.geometry.copy(showsCaption = false, focusX = FOCUS_X)
    private val content = LibraryShelfContent<String>(
        itemKey = { it },
        itemTitle = { it },
        onOpen = {},
        itemModifier = { Modifier.testTag(it) },
        art = {},
    )

    @Composable
    private fun Screen(ids: List<String>, focusedKey: String) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.size(width = 120.dp, height = 40.dp).testTag("tab").focusable())
            Box(Modifier.width(SHELF_WIDTH_DP.dp).height(300.dp)) {
                LibraryShelf(
                    items = ids,
                    kind = LibraryShelfKind.Systems,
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
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    private fun centerX(tag: String): Float {
        val bounds = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        return (bounds.left.value + bounds.right.value) / 2f
    }

    @Test
    fun `the focused card sits at the theme's spot and stays there as the row moves`() {
        val ids = (1..6).map { "system$it" }
        rule.setContent { JarnTheme { Screen(ids, "system2") } }
        rule.waitForIdle()
        rule.onNodeWithTag("system2").assertIsFocused()
        val spot = centerX("system2")
        assertEquals(SHELF_WIDTH_DP * FOCUS_X, spot, FOCUS_FLOAT_DRIFT_DP)
        press(Key.DirectionRight)
        rule.onNodeWithTag("system3").assertIsFocused()
        assertEquals(spot, centerX("system3"), 1f)
    }

    @Test
    fun `left wraps from the first item to the last, and up leaves for the tab and down comes back`() {
        val ids = (1..6).map { "system$it" }
        rule.setContent { JarnTheme { Screen(ids, "system1") } }
        rule.waitForIdle()
        press(Key.DirectionLeft)
        rule.onNodeWithTag("system6").assertIsFocused()
        press(Key.DirectionUp)
        rule.onNodeWithTag("tab").assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithTag("system6").assertIsFocused()
    }
}
