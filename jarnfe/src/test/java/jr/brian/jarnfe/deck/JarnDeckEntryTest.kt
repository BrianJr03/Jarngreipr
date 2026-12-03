package jr.brian.jarnfe.deck

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #672: a plain X to the Deck lands on Now's Play instead of the tab strip, and coming back to the
 * Deck keeps the player's last focus there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnDeckEntryTest {
    @get:Rule
    val rule = createComposeRule()

    private var active by mutableStateOf(false)
    private val favorite = FocusRequester()
    private val tab = FocusRequester()
    private var holdsFocus = false

    /**
     * A Deck with its tab first (where the first-focusable search lands) and Now's Play registered
     * as the entry. With [viewFocusLandsOnTab], giving the window view focus drops focus on the
     * tab by itself when nothing in it holds focus, the way Compose does on the device.
     */
    private fun deck(viewFocusLandsOnTab: Boolean = false) {
        rule.setContent {
            JarnScreenEntryFocus(
                isActive = active,
                entry = { JarnDeckEntry.current },
                requestViewFocus = { if (viewFocusLandsOnTab && !holdsFocus) tab.requestFocus() },
            ) {
                Column(Modifier.onFocusChanged { holdsFocus = it.hasFocus }) {
                    Box(Modifier.size(20.dp).testTag("tab").focusRequester(tab).focusable())
                    val play = remember { FocusRequester() }
                    JarnDeckEntryTarget(play)
                    Box(Modifier.size(20.dp).testTag("play").focusRequester(play).focusable())
                    Box(Modifier.size(20.dp).testTag("favorite").focusRequester(favorite).focusable())
                }
            }
        }
    }

    @Test
    fun `X lands on Play, not the tab strip`() {
        deck()
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.onNodeWithTag("play").assertIsFocused()
    }

    @Test
    fun `X lands on Play even when the window's view focus lands on the tab first`() {
        deck(viewFocusLandsOnTab = true)
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.onNodeWithTag("play").assertIsFocused()
    }

    @Test
    fun `coming back keeps the player's last focus when view focus lands on the tab first`() {
        deck(viewFocusLandsOnTab = true)
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.runOnIdle { favorite.requestFocus() }
        rule.runOnIdle { active = false }
        rule.waitForIdle()
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.onNodeWithTag("favorite").assertIsFocused()
    }

    @Test
    fun `coming back to the Deck keeps the player's last focus`() {
        deck()
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.runOnIdle { favorite.requestFocus() }
        rule.runOnIdle { active = false }
        rule.waitForIdle()
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.onNodeWithTag("favorite").assertIsFocused()
    }

    @Test
    fun `focus the window picked up before the Deck ever had control is not kept`() {
        deck()
        rule.runOnIdle { favorite.requestFocus() }
        rule.runOnIdle { active = true }
        rule.waitForIdle()
        rule.onNodeWithTag("play").assertIsFocused()
    }

    @Test
    fun `only the player's own focus, still held, is kept`() {
        assertTrue(jarnEntryKeepsFocus(holdsFocus = true, hadControlFocus = true))
        assertFalse(jarnEntryKeepsFocus(holdsFocus = false, hadControlFocus = true))
        assertFalse(jarnEntryKeepsFocus(holdsFocus = true, hadControlFocus = false))
    }

    @Test
    fun `the newest entry wins and a withdrawn one falls back`() {
        val now = FocusRequester()
        val companion = FocusRequester()
        JarnDeckEntry.register(now)
        JarnDeckEntry.register(companion)
        assertEquals(companion, JarnDeckEntry.current)
        JarnDeckEntry.withdraw(companion)
        assertEquals(now, JarnDeckEntry.current)
        JarnDeckEntry.withdraw(now)
        assertNull(JarnDeckEntry.current)
    }
}
