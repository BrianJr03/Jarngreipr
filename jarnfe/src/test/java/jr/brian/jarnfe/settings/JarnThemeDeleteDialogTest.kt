package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.library.LibraryBuiltInTheme
import jr.brian.jarnfe.library.LibraryBuiltInThemes
import jr.brian.jarnfe.themes.JarnThemeChoice
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.JarnThemeKind
import jr.brian.jarnfe.themes.JarnThemeOption
import jr.brian.jarnfe.themes.JarnThemeRegistry
import jr.brian.jarnfe.themes.neighborAfterDelete
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeDeleteDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val options = mutableStateListOf(option("coinops", "Coinops"), option("horizon", "Horizon"), option("elegance", "Elegance"))
    private val focus = JarnThemeCardFocus()
    private lateinit var state: JarnThemeDeleteState
    private var deletes = 0

    private fun option(id: String, name: String): JarnThemeOption {
        val spec = LibraryBuiltInThemes.Grid.spec.let { it.copy(meta = it.meta.copy(name = name)) }
        val entry = JarnThemeEntry(id = id, kind = JarnThemeKind.Imported, theme = LibraryBuiltInTheme(spec))
        return JarnThemeOption(entry, JarnThemeChoice(entry), chosen = false)
    }

    private fun showGrid() {
        rule.setContent {
            val scope = rememberCoroutineScope()
            state = remember {
                JarnThemeDeleteState(scope) { entry ->
                    deletes++
                    options.removeAll { it.key == entry.id }
                }
            }
            JarnTheme {
                Box {
                    JarnThemeCardGrid(options, focus, onPick = {}, onFocusChanged = { _, _ -> })
                    JarnThemeDeleteDialog(state, focus)
                }
            }
        }
    }

    private fun askToDelete(id: String) {
        rule.runOnIdle { focus.requester(id).requestFocus() }
        rule.onNodeWithText(options.first { it.key == id }.entry.theme.spec.meta.name).assertIsFocused()
        rule.runOnIdle {
            val entry = options.first { it.key == id }.entry
            state.ask(entry, neighborAfterDelete(options.map { it.key }, id))
        }
        rule.waitForIdle()
    }

    @Test
    fun `the dialog names the layout and opens on Keep it`() {
        showGrid()
        askToDelete("horizon")
        rule.onNodeWithText("Delete Horizon?").assertExists()
        rule.onNodeWithText("Keep it").assertIsFocused()
    }

    @Test
    fun `Keep it deletes nothing and hands focus back to the card`() {
        showGrid()
        askToDelete("horizon")
        rule.onNodeWithText("Keep it").performClick()
        rule.waitForIdle()
        assertEquals(0, deletes)
        rule.onNodeWithText("Horizon").assertIsFocused()
    }

    @Test
    fun `deleting moves focus to the next card`() {
        showGrid()
        askToDelete("horizon")
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertEquals(1, deletes)
        rule.onNodeWithText("Horizon").assertDoesNotExist()
        rule.onNodeWithText("Elegance").assertIsFocused()
    }

    @Test
    fun `deleting the last card moves focus to the one before`() {
        showGrid()
        askToDelete("elegance")
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Horizon").assertIsFocused()
    }

    @Test
    fun `built-in layouts have no Delete in their options`() {
        rule.setContent { JarnTheme { JarnThemeCardOptions(JarnThemeRegistry.Grid, onDismiss = {}, onDelete = {}) } }
        rule.waitForIdle()
        rule.onNodeWithText("Duplicate and edit").assertExists()
        rule.onNodeWithText("Delete").assertDoesNotExist()
    }

    @Test
    fun `layouts on this device offer Delete`() {
        var asked: JarnThemeEntry? = null
        val horizon = options[1].entry
        rule.setContent { JarnTheme { JarnThemeCardOptions(horizon, onDismiss = {}, onDelete = { asked = it }) } }
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        assertEquals(horizon, asked)
    }
}
