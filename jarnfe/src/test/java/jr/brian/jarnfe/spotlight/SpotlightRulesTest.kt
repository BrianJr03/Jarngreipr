package jr.brian.jarnfe.spotlight

import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.session.DeckTab
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.StageRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpotlightRulesTest {
    private val onCanvas = JarnSessionState(
        activeScreen = JarnScreen.Deck,
        deckTab = DeckTab.Canvas,
        deckDisplayAvailable = true,
        osFocusedScreen = JarnScreen.Deck,
    )
    private val shown = SpotlightGate(enabled = true, state = onCanvas, source = DeckFocusSource.Canvas)

    @Test
    fun `shows while the Deck has input on the tab that wrote the focus`() {
        assertTrue(shown.shows())
        val apps = onCanvas.copy(deckTab = DeckTab.Apps)
        assertTrue(shown.copy(state = apps, source = DeckFocusSource.Apps).shows())
    }

    @Test
    fun `hides when input returns to Stage or the setting is off`() {
        assertFalse(shown.copy(state = onCanvas.copy(activeScreen = JarnScreen.Stage)).shows())
        assertFalse(shown.copy(enabled = false).shows())
    }

    @Test
    fun `hides on one screen`() {
        assertFalse(shown.copy(state = onCanvas.copy(deckDisplayAvailable = false)).shows())
    }

    @Test
    fun `hides when the focus came from another tab or no tab`() {
        assertFalse(shown.copy(state = onCanvas.copy(deckTab = DeckTab.Now)).shows())
        assertFalse(shown.copy(source = null).shows())
        assertFalse(shown.copy(source = DeckFocusSource.Apps).shows())
    }

    @Test
    fun `hides over Settings, Search and the theme editor`() {
        listOf(StageRoute.Settings, StageRoute.Search, StageRoute.ThemeEditor).forEach { route ->
            val state = onCanvas.copy(stageStack = listOf(StageRoute.Library, route))
            assertFalse(route.name, shown.copy(state = state).shows())
        }
        val gameList = onCanvas.copy(stageStack = listOf(StageRoute.Library, StageRoute.GameList))
        assertTrue(shown.copy(state = gameList).shows())
    }

    @Test
    fun `hides while a game or another app is in front, while arranging, and under prompts`() {
        assertFalse(shown.copy(gameInFront = true).shows())
        assertFalse(shown.copy(jarnInFront = false).shows())
        assertFalse(SpotlightGate(enabled = true, state = onCanvas.copy(osFocusedScreen = null), source = DeckFocusSource.Canvas).shows())
        assertFalse(shown.copy(arranging = true).shows())
        assertFalse(shown.copy(covered = true).shows())
    }

    @Test
    fun `a new item shows only after it rests`() = runTest {
        val focus = MutableSharedFlow<SpotlightItem>()
        val seen = mutableListOf<SpotlightItem>()
        val job = launch { focus.settledSpotlight().collect { seen += it } }
        runCurrent()
        val a = SpotlightItem.App("a", "A")
        val b = SpotlightItem.App("b", "B")
        val c = SpotlightItem.App("c", "C")
        focus.emit(a)
        advanceTimeBy(50)
        focus.emit(b)
        advanceTimeBy(50)
        focus.emit(c)
        advanceTimeBy(SPOTLIGHT_SETTLE_MS + 1)
        assertEquals(listOf<SpotlightItem>(c), seen)
        job.cancel()
    }

    @Test
    fun `empty space keeps the last item before it clears`() = runTest {
        val focus = MutableSharedFlow<SpotlightItem>()
        val seen = mutableListOf<SpotlightItem>()
        val job = launch { focus.settledSpotlight().collect { seen += it } }
        runCurrent()
        val a = SpotlightItem.App("a", "A")
        focus.emit(a)
        advanceTimeBy(SPOTLIGHT_SETTLE_MS + 1)
        focus.emit(SpotlightItem.None)
        advanceTimeBy(SPOTLIGHT_EMPTY_HOLD_MS - 100)
        assertEquals(listOf<SpotlightItem>(a), seen)
        advanceTimeBy(101)
        assertEquals(listOf(a, SpotlightItem.None), seen)
        job.cancel()
    }

    @Test
    fun `focus coming back within the hold never blanks`() = runTest {
        val focus = MutableSharedFlow<SpotlightItem>()
        val seen = mutableListOf<SpotlightItem>()
        val job = launch { focus.settledSpotlight().collect { seen += it } }
        runCurrent()
        val a = SpotlightItem.App("a", "A")
        focus.emit(a)
        advanceTimeBy(SPOTLIGHT_SETTLE_MS + 1)
        focus.emit(SpotlightItem.None)
        advanceTimeBy(500)
        focus.emit(a)
        advanceTimeBy(SPOTLIGHT_EMPTY_HOLD_MS)
        assertEquals(listOf<SpotlightItem>(a), seen)
        job.cancel()
    }
}
