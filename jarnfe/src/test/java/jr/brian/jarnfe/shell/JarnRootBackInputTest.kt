package jr.brian.jarnfe.shell

import android.view.KeyEvent
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnKeyInput
import jr.brian.jarnfe.input.JarnKeyPhase
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.jarnBindings
import jr.brian.jarnfe.library.JarnLibraryFeed
import jr.brian.jarnfe.library.JarnLibraryStore
import jr.brian.jarnfe.session.JarnSessionStore
import jr.brian.jarnfe.session.StageRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JarnRootBackInputTest {
    private val router = JarnInputRouter()
    private val session = JarnSessionStore(router::activate)
    private val library = JarnLibraryStore().apply {
        update { copy(systems = JarnLibraryFeed.ready(emptyList())) }
    }
    private val stageLayer = router.createLayer(JarnScreen.Stage)
    private var rootActs = true
    private var rootRuns = 0
    private var haptics = 0
    private var clock = 0L

    @Before
    fun setUp() {
        router.setGlobalBindings(
            jarnGlobalBindings(session, onBackAtRoot = { rootRuns++ }, backAtRootActs = { rootActs }),
        )
        router.onButtonPressed = { haptics++ }
        router.attach(stageLayer)
        session.update { withDeckDisplay(true) }
        refreshLayers()
    }

    private fun refreshLayers() {
        val state = session.state
        stageLayer.update(jarnBindings { stageBindings(state, session, library) })
    }

    private fun press(keyCode: Int): Boolean {
        val down = router.dispatch(JarnKeyInput(keyCode, JarnKeyPhase.Down, clock++))
        val up = router.dispatch(JarnKeyInput(keyCode, JarnKeyPhase.Up, clock++))
        refreshLayers()
        return down && up
    }

    @Test
    fun `back at the root runs the root action`() {
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(1, rootRuns)
        assertEquals(1, haptics)
    }

    @Test
    fun `nested back steps back without running the root action`() {
        session.update { openRoute(StageRoute.GameList) }
        refreshLayers()
        press(KeyEvent.KEYCODE_BACK)
        assertEquals(StageRoute.Library, session.state.stageRoute)
        assertEquals(0, rootRuns)
    }

    @Test
    fun `back from the deck returns to stage before any root action`() {
        session.update { activate(JarnScreen.Deck) }
        refreshLayers()
        press(KeyEvent.KEYCODE_BUTTON_B)
        assertEquals(JarnScreen.Stage, session.state.activeScreen)
        assertEquals(0, rootRuns)
    }

    @Test
    fun `an idle root back is consumed with no haptic`() {
        rootActs = false
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(0, rootRuns)
        assertEquals(0, haptics)
    }

    @Test
    fun `system back at the root runs the root action once`() {
        router.dispatchSystemBack()
        assertEquals(1, rootRuns)
        rootActs = false
        router.dispatchSystemBack()
        assertEquals(1, rootRuns)
    }
}
