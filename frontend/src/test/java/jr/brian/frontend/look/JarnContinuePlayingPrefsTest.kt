package jr.brian.frontend.look

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnContinuePlayingPrefsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `Continue Playing starts large and each choice survives a restart`() {
        assertEquals(JarnContinuePlaying.Large, JarnLookStore(context).display.continuePlaying)

        JarnContinuePlaying.entries.forEach { choice ->
            JarnLookStore(context).updateDisplay { it.copy(continuePlaying = choice) }
            assertEquals(choice, JarnLookStore(context).display.continuePlaying)
        }
    }

    @Test
    fun `an unknown stored id reads as large`() {
        context.getSharedPreferences("jarnfe_look_prefs", 0).edit().putString("continue_playing", "huge").commit()

        assertEquals(JarnContinuePlaying.Large, JarnLookStore(context).display.continuePlaying)
    }
}
