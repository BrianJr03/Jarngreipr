package jr.brian.jarnfe.themes

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.settings.OpenThorSettingsRow
import jr.brian.jarnfe.settings.rememberThorSettingsAvailable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** ActivityOptions writes setLaunchDisplayId under this key. */
private const val LAUNCH_DISPLAY_KEY = "android.activity.launchDisplayId"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThorSettingsTest {
    @get:Rule
    val rule = createComposeRule()

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun installThorSettings() {
        val component = ComponentName(JarnThorSettings.PACKAGE, JarnThorSettings.ACTIVITY)
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(component)
            addIntentFilterForActivity(
                component,
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_DEFAULT) },
            )
        }
    }

    @Test
    fun `the intent targets the exact Thor settings screen`() {
        val intent = JarnThorSettings.intent()
        assertEquals("com.odin.settings", intent.component?.packageName)
        assertEquals("com.ro.settings.activity.MainSettingsActivity", intent.component?.className)
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun `it is unavailable when the screen does not resolve`() {
        assertFalse(JarnThorSettings.isAvailable(app.packageManager))
    }

    @Test
    fun `it is available once the screen resolves`() {
        installThorSettings()
        assertTrue(JarnThorSettings.isAvailable(app.packageManager))
    }

    @Test
    fun `with the steps on the bottom screen it opens on the top one`() {
        assertEquals(0, JarnThorSettings.launchDisplayId(stepsOnDeck = true))
        assertEquals(0, JarnThorSettings.launchOptions(stepsOnDeck = true)?.getInt(LAUNCH_DISPLAY_KEY, -1))
    }

    @Test
    fun `on one screen it opens normally`() {
        assertNull(JarnThorSettings.launchDisplayId(stepsOnDeck = false))
        assertNull(JarnThorSettings.launchOptions(stepsOnDeck = false))
    }

    @Test
    fun `the row is hidden when the screen does not resolve`() {
        rule.setContent { JarnTheme { ThorRowIfAvailable() } }
        rule.onNodeWithText("Open Thor settings").assertDoesNotExist()
    }

    @Test
    fun `pressing the row opens Thor settings on the top screen`() {
        installThorSettings()
        rule.setContent { JarnTheme { ThorRowIfAvailable() } }
        rule.onNodeWithText("Open Thor settings").performClick()
        rule.waitForIdle()
        val started = shadowOf(app).nextStartedActivityForResult
        assertEquals(JarnThorSettings.component, started.intent.component)
        assertEquals(0, started.options?.getInt(LAUNCH_DISPLAY_KEY, -1))
    }

    @Composable
    private fun ThorRowIfAvailable() {
        if (rememberThorSettingsAvailable()) OpenThorSettingsRow(stepsOnDeck = true)
    }
}
