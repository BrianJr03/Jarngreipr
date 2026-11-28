package jr.brian.jarnfe.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import jr.brian.jarnfe.library.parity.BrowseParityApplication
import jr.brian.jarnfe.library.parity.BrowseParityLibrary
import jr.brian.jarnfe.library.parity.useViews
import jr.brian.jarnfe.session.LibrarySection
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Library's Systems tab in the built-in Grid and Carousel, at each Continue Playing size, on
 * the Thor's top screen. Recent loads after the systems, as it does on a device, so the card
 * arrives after the first tile already has focus.
 */
private const val FOCUS_SETTLE_MS = 3000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = BrowseParityApplication::class, qualifiers = "w832dp-h468dp-xhdpi")
class LibraryContinuePlayingBuiltInTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<BrowseParityApplication>()
    private val played = JarnLibraryGame("played", BrowseParityLibrary.OPEN_SYSTEM, "Played Game")
    private val eyebrow: String get() = app.getString(R.string.jarnfe_library_continue_playing)

    private fun showSystemsThenRecent(view: JarnBrowseView, size: JarnContinuePlaying) {
        app.useViews(systems = view, games = JarnBrowseView.Grid)
        app.jarnLookStore.updateDisplay { it.copy(continuePlaying = size) }
        val library = BrowseParityLibrary.systemsStore()
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Stage) {
                    LibraryHome(section = LibrarySection.Systems, library = library, onOpenSystem = {}, emptyActions = {})
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(FOCUS_SETTLE_MS)
        rule.waitForIdle()
        library.update { copy(recent = JarnLibraryFeed.ready(listOf(played))) }
        rule.waitForIdle()
    }

    /** The whole card sits on screen, above the focused system, not scrolled away above the grid. */
    private fun assertCardFullyShown() {
        rule.onNodeWithText(eyebrow).assertIsDisplayed()
        val cardTop = rule.onNodeWithText(eyebrow).fetchSemanticsNode().positionInRoot.y
        val focusedTop = rule.onNode(isFocused()).fetchSemanticsNode().positionInRoot.y
        assertTrue("card top $cardTop is above the screen", cardTop >= 0f)
        assertTrue("card top $cardTop is not above the focused system at $focusedTop", cardTop < focusedTop)
    }

    @Test
    fun `large shows the card above the grid`() {
        showSystemsThenRecent(JarnBrowseView.Grid, JarnContinuePlaying.Large)
        assertCardFullyShown()
    }

    @Test
    fun `compact shows the strip above the grid`() {
        showSystemsThenRecent(JarnBrowseView.Grid, JarnContinuePlaying.Compact)
        assertCardFullyShown()
    }

    @Test
    fun `compact shows the strip above the carousel`() {
        showSystemsThenRecent(JarnBrowseView.Carousel, JarnContinuePlaying.Compact)
        assertCardFullyShown()
    }

    @Test
    fun `off shows no card in the grid`() {
        showSystemsThenRecent(JarnBrowseView.Grid, JarnContinuePlaying.Off)
        rule.onNodeWithText(eyebrow).assertDoesNotExist()
    }
}
