package jr.brian.jarnfe.themes

import jr.brian.frontend.look.esde.EsdeElementKey
import jr.brian.frontend.look.esde.EsdeReadOutcome
import jr.brian.frontend.look.esde.EsdeReportItem
import jr.brian.frontend.look.esde.EsdeThemeCapabilities
import jr.brian.frontend.look.esde.EsdeThemeModel
import jr.brian.frontend.look.esde.EsdeThemePreview
import jr.brian.frontend.look.esde.EsdeThemeSelection
import jr.brian.frontend.look.esde.EsdeTranslation
import jr.brian.frontend.look.esde.EsdeTranslationNote
import jr.brian.frontend.look.esde.EsdeTranslationReport
import jr.brian.frontend.look.esde.EsdeView
import jr.brian.frontend.look.themes.EsdeThemeFolder
import jr.brian.frontend.look.themes.EsdeThemeStamp
import jr.brian.jarnfe.library.LibraryBuiltInThemes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class JarnEsdeThemeReadsTest {
    private val elegance = EsdeThemeFolder(File("/es/themes/elegance"), "Elegance", isCurrent = true)
    private val horizon = EsdeThemeFolder(File("/es/themes/horizon"), "Horizon", isCurrent = false)
    private val stamps = mutableMapOf(elegance.folder to EsdeThemeStamp(1L), horizon.folder to EsdeThemeStamp(1L))
    private val readThemes = mutableListOf<String>()

    private fun read(theme: EsdeThemeFolder, cameOver: Int = 26, left: Int = 11): EsdeReadOutcome.Read {
        val key = { i: Int -> EsdeElementKey("image", "part$i") }
        val report = EsdeTranslationReport(
            translated = (0 until cameOver).map { EsdeReportItem(EsdeView.System, key(it)) },
            adjusted = emptyList(),
            notUsed = (cameOver until cameOver + left).map { EsdeReportItem(EsdeView.System, key(it), EsdeTranslationNote.UnsupportedElement) },
        )
        val spec = LibraryBuiltInThemes.Grid.spec
        return EsdeReadOutcome.Read(
            source = theme.folder,
            stamp = stamps.getValue(theme.folder),
            systems = emptyList(),
            model = EsdeThemeModel(EsdeThemeCapabilities(), EsdeThemeSelection(), emptyMap(), emptyList()),
            translation = EsdeTranslation(spec, emptyList(), emptyList(), report),
        )
    }

    private fun TestScope.reads(): JarnEsdeThemeReads {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return JarnEsdeThemeReads(
            stampOf = { stamps[it] },
            read = { theme -> readThemes += theme.name; read(theme) },
            preview = { EsdeThemePreview(it.translation.spec, it.translation.report, fontsUsed = false) },
            io = dispatcher,
            background = dispatcher,
        )
    }

    @Test
    fun `focus waits out the debounce before reading`() = runTest {
        val reads = reads()
        val preview = JarnEsdeFocusPreview(reads, this)
        preview.focus(elegance)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS - 1)
        runCurrent()
        assertEquals(emptyList<String>(), readThemes)
        assertEquals(elegance, preview.loading)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("Elegance"), readThemes)
        assertEquals(elegance.folder, preview.shown?.themeDir)
        assertNull(preview.loading)
    }

    @Test
    fun `moving on before the debounce never reads the theme left`() = runTest {
        val reads = reads()
        val preview = JarnEsdeFocusPreview(reads, this)
        preview.focus(elegance)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS / 2)
        preview.focus(horizon)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(listOf("Horizon"), readThemes)
    }

    @Test
    fun `coming back to a theme shows the kept preview at once`() = runTest {
        val reads = reads()
        val preview = JarnEsdeFocusPreview(reads, this)
        preview.focus(elegance)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        val first = preview.shown
        preview.focus(horizon)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()

        preview.focus(elegance)
        runCurrent()
        assertSame(first, preview.shown)
        assertNull(preview.loading)
        assertEquals(listOf("Elegance", "Horizon"), readThemes)
    }

    @Test
    fun `a theme that changed on disk is read again`() = runTest {
        val reads = reads()
        reads.preview(elegance)
        stamps[elegance.folder] = EsdeThemeStamp(2L)
        assertNull(reads.cachedPreview(elegance))
        reads.preview(elegance)
        assertEquals(listOf("Elegance", "Elegance"), readThemes)
    }

    @Test
    fun `leaving the list clears the preview, moving between rows doesn't`() = runTest {
        val reads = reads()
        val preview = JarnEsdeFocusPreview(reads, this)
        preview.focus(elegance)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        preview.blur(elegance)
        preview.focus(horizon)
        runCurrent()
        assertEquals(elegance.folder, preview.shown?.themeDir)

        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        preview.blur(horizon)
        runCurrent()
        assertNull(preview.shown)
    }

    @Test
    fun `a preview and the background fit share one read`() = runTest {
        val reads = reads()
        reads.fitAll(listOf(elegance, horizon))
        reads.preview(elegance)
        assertEquals(listOf("Elegance", "Horizon"), readThemes.sorted())
        assertEquals(EsdeThemeFit(26, 37), reads.fits[elegance.folder])
    }

    @Test
    fun `a missing folder has no preview and no fit`() = runTest {
        val reads = reads()
        stamps.remove(horizon.folder)
        assertNull(reads.preview(horizon))
        reads.fit(horizon)
        assertNull(reads.fits[horizon.folder])
        assertEquals(emptyList<String>(), readThemes)
    }

    @Test
    fun `the preview's fit is the focused theme's, the same one its row shows`() = runTest {
        val reads = reads()
        reads.fitAll(listOf(elegance, horizon))
        val preview = JarnEsdeFocusPreview(reads, this)
        assertNull(preview.shownFit(reads.fits))

        preview.focus(elegance)
        runCurrent()
        assertEquals(elegance, preview.loading)
        assertNull(preview.shownFit(reads.fits))

        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(elegance, preview.shownTheme)
        assertEquals(reads.fits[elegance.folder], preview.shownFit(reads.fits))
        assertEquals(EsdeThemeFit(26, 37), preview.shownFit(reads.fits))
    }

    @Test
    fun `the preview shows no fit while the next theme loads, or once the list is left`() = runTest {
        val reads = reads()
        reads.fitAll(listOf(elegance, horizon))
        val preview = JarnEsdeFocusPreview(reads, this)
        preview.focus(elegance)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()

        preview.focus(horizon)
        runCurrent()
        assertEquals(elegance.folder, preview.shown?.themeDir)
        assertNull(preview.shownFit(reads.fits))

        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(horizon, preview.shownTheme)
        assertEquals(reads.fits[horizon.folder], preview.shownFit(reads.fits))

        preview.blur(horizon)
        runCurrent()
        assertNull(preview.shownTheme)
        assertNull(preview.shownFit(reads.fits))
    }

    @Test
    fun `a theme whose fit is still being read shows none`() = runTest {
        val reads = reads()
        val preview = JarnEsdeFocusPreview(reads, this)
        preview.focus(elegance)
        advanceTimeBy(ESDE_PREVIEW_DEBOUNCE_MS + 1)
        runCurrent()
        assertEquals(elegance, preview.shownTheme)
        assertNull(preview.shownFit(emptyMap()))
    }
}
