package jr.brian.jarnfe.themes

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.library.LibraryBuiltInThemes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class JarnThemeDeleteTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val root by lazy { temp.newFolder("themes") }
    private val themes by lazy { JarnUserThemeStore(root) }
    private val look get() = JarnLookStore(ApplicationProvider.getApplicationContext<Application>())
    private val spec = LibraryBuiltInThemes.Carousel.spec.let { it.copy(meta = it.meta.copy(name = "Horizon", followsLook = true)) }

    private fun install(vararg ids: String) = runBlocking {
        ids.forEach { id ->
            themes.save(id, spec)
            themes.saveDraft(id, spec)
            File(themes.folder(id), "esde-import.json").writeText("{}")
        }
        JarnImportedThemes.refresh(root)
    }

    private fun entry(id: String) = JarnImportedThemes.entries.first { it.id == id }

    @After
    fun clear() = runBlocking {
        JarnImportedThemes.refresh(temp.newFolder("empty"))
        look.setActiveThemeId(null)
    }

    @Test
    fun `only layouts stored on this device can be deleted`() {
        install("horizon")
        assertTrue(entry("horizon").deletable)
        (JarnThemeRegistry.builtIns + JarnThemeRegistry.templates).forEach { assertFalse(it.id, it.deletable) }
    }

    @Test
    fun `a built-in is never deleted`() = runBlocking {
        assertFalse(themes.deleteLayout(JarnThemeRegistry.Grid, look))
    }

    @Test
    fun `delete removes the folder with its draft, history and import record, and the card`() = runBlocking {
        install("horizon", "coinops")
        assertTrue(themes.deleteLayout(entry("horizon"), look))
        assertFalse(File(root, "horizon").exists())
        assertEquals(listOf("coinops"), JarnImportedThemes.entries.map { it.id })
        assertEquals(listOf("coinops"), JarnThemeRegistry.installed.filter { it.deletable }.map { it.id })
    }

    @Test
    fun `deleting the active layout falls back to the grid and keeps the overrides`() = runBlocking {
        install("horizon")
        val store = look
        store.applyThemeChoice(JarnThemeChoice(entry("horizon"), games = JarnBrowseView.Carousel))
        themes.deleteLayout(entry("horizon"), store)
        val reloaded = look
        assertEquals(JarnThemeRegistry.Grid.id, reloaded.activeThemeId)
        assertEquals(JarnBrowseView.SameAsLayout, reloaded.display.systemView)
        assertEquals(JarnBrowseView.Carousel, reloaded.display.gameView)
        val choice = resolveJarnThemeChoice(reloaded.activeThemeId, reloaded.display)
        assertEquals(JarnThemeRegistry.Grid, choice.layout)
        assertEquals(JarnBrowseView.Carousel, choice.games)
    }

    @Test
    fun `deleting another layout leaves the active one alone`() = runBlocking {
        install("horizon", "coinops")
        val store = look
        store.applyThemeChoice(JarnThemeChoice(entry("coinops")))
        themes.deleteLayout(entry("horizon"), store)
        assertEquals("coinops", look.activeThemeId)
    }

    @Test
    fun `a restored backup naming a deleted layout shows the grid`() = runBlocking {
        install("horizon")
        themes.deleteLayout(entry("horizon"), null)
        val store = look
        store.setActiveThemeId("horizon")
        val choice = resolveJarnThemeChoice(store.activeThemeId, store.display)
        assertEquals(JarnThemeRegistry.Grid, choice.layout)
        assertNull(choice.systems)
        assertEquals(JarnThemeRegistry.Grid, choice.activeTheme().systems)
    }

    @Test
    fun `focus moves to the next card, or the one before at the end`() {
        val keys = listOf("a", "b", "c")
        assertEquals("c", neighborAfterDelete(keys, "b"))
        assertEquals("b", neighborAfterDelete(keys, "c"))
        assertNull(neighborAfterDelete(listOf("a"), "a"))
        assertNull(neighborAfterDelete(keys, "missing"))
    }

    @Test
    fun `an unsafe id deletes nothing`() {
        assertFalse(themes.delete("../themes"))
        assertFalse(themes.delete(".hidden"))
        assertTrue(root.exists())
    }
}
