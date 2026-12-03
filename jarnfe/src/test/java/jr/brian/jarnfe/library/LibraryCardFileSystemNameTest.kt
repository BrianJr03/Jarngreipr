package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import jr.brian.core.ui.theme.JarnTheme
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
 * The Card File systems panel shows the whole system name: it runs to the box's edge (there is no
 * rail on Systems) and the name shrinks from 32sp to 24sp, then wraps, rather than being cut.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryCardFileSystemNameTest {
    @get:Rule
    val rule = createComposeRule()

    /** The Thor's top screen: 1920px wide at 369 dpi, and the Card File systems box at 0.94 of it. */
    private val thorDensity = 369f / 160f
    private val thorSystemsBox = 0.94f * 1920f / thorDensity

    @Test
    fun `the systems panel has no rail and runs to the box's edge`() {
        val layout = cardFileLayout(thorSystemsBox, 241f)
        val side = cardFileSide(thorSystemsBox, layout, rail = false)
        assertNull(side.rail)
        assertEquals(thorSystemsBox - layout.sideLeft, side.panel!!.width, 0.01f)
        assertTrue("panel ${side.panel!!.width}dp", side.panel!!.width > 280f)
    }

    @Test
    fun `the name shrinks before it wraps, and wraps before it is cut`() {
        assertEquals(CardFileNameFit(32, 1), cardFileNameFit { true })
        assertEquals(CardFileNameFit(27, 1), cardFileNameFit { it <= 27 })
        assertEquals(CardFileNameFit(24, 2), cardFileNameFit { false })
    }

    @Test
    fun `long system names fit the Thor panel without an ellipsis`() {
        val panelWidth = cardFileSide(thorSystemsBox, cardFileLayout(thorSystemsBox, 241f), rail = false).panel!!.width
        val widthPx = (panelWidth * thorDensity).toInt()
        val results = mutableMapOf<String, Pair<CardFileNameFit, Boolean>>()
        rule.setContent {
            JarnTheme {
                CompositionLocalProvider(LocalDensity provides Density(thorDensity)) {
                    val measurer = rememberTextMeasurer()
                    listOf("Nintendo GameCube", "Nintendo Entertainment System").forEach { name ->
                        val fit = rememberCardFileNameFit(name, widthPx, measurer)
                        val layout = measurer.measure(
                            text = name,
                            style = cardFileNameStyle(fit.size),
                            maxLines = fit.maxLines,
                            constraints = Constraints(maxWidth = widthPx),
                        )
                        results[name] = fit to layout.hasVisualOverflow
                    }
                }
            }
        }
        rule.waitForIdle()
        listOf("Nintendo GameCube", "Nintendo Entertainment System").forEach { name ->
            val (fit, overflow) = results.getValue(name)
            assertFalse("$name at ${fit.size}sp on ${fit.maxLines} lines is cut at ${panelWidth}dp", overflow)
        }
        assertEquals(1, results.getValue("Nintendo GameCube").first.maxLines)
    }
}
