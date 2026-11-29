package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import jr.brian.jarnfe.themes.JarnThemeChoice
import jr.brian.jarnfe.themes.JarnThemeRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** No theme import provider in tests, so the list step is "No ES-DE themes found" with Check again focused. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnEsdeThemeNoticeTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private fun string(id: Int) = context.getString(id)
    private val store by lazy { JarnLookStore(context) }

    private fun show() {
        rule.setContent {
            ProvideJarnInput(JarnInputRouter(), JarnScreen.Deck) {
                JarnTheme {
                    Box(Modifier.fillMaxSize()) {
                        Column { JarnThemeImportRows(store, JarnThemeChoice(JarnThemeRegistry.Grid), onOpenCopyScript = {}) }
                        JarnEsdeThemeNoticeHost(JarnScreen.Deck)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun openImport() {
        rule.onNodeWithText(string(R.string.jarnfe_esde_import_entry)).performClick()
        rule.waitForIdle()
    }

    private val notice get() = rule.onNodeWithText(string(R.string.jarnfe_esde_theme_notice_message))
    private val gotIt get() = rule.onNodeWithText(string(R.string.jarnfe_esde_theme_notice_ok))
    private val firstRow get() = rule.onNodeWithText(string(R.string.jarnfe_esde_import_check_again))

    /**
     * The list scans for themes off the main thread and the notice fades out before focus moves,
     * so the first row is waited for rather than expected on the next idle.
     */
    private fun awaitFirstRowFocused() {
        rule.waitUntil(FOCUS_TIMEOUT_MS) { runCatching { firstRow.assertIsFocused() }.isSuccess }
        firstRow.assertIsFocused()
    }

    @Test
    fun `the first open shows the notice with Got it focused, then the list takes focus`() {
        show()
        openImport()
        notice.assertExists()
        gotIt.assertIsFocused()
        firstRow.assertDoesNotExist()

        gotIt.performClick()
        rule.waitForIdle()

        notice.assertDoesNotExist()
        assertTrue(store.esdeThemeNoticeShown)
        awaitFirstRowFocused()
    }

    @Test
    fun `the notice is centered on the whole screen, not under the rows`() {
        show()
        openImport()
        val top = rule.onNodeWithText(string(R.string.jarnfe_esde_theme_notice_title)).getBoundsInRoot().top
        val bottom = gotIt.getBoundsInRoot().bottom
        val screen = rule.onRoot().getBoundsInRoot()
        val offCenter = (top + bottom) / 2 - (screen.top + screen.bottom) / 2
        assertTrue("card is $offCenter off center", offCenter < CenterSlack && offCenter > -CenterSlack)
    }

    @Test
    fun `B dismisses the notice and counts as seen`() {
        show()
        openImport()
        rule.onRoot().performKeyInput { pressKey(Key.Back) }
        rule.waitForIdle()

        notice.assertDoesNotExist()
        assertTrue(store.esdeThemeNoticeShown)
        awaitFirstRowFocused()
    }

    @Test
    fun `once seen the notice never shows again, even after a restart`() {
        JarnLookStore(context).markEsdeThemeNoticeShown()
        show()
        openImport()
        notice.assertDoesNotExist()
        awaitFirstRowFocused()
    }

    @Test
    fun `nothing shows until Import from ES-DE is opened`() {
        show()
        assertFalse(store.esdeThemeNoticeShown)
        notice.assertDoesNotExist()
    }

    private companion object {
        val CenterSlack = 48.dp
        const val FOCUS_TIMEOUT_MS = 5_000L
    }
}
