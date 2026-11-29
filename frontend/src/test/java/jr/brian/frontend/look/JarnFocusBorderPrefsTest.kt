package jr.brian.frontend.look

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnFocusBorderPrefsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `every layout starts with both borders on`() {
        val display = JarnLookStore(context).display
        assertTrue(display.systemFocusBorder("builtin-grid"))
        assertTrue(display.gameFocusBorder("builtin-grid"))
    }

    @Test
    fun `each border is saved per layout and survives a restart`() {
        JarnLookStore(context).updateDisplay {
            it.withSystemFocusBorder("builtin-grid", false).withGameFocusBorder("builtin-carousel", false)
        }
        val display = JarnLookStore(context).display
        assertFalse(display.systemFocusBorder("builtin-grid"))
        assertTrue(display.gameFocusBorder("builtin-grid"))
        assertTrue(display.systemFocusBorder("builtin-carousel"))
        assertFalse(display.gameFocusBorder("builtin-carousel"))

        JarnLookStore(context).updateDisplay { it.withSystemFocusBorder("builtin-grid", true) }
        assertTrue(JarnLookStore(context).display.systemFocusBorder("builtin-grid"))
    }

    @Test
    fun `forgetting a layout turns both its borders back on`() {
        val off = JarnDisplayPrefs()
            .withSystemFocusBorder("user-1", false)
            .withGameFocusBorder("user-1", false)
            .withGameFocusBorder("user-2", false)
        val forgotten = off.withoutLayout("user-1")
        assertEquals(emptySet<String>(), forgotten.systemFocusBorderOff)
        assertEquals(setOf("user-2"), forgotten.gameFocusBorderOff)
    }
}
