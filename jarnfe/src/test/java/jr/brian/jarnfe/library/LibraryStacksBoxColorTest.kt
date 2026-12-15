package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.ThemeView
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.jarnfe.themes.activeTheme
import jr.brian.jarnfe.themes.resolveJarnThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private val Red = JarnBoxColor(0xFFC0392B.toInt())
private val Pale = JarnBoxColor(0xFFF2E6C9.toInt(), darkText = true)

class LibraryStacksBoxColorTest {
    private val auto = StacksSpineColors(body = Color(0xFF2E2A86), band = Color(0xFF123456), title = Color.White)

    @Test
    fun `a custom colour changes the body and title only, never the band`() {
        val custom = auto.withBoxColor(Pale)

        assertEquals(Color(Pale.argb), custom.body)
        assertEquals(JarnCaseDark, custom.title)
        assertEquals(auto.band, custom.band)
        assertEquals(JarnCaseLight, auto.withBoxColor(Red).title)
    }

    @Test
    fun `no custom colour keeps the automatic colours`() {
        assertSame(auto, auto.withBoxColor(null))
    }

    @Test
    fun `a game's colour wins over its system's, which wins over automatic`() {
        val colors = JarnBoxColors(games = mapOf("snes-1" to Pale), systems = mapOf("snes" to Red))

        assertEquals(Pale, colors.forItem(JarnLibraryGame("snes-1", "snes", "One")))
        assertEquals(Red, colors.forItem(JarnLibraryGame("snes-2", "snes", "Two")))
        assertEquals(Red, colors.forItem(JarnLibrarySystem("snes", "Super Nintendo", gameCount = 2)))
        assertNull(colors.forItem(JarnLibraryGame("gba-1", "gba", "Three")))
        assertNull(colors.forItem("not a library item"))
    }

    @Test
    fun `a system's assigned preset colours its own spine and all its games' unless they have their own`() {
        val navy = StacksBoxPreset.Navy.picked()
        val colors = JarnBoxColors(games = mapOf("snes-1" to Pale), assigned = mapOf("snes" to navy, "gba" to navy))
            .withSystem("gba", Red)

        assertEquals(navy, colors.forItem(JarnLibrarySystem("snes", "Super Nintendo", gameCount = 2)))
        assertEquals(navy, colors.forItem(JarnLibraryGame("snes-2", "snes", "Two")))
        assertEquals(Pale, colors.forItem(JarnLibraryGame("snes-1", "snes", "One")))
        assertEquals(Red, colors.forItem(JarnLibraryGame("gba-1", "gba", "Three")))
        assertEquals(JarnCaseLight, auto.withBoxColor(colors.forItem(JarnLibraryGame("snes-2", "snes", "Two"))).title)
    }

    @Test
    fun `a shelf's systems are its own and its games', each once, in order`() {
        val systems = listOf(JarnLibrarySystem("snes", "Super Nintendo", gameCount = 1), JarnLibrarySystem("gba", "Game Boy Advance", gameCount = 1))
        val items = listOf(JarnLibraryGame("n64-1", "n64", "One"), JarnLibraryGame("snes-1", "snes", "Two"))

        assertEquals(listOf("snes", "gba", "n64"), stacksSystemIds(systems, items))
    }

    @Test
    fun `box colours show only while a view draws Stacks`() {
        val layout = JarnDisplayPrefs(systemView = JarnBrowseView.SameAsLayout, gameView = JarnBrowseView.SameAsLayout)
        val stacks = resolveJarnThemeChoice("template.stacks", layout).activeTheme()
        assertTrue(stacks.showsStacks(ThemeView.Games))
        assertTrue(stacks.showsStacks(ThemeView.Systems, ThemeView.Games))

        val gridGames = resolveJarnThemeChoice("template.stacks", layout.copy(gameView = JarnBrowseView.Grid)).activeTheme()
        assertFalse(gridGames.showsStacks(ThemeView.Games))

        val grid = resolveJarnThemeChoice("builtin-grid", layout).activeTheme()
        assertFalse(grid.showsStacks(ThemeView.Systems, ThemeView.Games))
    }
}
