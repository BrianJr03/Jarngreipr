package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themes.EsdeThemeFit
import jr.brian.jarnfe.themes.JarnEsdePreviewFit
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnSettingsPreviewFitTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private fun string(id: Int) = context.getString(id)

    @After
    fun clear() {
        JarnEsdePreviewFit.fit = null
    }

    private fun show() {
        rule.setContent { JarnTheme { JarnSettingsPreviewHeading() } }
        rule.waitForIdle()
    }

    private fun assertNoBadge() {
        EsdeFitLevel.entries.forEach { rule.onAllNodesWithText(string(it.word)).assertCountEquals(0) }
    }

    @Test
    fun `the heading shows the previewed theme's badge and came over line`() {
        JarnEsdePreviewFit.fit = EsdeThemeFit(26, 37)
        show()
        rule.onNodeWithText(string(R.string.jarnfe_settings_preview_title)).assertIsDisplayed()
        rule.onNodeWithText(string(EsdeFitLevel.Partial.word)).assertIsDisplayed()
        rule.onNodeWithContentDescription(string(EsdeFitLevel.Partial.description)).assertIsDisplayed()
        rule.onNodeWithText("26 of 37 came over, some need a fix").assertIsDisplayed()
    }

    @Test
    fun `the badge follows the previewed theme's level`() {
        JarnEsdePreviewFit.fit = EsdeThemeFit(37, 37)
        show()
        rule.onNodeWithText(string(EsdeFitLevel.Good.word)).assertIsDisplayed()

        JarnEsdePreviewFit.fit = EsdeThemeFit(13, 22)
        rule.waitForIdle()
        rule.onNodeWithText(string(EsdeFitLevel.Poor.word)).assertIsDisplayed()
        rule.onAllNodesWithText(string(EsdeFitLevel.Good.word)).assertCountEquals(0)
    }

    @Test
    fun `no previewed ES-DE theme shows no badge`() {
        show()
        rule.onNodeWithText(string(R.string.jarnfe_settings_preview_title)).assertIsDisplayed()
        assertNoBadge()
    }

    @Test
    fun `a theme with no parts to count shows no badge`() {
        JarnEsdePreviewFit.fit = EsdeThemeFit(0, 0)
        show()
        assertNoBadge()
    }

    @Test
    fun `the badge goes when the preview stops being an ES-DE theme`() {
        JarnEsdePreviewFit.fit = EsdeThemeFit(26, 37)
        show()
        JarnEsdePreviewFit.fit = null
        rule.waitForIdle()
        assertNoBadge()
    }
}
