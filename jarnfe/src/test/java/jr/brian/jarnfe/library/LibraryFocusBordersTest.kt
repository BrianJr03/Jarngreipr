package jr.brian.jarnfe.library

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import jr.brian.jarnfe.library.parity.BrowseParityApplication
import jr.brian.jarnfe.themes.JarnThemeRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = BrowseParityApplication::class)
class LibraryFocusBordersTest {
    @get:Rule
    val rule = createComposeRule()

    private val store get() = ApplicationProvider.getApplicationContext<BrowseParityApplication>().jarnLookStore

    @Test
    fun `the layout drawing systems decides the system border and games keep theirs`() {
        var system = true
        var game = true
        rule.setContent {
            system = rememberSystemFocusBorder()
            game = rememberGameFocusBorder()
        }
        rule.waitForIdle()
        assertEquals(true to true, system to game)

        rule.runOnIdle { store.updateDisplay { it.withSystemFocusBorder(JarnThemeRegistry.Grid.id, false) } }
        rule.waitForIdle()
        assertEquals(false to true, system to game)

        rule.runOnIdle { store.updateDisplay { it.withGameFocusBorder(JarnThemeRegistry.Grid.id, false) } }
        rule.waitForIdle()
        assertEquals(false to false, system to game)
    }

    @Test
    fun `another layout's option leaves the active layout's borders on`() {
        var system = false
        var game = false
        rule.setContent {
            system = rememberSystemFocusBorder()
            game = rememberGameFocusBorder()
        }
        rule.runOnIdle {
            store.updateDisplay {
                it.withSystemFocusBorder(JarnThemeRegistry.Carousel.id, false).withGameFocusBorder(JarnThemeRegistry.Carousel.id, false)
            }
        }
        rule.waitForIdle()
        assertEquals(true to true, system to game)
    }
}
