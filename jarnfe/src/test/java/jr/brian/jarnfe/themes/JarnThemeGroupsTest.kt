package jr.brian.jarnfe.themes

import jr.brian.core.model.theme.JarnThemeFormat
import jr.brian.frontend.look.themes.EsdeImportRecord
import jr.brian.frontend.look.themes.EsdeThemeStamp
import jr.brian.frontend.look.themes.writeEsdeImportRecord
import jr.brian.jarnfe.library.LibraryBuiltInTheme
import jr.brian.jarnfe.library.LibraryBuiltInThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JarnThemeGroupsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun entry(id: String, kind: JarnThemeKind = JarnThemeKind.Imported, fromEsde: Boolean = false) =
        JarnThemeEntry(id = id, kind = kind, theme = LibraryBuiltInTheme(LibraryBuiltInThemes.Grid.spec), fromEsde = fromEsde)

    @Test
    fun `only imports from ES-DE leave the main grid, in their order`() {
        val saved = JarnThemeChoice(entry("b-esde", fromEsde = true))
        val installed = JarnThemeRegistry.builtIns +
            listOf(entry("a-esde", fromEsde = true), entry("file"), saved.layout, entry("made", JarnThemeKind.User))
        val groups = jarnThemeOptions(saved, installed).grouped()
        assertEquals(listOf("builtin-grid", "builtin-carousel", "file", "made"), groups.main.map { it.key })
        assertEquals(listOf("a-esde", "b-esde"), groups.esde.map { it.key })
        assertEquals(groups.main + groups.esde, groups.ordered)
        assertTrue(groups.activeFromEsde)
    }

    @Test
    fun `a built-in active layout keeps the group closed`() {
        val installed = JarnThemeRegistry.builtIns + entry("esde", fromEsde = true)
        assertFalse(jarnThemeOptions(JarnThemeChoice(JarnThemeRegistry.Grid), installed).grouped().activeFromEsde)
    }

    @Test
    fun `an import with an ES-DE record reads as from ES-DE and a theme file does not`() {
        listOf("esde", "file").forEach { id ->
            File(temp.root, id).apply { mkdirs() }.resolve("theme.json")
                .writeText(JarnThemeFormat.encode(LibraryBuiltInThemes.Grid.spec))
        }
        writeEsdeImportRecord(File(temp.root, "esde"), EsdeImportRecord(sourceFolder = "/esde/themes/x", stamp = EsdeThemeStamp(0L)))
        val read = readImportedThemes(temp.root).associateBy { it.id }
        assertTrue(read.getValue("esde").fromEsde)
        assertFalse(read.getValue("file").fromEsde)
    }
}
