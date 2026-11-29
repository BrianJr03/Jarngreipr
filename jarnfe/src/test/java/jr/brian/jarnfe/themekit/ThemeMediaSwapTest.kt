package jr.brian.jarnfe.themekit

import jr.brian.core.model.MediaKind
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemePicture
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.JarnLibrarySystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeMediaSwapTest {
    private val snes = JarnLibrarySystem(id = "snes", title = "Super Nintendo", gameCount = 2, favoriteCount = 0)
    private val nes = JarnLibrarySystem(id = "nes", title = "Nintendo", gameCount = 1, favoriteCount = 0)
    private val chrono = FocusedItem.Game(JarnLibraryGame(id = "ct", systemId = "snes", title = "Chrono Trigger"), snes)
    private val mana = FocusedItem.Game(JarnLibraryGame(id = "som", systemId = "snes", title = "Secret of Mana"), snes)
    private val zelda = FocusedItem.Game(JarnLibraryGame(id = "z", systemId = "nes", title = "Zelda"), nes)

    private val fanart = ThemePicture.GameMedia(MediaKind.Fanart)
    private val logo = ThemePicture.SystemArt(SystemArtKind.Logo)
    private val frame = ThemePicture.File("frame.png")
    private val sources = listOf(fanart, logo, frame)

    private fun decor(live: FocusedItem, settled: FocusedItem, mediaFor: String? = settled.game?.id) =
        ThemeDecorFocus(live, settled, ThemeFocusMedia(mediaFor))

    @Test
    fun `settled on the focused game with its media every source draws`() {
        assertEquals(sources, decor(chrono, chrono).currentSources { sources })
        assertEquals(chrono.game, decor(chrono, chrono).currentGame)
    }

    @Test
    fun `focus moved to another game drops the previous game's media and video`() {
        val moved = decor(live = mana, settled = chrono)
        assertEquals(listOf(logo, frame), moved.currentSources { sources })
        assertNull(moved.currentGame)
    }

    @Test
    fun `game media waits for the settled game's own media`() {
        assertEquals(listOf(logo, frame), decor(mana, mana, mediaFor = "ct").currentSources { sources })
        assertEquals(listOf(logo, frame), decor(mana, mana, mediaFor = null).currentSources { sources })
    }

    @Test
    fun `a system change drops the previous system's art too`() {
        assertEquals(listOf(frame), decor(live = zelda, settled = chrono).currentSources { sources })
    }

    @Test
    fun `a per-system file for the previous system never shows`() {
        val perSystem = { id: String? -> listOfNotNull(id?.let { ThemePicture.File("$it.png") }) + frame }
        assertTrue(decor(live = zelda, settled = chrono).currentSources(perSystem).isEmpty())
        assertEquals(perSystem("snes"), decor(live = mana, settled = chrono).currentSources(perSystem))
    }
}
