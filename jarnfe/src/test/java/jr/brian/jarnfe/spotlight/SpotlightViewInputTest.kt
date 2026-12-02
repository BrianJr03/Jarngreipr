package jr.brian.jarnfe.spotlight

import android.app.Application
import android.view.KeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import jr.brian.core.ui.components.JarnKey
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnInputHint
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnKeyInput
import jr.brian.jarnfe.input.JarnKeyPhase
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SpotlightViewInputTest {
    @get:Rule
    val rule = createComposeRule()

    private val router = JarnInputRouter().apply { activate(JarnScreen.Deck) }
    private val saved = mutableListOf<Boolean>()
    private var options = 0
    private var clock = 0L

    @Before
    fun setUp() = reset()

    @After
    fun tearDown() = reset()

    private fun reset() {
        SpotlightBoard.showing = false
        SpotlightBoard.showingGame = false
        SpotlightBoard.artView = false
        SpotlightBoard.saveArtView = null
    }

    private fun showDeck(spotlight: Boolean, game: Boolean = spotlight) {
        SpotlightBoard.showing = spotlight
        SpotlightBoard.showingGame = game
        SpotlightBoard.saveArtView = { saved += it }
        rule.setContent {
            ProvideJarnInput(router, JarnScreen.Deck) {
                JarnTheme {
                    JarnInputLayer(bindings = { optionsOrSpotlightView(R.string.jarnfe_hint_context) { options++ } })
                }
            }
        }
        rule.waitForIdle()
    }

    private fun key(phase: JarnKeyPhase, repeat: Int = 0) {
        rule.runOnUiThread { router.dispatch(JarnKeyInput(KeyEvent.KEYCODE_BUTTON_SELECT, phase, clock, repeat)) }
        rule.waitForIdle()
    }

    private fun tapSelect() {
        key(JarnKeyPhase.Down)
        clock += TAP_MILLIS
        key(JarnKeyPhase.Up)
    }

    private fun holdSelect() {
        key(JarnKeyPhase.Down)
        clock += HOLD_MILLIS
        key(JarnKeyPhase.Down, repeat = 1)
        clock += TAP_MILLIS
        key(JarnKeyPhase.Up)
    }

    @Test
    fun `holding Select while Spotlight shows switches to the art view and saves it`() {
        showDeck(spotlight = true)
        holdSelect()
        assertTrue(SpotlightBoard.artView)
        assertEquals(listOf(true), saved)
        assertEquals(0, options)
    }

    @Test
    fun `holding again brings the details back`() {
        showDeck(spotlight = true)
        holdSelect()
        holdSelect()
        assertFalse(SpotlightBoard.artView)
        assertEquals(listOf(true, false), saved)
        assertEquals(0, options)
    }

    @Test
    fun `a tap of Select still opens Options while Spotlight shows`() {
        showDeck(spotlight = true)
        tapSelect()
        assertEquals(1, options)
        assertFalse(SpotlightBoard.artView)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `without Spotlight a hold opens Options as before and never switches the view`() {
        showDeck(spotlight = false)
        holdSelect()
        assertEquals(1, options)
        assertFalse(SpotlightBoard.artView)
        assertTrue(saved.isEmpty())
        assertFalse(holdHint(R.string.jarnfe_spotlight_hint_hold_hide_details) in router.hintsFor(JarnScreen.Deck))
    }

    @Test
    fun `the Deck bar shows the hold hint beside Options and it follows the view`() {
        showDeck(spotlight = true)
        val hints = router.hintsFor(JarnScreen.Deck)
        assertTrue(JarnInputHint(JarnKey.Select, R.string.jarnfe_hint_context) in hints)
        assertTrue(holdHint(R.string.jarnfe_spotlight_hint_hold_hide_details) in hints)
        holdSelect()
        assertTrue(holdHint(R.string.jarnfe_spotlight_hint_hold_show_details) in router.hintsFor(JarnScreen.Deck))
    }

    @Test
    fun `over an app a hold opens nothing, changes nothing and shows no hold hint`() {
        showDeck(spotlight = true, game = false)
        holdSelect()
        assertEquals(0, options)
        assertFalse(SpotlightBoard.artView)
        assertTrue(saved.isEmpty())
        val hints = router.hintsFor(JarnScreen.Deck)
        assertTrue(JarnInputHint(JarnKey.Select, R.string.jarnfe_hint_context) in hints)
        assertTrue(hints.none { it.labelRes == R.string.jarnfe_spotlight_hint_hold_hide_details })
        assertTrue(hints.none { it.labelRes == R.string.jarnfe_spotlight_hint_hold_show_details })
    }

    @Test
    fun `over an app a tap still opens Options`() {
        showDeck(spotlight = true, game = false)
        tapSelect()
        assertEquals(1, options)
    }

    @Test
    fun `a toggle with Spotlight down changes nothing`() {
        SpotlightBoard.saveArtView = { saved += it }
        SpotlightBoard.toggleArtView()
        assertFalse(SpotlightBoard.artView)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `Spotlight's own hints name A's job for each item type and the hold for each view`() {
        val game = SpotlightItem.Game("k", "Mario", "snes", "/roms/mario.sfc")
        val app = SpotlightItem.App("com.example", "Example")
        assertEquals(
            listOf(
                JarnInputHint(JarnKey.A, R.string.jarnfe_hint_play),
                JarnInputHint(JarnKey.Select, R.string.jarnfe_spotlight_hint_hold_hide_details),
            ),
            spotlightHints(game, artView = false),
        )
        assertEquals(
            listOf(
                JarnInputHint(JarnKey.A, R.string.jarnfe_hint_play),
                JarnInputHint(JarnKey.Select, R.string.jarnfe_spotlight_hint_hold_show_details),
            ),
            spotlightHints(game, artView = true),
        )
        assertEquals(listOf(JarnInputHint(JarnKey.A, R.string.jarnfe_hint_open)), spotlightHints(app, artView = false))
        assertEquals(listOf(JarnInputHint(JarnKey.A, R.string.jarnfe_hint_open)), spotlightHints(app, artView = true))
        assertTrue(spotlightHints(SpotlightItem.None, artView = true).isEmpty())
    }

    @Test
    fun `the art view band carries the game's name before its hints, and apps have no band`() {
        val game = SpotlightItem.Game("k", "Super Metroid", "snes", "/roms/metroid.sfc")
        assertEquals(
            SpotlightArtBand(
                "Super Metroid",
                listOf(
                    JarnInputHint(JarnKey.A, R.string.jarnfe_hint_play),
                    JarnInputHint(JarnKey.Select, R.string.jarnfe_spotlight_hint_hold_show_details),
                ),
            ),
            spotlightArtBand(game),
        )
        assertNull(spotlightArtBand(SpotlightItem.App("com.example", "Example")))
        assertNull(spotlightArtBand(SpotlightItem.None))
    }

    @Test
    fun `the art view band keeps its adb tag with the game's name`() {
        val band = spotlightArtBand(SpotlightItem.Game("k", "Super Metroid", "snes", "/roms/metroid.sfc"))!!
        rule.setContent { JarnTheme { Box(Modifier.fillMaxSize()) { SpotlightArtChrome(band) } } }
        rule.onNodeWithTag(SPOTLIGHT_ART_HINTS_TAG).assertContentDescriptionEquals("Super Metroid")
    }

    private fun holdHint(label: Int) = JarnInputHint(JarnKey.Select, label)

    private companion object {
        const val TAP_MILLIS = 10L
        const val HOLD_MILLIS = 600L
    }
}
