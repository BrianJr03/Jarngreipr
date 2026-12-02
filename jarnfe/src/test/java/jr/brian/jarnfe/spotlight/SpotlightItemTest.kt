package jr.brian.jarnfe.spotlight

import jr.brian.home.canvas.model.CanvasItem
import jr.brian.jarnfe.canvas.JarnCanvasApp
import jr.brian.jarnfe.canvas.JarnCanvasPage
import jr.brian.jarnfe.canvas.JarnCanvasPageKind
import jr.brian.jarnfe.canvas.JarnCanvasRom
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotlightItemTest {
    private val rom = JarnCanvasRom(key = "snes/mario.sfc", title = "Mario", systemName = "snes", path = "mario.sfc", artPath = "/art.png")
    private val page = JarnCanvasPage(
        index = 0,
        kind = JarnCanvasPageKind.Canvas,
        apps = mapOf("com.tube" to JarnCanvasApp("com.tube", "Tube")),
        roms = mapOf(rom.key to rom),
    )

    @After
    fun clearBoard() {
        DeckFocusBoard.clear(DeckFocusSource.Canvas)
        DeckFocusBoard.clear(DeckFocusSource.Apps)
    }

    @Test
    fun `an app tile previews its app`() {
        val item = spotlightItemFor(CanvasItem.AppItem("t1", "com.tube"), page)
        assertEquals(SpotlightItem.App("com.tube", "Tube"), item)
    }

    @Test
    fun `a game tile previews its game`() {
        val item = spotlightItemFor(CanvasItem.RomItem("t2", rom.key), page)
        assertEquals(SpotlightItem.Game(rom.key, "Mario", "snes", "mario.sfc", "/art.png"), item)
    }

    @Test
    fun `a tile whose app or game is missing previews nothing`() {
        assertEquals(SpotlightItem.None, spotlightItemFor(CanvasItem.AppItem("t1", "gone"), page))
        assertEquals(SpotlightItem.None, spotlightItemFor(CanvasItem.RomItem("t2", "gone"), page))
        assertEquals(SpotlightItem.None, spotlightItemFor(CanvasItem.AppItem("t1", "com.tube"), null))
    }

    @Test
    fun `widgets, folders, feeds and empty space preview nothing`() {
        assertEquals(SpotlightItem.None, spotlightItemFor(CanvasItem.WidgetItem("w", 3), page))
        assertEquals(SpotlightItem.None, spotlightItemFor(CanvasItem.FolderItem("f", "folder"), page))
        assertEquals(SpotlightItem.None, spotlightItemFor(CanvasItem.RssLauncherItem("r"), page))
        assertEquals(SpotlightItem.None, spotlightItemFor(null, page))
    }

    @Test
    fun `hidden apps are never previewed`() {
        val app = SpotlightItem.App("com.secret", "Secret")
        assertEquals(SpotlightItem.None, app.withoutHidden { it == "com.secret" })
        assertEquals(app, app.withoutHidden { false })
        val game = SpotlightItem.Game("k", "t", "s", "p")
        assertEquals(game, game.withoutHidden { true })
    }

    @Test
    fun `a tab only clears its own focus`() {
        val app = SpotlightItem.App("com.tube", "Tube")
        DeckFocusBoard.publish(DeckFocusSource.Apps, app)
        DeckFocusBoard.clear(DeckFocusSource.Canvas)
        assertEquals(DeckFocus(DeckFocusSource.Apps, app), DeckFocusBoard.focus)
        DeckFocusBoard.clear(DeckFocusSource.Apps)
        assertNull(DeckFocusBoard.focus)
    }
}
