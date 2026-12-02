package jr.brian.jarnfe.spotlight

import jr.brian.frontend.look.JarnSpotlightPreview
import jr.brian.jarnfe.settings.next
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotlightVideoTest {
    private val plays = SpotlightVideoGate(
        preview = JarnSpotlightPreview.Video,
        showing = true,
        settling = false,
        batterySaverOn = false,
        gameInFront = false,
    )
    private val mario = SpotlightItem.Game("k1", "Mario", "snes", "/roms/mario.sfc")
    private val zelda = SpotlightItem.Game("k2", "Zelda", "snes", "/roms/zelda.sfc")

    @Test
    fun `plays a muted preview while Spotlight shows a settled game`() {
        assertTrue(plays.plays())
    }

    @Test
    fun `art only never plays`() {
        assertFalse(plays.copy(preview = JarnSpotlightPreview.Art).plays())
    }

    @Test
    fun `battery saver, a running game or a hidden Spotlight stop it`() {
        assertFalse(plays.copy(batterySaverOn = true).plays())
        assertFalse(plays.copy(gameInFront = true).plays())
        assertFalse(plays.copy(showing = false).plays())
    }

    @Test
    fun `nothing plays during the settle`() {
        assertFalse(plays.copy(settling = true).plays())
    }

    @Test
    fun `settling only while focus points at an item Spotlight has not followed yet`() {
        assertTrue(spotlightSettling(raw = zelda, settled = mario))
        assertTrue(spotlightSettling(raw = mario, settled = SpotlightItem.None))
        assertFalse(spotlightSettling(raw = mario, settled = mario))
        assertFalse(spotlightSettling(raw = SpotlightItem.None, settled = mario))
    }

    @Test
    fun `Spotlight owns the preview while it shows and the screens take it back after`() {
        assertFalse(jarnScreensOwnPreview(spotlightShowing = true))
        assertTrue(jarnScreensOwnPreview(spotlightShowing = false))
    }

    @Test
    fun `the setting row cycles between video and art`() {
        assertEquals(JarnSpotlightPreview.Art, JarnSpotlightPreview.Video.next())
        assertEquals(JarnSpotlightPreview.Video, JarnSpotlightPreview.Art.next())
    }
}
