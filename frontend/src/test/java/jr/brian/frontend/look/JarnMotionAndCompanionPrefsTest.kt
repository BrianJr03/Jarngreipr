package jr.brian.frontend.look

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnMotionAndCompanionPrefsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `idle motion starts on and off survives a restart`() {
        assertTrue(JarnLookStore(context).display.idleMotion)

        JarnLookStore(context).updateDisplay { it.copy(idleMotion = false) }

        assertFalse(JarnLookStore(context).display.idleMotion)
    }

    @Test
    fun `layout companion starts off and on survives a restart`() {
        assertFalse(JarnLookStore(context).display.layoutCompanion)

        JarnLookStore(context).updateDisplay { it.copy(layoutCompanion = true) }

        assertTrue(JarnLookStore(context).display.layoutCompanion)
    }
}
