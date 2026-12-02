package jr.brian.jarnfe.canvas

import jr.brian.home.canvas.model.CanvasItem
import jr.brian.jarnfe.spotlight.SpotlightItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasSpotlightTest {
    private val page = JarnCanvasPage(
        index = 0,
        kind = JarnCanvasPageKind.Canvas,
        apps = mapOf("com.tube" to JarnCanvasApp("com.tube", "Tube")),
    )
    private val tile = CanvasItem.AppItem("t1", "com.tube")

    @After
    fun closeFolder() {
        CanvasFolderSpotlight.close()
    }

    @Test
    fun `with no folder open the board's tile previews`() {
        assertEquals(SpotlightItem.App("com.tube", "Tube"), canvasSpotlightItem(null, page, tile))
    }

    @Test
    fun `an app focused in a folder wins over the board`() {
        val folderApp = SpotlightItem.App("com.maps", "Maps")
        assertEquals(folderApp, canvasSpotlightItem(folderApp, page, tile))
    }

    @Test
    fun `an open folder with nothing focused previews nothing`() {
        assertEquals(SpotlightItem.None, canvasSpotlightItem(SpotlightItem.None, page, tile))
    }

    @Test
    fun `closing the folder hands Spotlight back to the board`() {
        CanvasFolderSpotlight.show(SpotlightItem.App("com.maps", "Maps"))
        CanvasFolderSpotlight.close()
        assertNull(CanvasFolderSpotlight.item)
    }
}
