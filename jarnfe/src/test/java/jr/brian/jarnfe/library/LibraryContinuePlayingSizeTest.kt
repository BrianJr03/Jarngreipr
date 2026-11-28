package jr.brian.jarnfe.library

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.parity.BrowseParityApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = BrowseParityApplication::class, qualifiers = "w1280dp-h720dp")
class LibraryContinuePlayingSizeTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<BrowseParityApplication>()
    private val allSystems = (1..6).map { JarnLibrarySystem("sys$it", "System $it", gameCount = 1) }
    private val played = JarnLibraryGame("g1", "sys1", "Played Game")

    private fun showShelf(size: JarnContinuePlaying): JarnLibraryStore {
        app.jarnLookStore.updateDisplay { it.copy(continuePlaying = size) }
        val library = JarnLibraryStore().apply {
            onPlay = {}
            update {
                copy(
                    systems = JarnLibraryFeed.ready(allSystems),
                    recent = JarnLibraryFeed.ready(listOf(played)),
                    focusedSystemId = "sys3",
                )
            }
        }
        rule.setContent {
            JarnTheme {
                LibrarySystemShelf(library = library, onFocused = { id -> library.update { focusSystem(id) } }, onOpenSystem = {})
            }
        }
        rule.waitForIdle()
        return library
    }

    private fun pressUp() {
        rule.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        rule.waitForIdle()
    }

    private val eyebrow: String get() = app.getString(R.string.jarnfe_library_continue_playing)

    @Test
    fun `compact shows the strip and up still reaches it`() {
        val library = showShelf(JarnContinuePlaying.Compact)
        rule.onNodeWithText(eyebrow).assertExists()
        pressUp()
        assertTrue(library.heroFocused)
    }

    @Test
    fun `off hides the card and focus stays on the systems`() {
        val library = showShelf(JarnContinuePlaying.Off)
        rule.onNodeWithText(eyebrow).assertDoesNotExist()
        rule.onNodeWithContentDescription("System 3").assertIsFocused()
        pressUp()
        assertFalse(library.heroFocused)
        rule.onNodeWithContentDescription("System 3").assertIsFocused()
    }
}
