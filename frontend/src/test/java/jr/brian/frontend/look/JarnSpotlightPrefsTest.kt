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
class JarnSpotlightPrefsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `Spotlight starts on and off survives a restart`() {
        assertTrue(JarnLookStore(context).display.spotlightVisible)

        JarnLookStore(context).updateDisplay { it.copy(spotlightVisible = false) }

        assertFalse(JarnLookStore(context).display.spotlightVisible)
    }

    @Test
    fun `game previews start as video and art only survives a restart`() {
        assertEquals(JarnSpotlightPreview.Video, JarnLookStore(context).display.spotlightPreview)

        JarnLookStore(context).updateDisplay { it.copy(spotlightPreview = JarnSpotlightPreview.Art) }

        assertEquals(JarnSpotlightPreview.Art, JarnLookStore(context).display.spotlightPreview)
    }

    @Test
    fun `details start shown and the art view survives a restart`() {
        assertFalse(JarnLookStore(context).display.spotlightArtView)

        JarnLookStore(context).updateDisplay { it.copy(spotlightArtView = true) }

        assertTrue(JarnLookStore(context).display.spotlightArtView)
    }
}
