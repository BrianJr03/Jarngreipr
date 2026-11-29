package jr.brian.jarnfe.settings

import jr.brian.core.model.theme.ThemeView
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.JarnLibrarySystem
import jr.brian.jarnfe.library.previewShelfAroundFirst
import jr.brian.jarnfe.themekit.FocusedItem
import org.junit.Assert.assertEquals
import org.junit.Test

class JarnTemplatePreviewItemsTest {
    private val snes = JarnLibrarySystem(id = "snes", title = "Super Nintendo", gameCount = 1, favoriteCount = 0)
    private val game = JarnLibraryGame(id = "g1", systemId = "snes", title = "Chrono Trigger")

    @Test
    fun `the preview focuses the first item with its system`() {
        val items = JarnTemplatePreviewItems(listOf(snes), listOf(game))
        assertEquals(FocusedItem.System(snes), items.focused(ThemeView.Systems))
        assertEquals(FocusedItem.Game(game, snes), items.focused(ThemeView.Games))
    }

    @Test
    fun `the systems view focuses the system the games view shows`() {
        val xbox = snes.copy(id = "xbox360", title = "Xbox 360")
        val n64 = snes.copy(id = "n64", title = "Nintendo 64")
        val gc = snes.copy(id = "gc", title = "GameCube")
        val beetle = game.copy(id = "g2", systemId = "n64", title = "Beetle Adventure Racing!")
        val items = JarnTemplatePreviewItems(listOf(xbox, n64, gc), listOf(beetle))
        assertEquals(listOf(n64, gc, xbox), items.systems)
        assertEquals(FocusedItem.System(n64), items.focused(ThemeView.Systems))
        assertEquals(FocusedItem.Game(beetle, n64), items.focused(ThemeView.Games))
    }

    @Test
    fun `with no games the systems keep their order`() {
        val xbox = snes.copy(id = "xbox360", title = "Xbox 360")
        assertEquals(listOf(xbox, snes), JarnTemplatePreviewItems(listOf(xbox, snes), emptyList()).systems)
    }

    @Test
    fun `the preview shelf centers the focused first item`() {
        assertEquals(listOf(6, 7, 1, 2, 3), previewShelfAroundFirst(listOf(1, 2, 3, 4, 5, 6, 7)))
        assertEquals(listOf(3, 1, 2), previewShelfAroundFirst(listOf(1, 2, 3)))
        assertEquals(listOf(1), previewShelfAroundFirst(listOf(1)))
        assertEquals(emptyList<Int>(), previewShelfAroundFirst(emptyList<Int>()))
    }

    @Test
    fun `an empty library focuses nothing`() {
        val items = JarnTemplatePreviewItems(emptyList(), emptyList())
        assertEquals(FocusedItem.None, items.focused(ThemeView.Systems))
        assertEquals(FocusedItem.None, items.focused(ThemeView.Games))
    }
}
