package jr.brian.jarnfe.settings

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ApplicationProvider
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.look.themes.EsdeImportRecord
import jr.brian.frontend.look.themes.readEsdeThemeStamp
import jr.brian.frontend.look.themes.writeEsdeImportRecord
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.LibraryBuiltInThemes
import jr.brian.jarnfe.themes.EsdeImportedState
import jr.brian.jarnfe.themes.JarnImportedThemes
import jr.brian.jarnfe.themes.JarnUserThemeStore
import jr.brian.jarnfe.themes.deleteLayout
import jr.brian.jarnfe.themes.esdeImportedStates
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val WAIT_MS = 5_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnEsdeImportedStateTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private fun string(id: Int) = context.getString(id)

    private val root by lazy { temp.newFolder("themes") }
    private val themes by lazy { JarnUserThemeStore(root) }
    private val spec = LibraryBuiltInThemes.Carousel.spec
    private lateinit var linear: File
    private lateinit var other: File

    @Before
    fun setup() {
        linear = esdeTheme("linear")
        other = esdeTheme("other")
    }

    @After
    fun clear() = runBlocking { JarnImportedThemes.refresh(temp.newFolder("empty")) }

    private fun esdeTheme(name: String) = File(temp.root, "ES-DE/themes/$name").apply {
        mkdirs()
        File(this, "capabilities.xml").writeText("<themeCapabilities><themeName>$name</themeName></themeCapabilities>")
        File(this, "theme.xml").writeText("<theme/>")
        setLastModified(1_000_000)
    }

    private fun import(id: String, source: File) = runBlocking {
        themes.save(id, spec)
        writeEsdeImportRecord(themes.folder(id), EsdeImportRecord(sourceFolder = source.path, stamp = readEsdeThemeStamp(source)!!))
        JarnImportedThemes.refresh(root)
    }

    private fun states() = esdeImportedStates(JarnImportedThemes.entries)

    @Test
    fun `an imported folder reads as imported and one never imported has no state`() {
        import("linear", linear)
        assertEquals(EsdeImportedState.Imported, states()[linear.path])
        assertNull(states()[other.path])
    }

    @Test
    fun `a layout made in Jarn is never taken for an import`() = runBlocking {
        themes.save("mine", spec)
        JarnImportedThemes.refresh(root)
        assertTrue(states().isEmpty())
    }

    @Test
    fun `a folder changed in ES-DE since the import offers an update`() {
        import("linear", linear)
        File(linear, "theme.xml").apply { writeText("<theme><changed/></theme>"); setLastModified(2_000_000) }
        assertEquals(EsdeImportedState.UpdateAvailable, states()[linear.path])
    }

    @Test
    fun `the state goes after the layout is deleted`() = runBlocking {
        import("linear", linear)
        val entry = JarnImportedThemes.entries.first { it.id == "linear" }
        assertTrue(themes.deleteLayout(entry, null))
        assertNull(states()[linear.path])
    }

    @Test
    fun `the row badge appears after an import and goes after a Delete`() {
        rule.setContent {
            JarnTheme {
                val imported by rememberEsdeImportedStates()
                EsdeThemeRowBadges(fit = EsdeFitLevel.Good, imported = imported[linear.path])
            }
        }
        val word = string(R.string.jarnfe_esde_imported_word)
        assertEquals(0, rule.onAllNodesWithText(word).fetchSemanticsNodes().size)

        import("linear", linear)
        rule.waitUntil(WAIT_MS) { rule.onAllNodesWithText(word).fetchSemanticsNodes().size == 1 }
        rule.onNodeWithContentDescription(string(R.string.jarnfe_esde_imported_description)).assertIsDisplayed()

        runBlocking { themes.deleteLayout(JarnImportedThemes.entries.first { it.id == "linear" }, null) }
        rule.waitUntil(WAIT_MS) { rule.onAllNodesWithText(word).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun `the row says when ES-DE has a newer copy`() {
        import("linear", linear)
        File(linear, "theme.xml").apply { writeText("<theme><changed/></theme>"); setLastModified(2_000_000) }
        rule.setContent {
            JarnTheme {
                val imported by rememberEsdeImportedStates()
                EsdeThemeRowBadges(fit = null, imported = imported[linear.path])
            }
        }
        val word = string(R.string.jarnfe_esde_update_word)
        rule.waitUntil(WAIT_MS) { rule.onAllNodesWithText(word).fetchSemanticsNodes().size == 1 }
    }
}
