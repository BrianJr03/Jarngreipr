package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeFocusBorderRowsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `each row toggles its own border and keeps focus`() {
        var system by mutableStateOf(true)
        var game by mutableStateOf(true)
        rule.setContent {
            JarnTheme {
                Column { JarnThemeFocusBorderRows(system, game, onSystem = { system = it }, onGame = { game = it }) }
            }
        }
        rule.onNodeWithText("System focus border").requestFocus().performClick()
        rule.waitForIdle()
        assertEquals(false to true, system to game)
        rule.onNodeWithText("System focus border").assertIsFocused()

        rule.onNodeWithText("Game focus border").requestFocus().performClick()
        rule.waitForIdle()
        assertEquals(false to false, system to game)
        rule.onNodeWithText("Game focus border").assertIsFocused()

        rule.onNodeWithText("System focus border").performClick()
        rule.waitForIdle()
        assertEquals(true to false, system to game)
    }
}
