package jr.brian.jarnfe.spotlight

import androidx.compose.ui.graphics.Color
import jr.brian.core.ui.theme.jarnBlend
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.frontend.library.art.LibraryGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotlightWashTest {
    private val palette = SpotlightPalette(
        focus = Color(0xFFE8A33D),
        textHigh = Color(0xFFF5F1EA),
        raised = Color(0xFF2A2622),
        artScrim = Color(0xB3000000),
    )

    @Test
    fun `a black icon gets the raised wash and a plate`() {
        val wash = spotlightWashFor(Color.Black, palette)
        assertTrue(wash.platedIcon)
        assertEquals(palette.raised.copy(alpha = SPOTLIGHT_WASH_ALPHA), wash.wash)
    }

    @Test
    fun `no colour is treated like a dark icon`() {
        assertTrue(spotlightWashFor(null, palette).platedIcon)
    }

    @Test
    fun `a white icon is capped and keeps body text readable`() {
        val wash = spotlightWashFor(Color.White, palette)
        assertFalse(wash.platedIcon)
        assertEquals(SPOTLIGHT_WASH_ALPHA, wash.wash.alpha, 0.001f)
        val behind = jarnBlend(palette.artScrim, jarnBlend(wash.wash, Color.Black))
        assertTrue(jarnContrastRatio(palette.textHigh, behind) >= 4.5)
    }

    @Test
    fun `a mid grey icon keeps a readable accent`() {
        val wash = spotlightWashFor(Color(0xFF808080), palette)
        assertFalse(wash.platedIcon)
        val behind = jarnBlend(palette.artScrim, jarnBlend(wash.wash, Color.Black))
        assertTrue(jarnContrastRatio(wash.accent, behind) >= 3.0)
    }

    @Test
    fun `a focus colour that would not read falls back to body text`() {
        val dim = palette.copy(focus = Color(0xFF151515))
        assertEquals(dim.textHigh, spotlightWashFor(Color(0xFF808080), dim).accent)
        assertEquals(dim.textHigh, spotlightAccent(dim))
        assertEquals(palette.focus, spotlightAccent(palette))
    }

    @Test
    fun `the average skips transparent pixels`() {
        val red = 0xFFFF0000.toInt()
        val blue = 0xFF0000FF.toInt()
        val clear = 0x00FFFFFF
        assertEquals(Color(red = 127, green = 0, blue = 127), spotlightAverageColor(intArrayOf(red, blue, clear, clear)))
        assertNull(spotlightAverageColor(intArrayOf(clear)))
    }

    @Test
    fun `a pin finds its library game by system and path, then file name`() {
        fun game(id: Long, system: String, relative: String, absolute: String? = null) = LibraryGame(
            id = id, key = "1:$system:$relative", systemId = system, title = "g$id", relativePath = relative,
            absolutePath = absolute, isFavorite = false, playCount = 0, lastPlayed = null,
        )
        val games = listOf(
            game(1, "snes", "./mario.sfc", "/roms/snes/mario.sfc"),
            game(2, "nes", "mario.sfc"),
            game(3, "snes", "sub/zelda.sfc"),
        )
        fun pin(system: String, path: String) = SpotlightItem.Game("$system/$path", "t", system, path)
        assertEquals(1L, spotlightLibraryMatch(pin("snes", "/roms/snes/mario.sfc"), games)?.id)
        assertEquals(1L, spotlightLibraryMatch(pin("SNES", "mario.sfc"), games)?.id)
        assertEquals(2L, spotlightLibraryMatch(pin("nes", "./mario.sfc"), games)?.id)
        assertEquals(3L, spotlightLibraryMatch(pin("snes", "/sdcard/zelda.sfc"), games)?.id)
        assertNull(spotlightLibraryMatch(pin("gba", "mario.sfc"), games))
    }
}
