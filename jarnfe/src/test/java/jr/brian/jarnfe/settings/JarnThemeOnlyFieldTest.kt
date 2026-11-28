package jr.brian.jarnfe.settings

import android.app.Application
import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnKeyInput
import jr.brian.jarnfe.input.JarnKeyPhase
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import jr.brian.jarnfe.themes.JarnOnlyNameEditor
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val ABOVE = "above"
private const val BELOW = "below"
private const val ONLY_LINE = 4

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeOnlyFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private val router = JarnInputRouter()
    private val editor = JarnOnlyNameEditor()
    private lateinit var focus: FocusManager

    @After
    fun tearDown() {
        JarnThemeCopyScriptView.focusedLine = null
        JarnThemeCopyScriptView.onlyLine = null
    }

    private fun showRow() {
        JarnThemeCopyScriptView.onlyLine = ONLY_LINE
        rule.setContent {
            focus = LocalFocusManager.current
            JarnTheme {
                ProvideJarnInput(router, JarnScreen.Stage) {
                    if (editor.editing) {
                        OnlyThemeTyping(inline = false, onNameChanged = {}, editor = editor)
                    } else {
                        Column {
                            Box(Modifier.size(40.dp).testTag(ABOVE).focusable())
                            OnlyThemeRow(inline = false, editor = editor)
                            Box(Modifier.size(40.dp).testTag(BELOW).focusable())
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun move(direction: FocusDirection) {
        rule.runOnIdle { focus.moveFocus(direction) }
        rule.waitForIdle()
    }

    private fun press(code: Int) {
        rule.runOnIdle {
            router.dispatch(JarnKeyInput(code, JarnKeyPhase.Down, 0))
            router.dispatch(JarnKeyInput(code, JarnKeyPhase.Up, 10))
        }
        rule.waitForIdle()
    }

    private fun openKeyboard() {
        rule.onNodeWithTag(ONLY_ROW_TAG).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertTrue(editor.editing)
    }

    @Test
    fun `the D-pad moves onto the row and past it both ways without opening the keyboard`() {
        showRow()
        rule.onNodeWithTag(ABOVE).requestFocus()
        move(FocusDirection.Down)
        rule.onNodeWithTag(ONLY_ROW_TAG).assertIsFocused()
        assertEquals(ONLY_LINE, JarnThemeCopyScriptView.focusedLine)
        assertFalse(editor.editing)
        move(FocusDirection.Down)
        rule.onNodeWithTag(BELOW).assertIsFocused()
        move(FocusDirection.Up)
        move(FocusDirection.Up)
        rule.onNodeWithTag(ABOVE).assertIsFocused()
        assertFalse(editor.editing)
    }

    @Test
    fun `Start finishes the name and hands focus back to the row`() {
        showRow()
        openKeyboard()
        rule.onNodeWithText("1").assertIsFocused()
        "ho".forEach { rule.onNodeWithText(it.toString()).performClick() }
        rule.waitForIdle()
        assertEquals("ho", editor.shownName)
        press(KeyEvent.KEYCODE_BUTTON_START)
        assertFalse(editor.editing)
        assertEquals("ho", editor.name)
        rule.onNodeWithTag(ONLY_ROW_TAG).assertIsFocused()
        move(FocusDirection.Down)
        rule.onNodeWithTag(BELOW).assertIsFocused()
    }

    @Test
    fun `B cancels, keeps the old name and hands focus back to the row`() {
        showRow()
        openKeyboard()
        rule.onNodeWithText("x").performClick()
        rule.waitForIdle()
        press(KeyEvent.KEYCODE_BUTTON_B)
        assertFalse(editor.editing)
        assertEquals("", editor.name)
        rule.onNodeWithTag(ONLY_ROW_TAG).assertIsFocused()
        move(FocusDirection.Up)
        rule.onNodeWithTag(ABOVE).assertIsFocused()
    }
}
