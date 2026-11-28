package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.core.ui.components.JarnKey
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputHint
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeCopyScriptStageHintsTest {
    @get:Rule
    val rule = createComposeRule()

    private val router = JarnInputRouter()

    @After
    fun tearDown() {
        JarnThemeCopyScriptView.save = {}
        JarnThemeCopyScriptView.close = {}
    }

    @Test
    fun `the top screen shows only what works while the script is up`() {
        rule.setContent {
            ProvideJarnInput(router, JarnScreen.Stage) {
                JarnTheme {
                    JarnInputLayer(
                        bindings = {
                            on(JarnAction.Confirm, R.string.jarnfe_settings_hint_edit) {}
                            on(JarnAction.Search, R.string.jarnfe_hint_search) {}
                        },
                    ) {
                        JarnThemeCopyScriptStage()
                    }
                }
            }
        }
        rule.waitForIdle()
        val expected = setOf(
            JarnInputHint(JarnKey.B, R.string.jarnfe_hint_back),
            JarnInputHint(JarnKey.Y, R.string.jarnfe_esde_script_save),
            JarnInputHint(JarnKey.X, R.string.jarnfe_hint_switch_screen),
        )
        assertEquals(expected, router.hintsFor(JarnScreen.Stage).toSet())
    }
}
