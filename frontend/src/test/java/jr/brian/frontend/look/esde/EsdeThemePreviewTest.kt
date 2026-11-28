package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.JarnThemeDecodeResult
import jr.brian.core.model.theme.JarnThemeFormat
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColors
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.systems.SystemDef
import jr.brian.frontend.look.themes.themeFilePaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeThemePreviewTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val catalog = StubSystemCatalog(SystemDef("nes", "NES"), SystemDef("snes", "SNES"), SystemDef("n64", "N64"))

    private val options = EsdeTranslateOptions(
        fallbackColors = ThemeColors(
            bg = ThemeColor(0xFF000000.toInt()), surface = ThemeColor(0xFF111111.toInt()),
            raised = ThemeColor(0xFF222222.toInt()), textHigh = ThemeColor(0xFFFFFFFF.toInt()),
            textMid = ThemeColor(0xFFDDDDDD.toInt()), textLow = ThemeColor(0xFFBBBBBB.toInt()),
            accent = ThemeColor(0xFFFF8800.toInt()), danger = ThemeColor(0xFFFF4444.toInt()),
            success = ThemeColor(0xFF44FF44.toInt()),
        ),
        fallbackName = "Imported",
        systemsTopClear = 0.2f,
    )

    private fun snapshot(dir: File) = dir.walk().map { it.path to it.lastModified() }.toList()

    @Test
    fun `a preview writes nothing to Jarn's themes or to ES-DE`() {
        val themes = temp.newFolder("themes")
        val importer = EsdeThemeImport(themes, EsdeImportFallback.readable(JarnLooks.Forge, catalog))
        EsdeSyntheticTheme.entries.filter { it != EsdeSyntheticTheme.LegacyFormat }.forEach { theme ->
            val source = theme.install(temp.newFolder())
            val before = snapshot(source)
            val read = importer.translate(source, theme.systems, theme.selection, options) as EsdeReadOutcome.Read
            importer.preview(read)
            assertEquals(theme.name, before, snapshot(source))
        }
        assertEquals(listOf(themes.path), themes.walk().map { it.path }.toList())
    }

    @Test
    fun `a legacy theme reads as legacy without a preview`() {
        val source = EsdeSyntheticTheme.LegacyFormat.install(temp.newFolder())
        val read = EsdeThemeImport(temp.newFolder()).translate(source, EsdeFixtureSystems, EsdeThemeSelection(), options)
        assertEquals(EsdeReadOutcome.Legacy, read)
    }

    @Test
    fun `a preview matches the import, with its files named in the ES-DE folder`() {
        EsdeSyntheticTheme.entries.filter { it != EsdeSyntheticTheme.LegacyFormat }.forEach { theme ->
            val importer = EsdeThemeImport(temp.newFolder(), EsdeImportFallback.readable(JarnLooks.Forge, catalog))
            val source = theme.install(temp.newFolder())
            val read = importer.translate(source, theme.systems, theme.selection, options) as EsdeReadOutcome.Read
            val preview = importer.preview(read)
            val imported = importer.run(source, theme.systems, theme.selection, options) as EsdeImportOutcome.Imported
            val installed = JarnThemeFormat.decode(File(imported.folder, "theme.json").readText())
                as JarnThemeDecodeResult.Decoded

            assertEquals(theme.name, installed.spec.tokens.colors, preview.spec.tokens.colors)
            assertEquals(theme.name, installed.spec.views, preview.spec.views)
            assertEquals(theme.name, installed.spec.meta.followsLook, preview.spec.meta.followsLook)
            assertEquals(theme.name, installed.spec.systemArt.keys, preview.spec.systemArt.keys)
            assertEquals(theme.name, imported.report, preview.report)
            themeFilePaths(preview.spec).forEach { path -> assertTrue("$theme: $path", File(source, path).isFile) }
        }
    }
}
