package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.library.LibraryBuiltInTheme
import jr.brian.jarnfe.library.LibraryBuiltInThemes
import jr.brian.jarnfe.themes.JarnThemeChoice
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.JarnThemeKind
import jr.brian.jarnfe.themes.JarnThemeOption
import jr.brian.jarnfe.themes.grouped
import jr.brian.jarnfe.themes.neighborAfterDelete
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeEsdeGroupTest {
    @get:Rule
    val rule = createComposeRule()

    private val focus = JarnThemeCardFocus()
    private lateinit var deleteState: JarnThemeDeleteState

    private fun option(id: String, name: String, fromEsde: Boolean, chosen: Boolean = false): JarnThemeOption {
        val spec = LibraryBuiltInThemes.Grid.spec.let { it.copy(meta = it.meta.copy(name = name)) }
        val entry = JarnThemeEntry(id = id, kind = JarnThemeKind.Imported, theme = LibraryBuiltInTheme(spec), fromEsde = fromEsde)
        return JarnThemeOption(entry, JarnThemeChoice(entry), chosen = chosen)
    }

    private fun options(activeEsde: Boolean = false) = mutableStateListOf(
        option("mine", "Mine", fromEsde = false, chosen = !activeEsde),
        option("coinops", "Coinops", fromEsde = true, chosen = activeEsde),
        option("horizon", "Horizon", fromEsde = true),
    )

    private fun show(options: MutableList<JarnThemeOption>) {
        rule.setContent {
            val scope = rememberCoroutineScope()
            deleteState = remember { JarnThemeDeleteState(scope) { entry -> options.removeAll { it.key == entry.id } } }
            JarnTheme {
                Box {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        JarnThemeCards(options.grouped(), focus, onPick = {}, onFocusChanged = { _, _ -> })
                    }
                    JarnThemeDeleteDialog(deleteState, focus)
                }
            }
        }
        rule.waitForIdle()
    }

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun focusCard(key: String) {
        rule.runOnIdle { focus.requester(key).requestFocus() }
        rule.waitForIdle()
    }

    private val header get() = rule.onNodeWithText("From ES-DE (2)")

    @Test
    fun `ES-DE imports sit in a closed group and other imports stay in the grid`() {
        show(options())
        rule.onNodeWithText("Mine").assertExists()
        header.assertExists()
        rule.onNodeWithText("Coinops").assertDoesNotExist()
        rule.onNodeWithText("Horizon").assertDoesNotExist()
    }

    @Test
    fun `A opens and closes the group`() {
        show(options())
        header.performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Coinops").assertExists()
        rule.onNodeWithText("Horizon").assertExists()
        header.performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Coinops").assertDoesNotExist()
    }

    @Test
    fun `the D-pad moves into the open group and back out past its header`() {
        show(options())
        focusCard("mine")
        press(Key.DirectionDown)
        header.assertIsFocused()
        press(Key.Enter)
        header.assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithText("Coinops").assertIsFocused()
        press(Key.DirectionUp)
        header.assertIsFocused()
        press(Key.DirectionUp)
        rule.onNodeWithText("Mine").assertIsFocused()
    }

    @Test
    fun `a closed group never hands focus to a hidden card`() {
        show(options())
        focusCard("mine")
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        header.assertIsFocused()
        press(Key.DirectionUp)
        rule.onNodeWithText("Mine").assertIsFocused()
    }

    @Test
    fun `the group starts open when the active layout is from ES-DE`() {
        show(options(activeEsde = true))
        rule.onNodeWithText("Coinops").assertExists()
        focusCard("coinops")
        rule.onNodeWithText("Coinops").assertIsFocused()
    }

    @Test
    fun `deleting the last ES-DE layout removes the group and focus moves to a neighbor`() {
        val list = mutableStateListOf(option("mine", "Mine", fromEsde = false), option("coinops", "Coinops", fromEsde = true, chosen = true))
        show(list)
        focusCard("coinops")
        val keys = list.grouped().ordered.map { it.key }
        assertEquals("mine", neighborAfterDelete(keys, "coinops"))
        rule.runOnIdle { deleteState.ask(list[1].entry, neighborAfterDelete(keys, "coinops")) }
        rule.waitForIdle()
        rule.onNodeWithText("Delete").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("From ES-DE (1)").assertDoesNotExist()
        rule.onNodeWithText("Mine").assertIsFocused()
    }
}
