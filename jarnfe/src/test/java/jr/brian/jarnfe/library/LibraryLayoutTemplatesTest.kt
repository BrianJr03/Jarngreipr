package jr.brian.jarnfe.library

import jr.brian.core.model.theme.JarnThemeDecodeResult
import jr.brian.core.model.theme.JarnThemeFormat
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeShelfSpine
import jr.brian.core.model.theme.ThemeView
import jr.brian.frontend.look.JarnBrowseView
import jr.brian.jarnfe.editor.editable
import jr.brian.jarnfe.editor.editorCanOpen
import jr.brian.jarnfe.themes.JarnThemeRegistry
import jr.brian.jarnfe.themes.JarnThemeSketchKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stacks, Lanes and Card file: their picker cards, stand-in lists, and that they are pick-only. */
class LibraryLayoutTemplatesTest {

    private val box = ThemeRect(0f, 0f, 1f, 1f)
    private fun entry(id: String) = requireNotNull(JarnThemeRegistry.templates.firstOrNull { it.id == id })

    @Test
    fun `the new templates are listed with their own sketches`() {
        assertEquals(JarnThemeSketchKind.Stacks, entry(LibraryTemplateThemes.Stacks.id).sketchKind)
        assertEquals(JarnThemeSketchKind.Lanes, entry(LibraryTemplateThemes.Lanes.id).sketchKind)
        assertEquals(JarnThemeSketchKind.CardFile, entry(LibraryTemplateThemes.CardFile.id).sketchKind)
    }

    @Test
    fun `template ids are stable, since backups save them`() {
        assertEquals("template.stacks", LibraryTemplateThemes.Stacks.id)
        assertEquals("template.lanes", LibraryTemplateThemes.Lanes.id)
        assertEquals("template.card-file", LibraryTemplateThemes.CardFile.id)
    }

    @Test
    fun `an import without a sketch picks one from its systems list`() {
        val lanes = entry(LibraryTemplateThemes.Lanes.id).copy(sketch = null)
        val cardFile = entry(LibraryTemplateThemes.CardFile.id).copy(sketch = null)
        val stacks = entry(LibraryTemplateThemes.Stacks.id).copy(sketch = null)

        assertEquals(JarnThemeSketchKind.Lanes, lanes.sketchKind)
        assertEquals(JarnThemeSketchKind.CardFile, cardFile.sketchKind)
        assertEquals(JarnThemeSketchKind.Stacks, stacks.sketchKind)
    }

    @Test
    fun `stacks shows letter tabs on games only`() {
        val views = LibraryTemplateThemes.Stacks.spec.views
        assertEquals(false, (views.systems?.primary as ThemePrimary.Shelf).spine?.letterTabs)
        assertEquals(true, (views.games?.primary as ThemePrimary.Shelf).spine?.letterTabs)
    }

    @Test
    fun `stand-in lists are the nearest existing ones`() {
        assertTrue(ThemePrimary.Lanes(box).drawnAs() is ThemePrimary.Shelf)
        assertTrue(ThemePrimary.Drum(box).drawnAs() is ThemePrimary.Grid)
        val stacks = ThemePrimary.Shelf(box, spine = ThemeShelfSpine())
        assertEquals(stacks, stacks.drawnAs())
        assertEquals(box, ThemePrimary.Drum(box).drawnAs().box)
    }

    @Test
    fun `browse settings follow the stand-in list`() {
        assertEquals(JarnBrowseView.Carousel, entry(LibraryTemplateThemes.Lanes.id).browseView(ThemeView.Games))
        assertEquals(JarnBrowseView.Grid, entry(LibraryTemplateThemes.CardFile.id).browseView(ThemeView.Games))
        assertEquals(JarnBrowseView.Carousel, entry(LibraryTemplateThemes.Stacks.id).browseView(ThemeView.Games))
    }

    @Test
    fun `the new layouts can be picked but not opened in the editor`() {
        listOf(LibraryTemplateThemes.Stacks, LibraryTemplateThemes.Lanes, LibraryTemplateThemes.CardFile).forEach {
            assertFalse(it.id, entry(it.id).editorCanOpen)
        }
        listOf(LibraryTemplateThemes.BigShelf, LibraryTemplateThemes.CoverGrid, LibraryTemplateThemes.ListWithArt).forEach {
            assertTrue(it.id, entry(it.id).editorCanOpen)
        }
        assertTrue(JarnThemeRegistry.Grid.editorCanOpen)
        assertFalse(ThemePrimary.Shelf(box, spine = ThemeShelfSpine()).editable)
        assertTrue(ThemePrimary.Shelf(box).editable)
    }

    @Test
    fun `every template survives a write and read, at the schema it needs`() {
        LibraryTemplateThemes.All.forEach { template ->
            val result = JarnThemeFormat.decode(JarnThemeFormat.encode(template.spec))
            assertTrue(template.id, result is JarnThemeDecodeResult.Decoded)
            val spec = (result as JarnThemeDecodeResult.Decoded).spec
            assertNotNull(template.id, spec.views.systems)
            assertEquals(template.id, template.spec.copy(schema = template.spec.minSchema), spec)
        }
        assertEquals(2, LibraryTemplateThemes.Lanes.spec.minSchema)
        assertEquals(2, LibraryTemplateThemes.CardFile.spec.minSchema)
        assertEquals(1, LibraryTemplateThemes.Stacks.spec.minSchema)
    }
}
