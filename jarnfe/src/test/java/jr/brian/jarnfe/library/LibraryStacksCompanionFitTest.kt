package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Thor's Deck: 1240 by 1080 px at 369 dpi. */
private const val DECK_WIDTH = 538
private const val DECK_HEIGHT = 468

/** The Deck's tab strip over the Now tab, measured from a Thor screenshot of the companion. */
private const val DECK_TABS = 68

private const val HINT_BAR = 40
private const val PLAY_CLEARANCE = 8

/**
 * The Shelf map companion fits the Thor's Deck: the map, then the pulled-out game with Play and
 * Favourite clear of the hint bar. Play and Favourite sit at the bottom of the case's row, so the
 * case's bottom edge is where they end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryStacksCompanionFitTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `play and favourite stay clear of the hint bar on the Thor's Deck`() {
        val titles = List(116) { "Game %03d".format(it) }
        val map = StacksShelfMap()
        map.update(
            keys = titles,
            stops = stacksMapStops(titles.size) { titles[it].take(1) },
            before = 10,
            after = 22,
            center = 0,
            scroll = StacksScroll(0f),
            mover = { _, _ -> },
        )
        val game = JarnLibraryGame(id = "g", systemId = "s", title = "Lantern Reach")
        rule.setContent {
            JarnTheme {
                Column(Modifier.size(DECK_WIDTH.dp, DECK_HEIGHT.dp)) {
                    Spacer(Modifier.height(DECK_TABS.dp))
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        ProvideJarnInput(JarnInputRouter(), JarnScreen.Deck) { StacksShelfMapCompanion(map, LibrarySelection.Game(game)) }
                    }
                    Spacer(Modifier.height(HINT_BAR.dp))
                }
            }
        }
        rule.waitForIdle()
        val strip = rule.onNodeWithTag(STACKS_MAP_TAG).getUnclippedBoundsInRoot()
        val play = rule.onNodeWithTag(NOW_CASE_TAG).getUnclippedBoundsInRoot()
        val limit = (DECK_HEIGHT - HINT_BAR - PLAY_CLEARANCE).toFloat()
        println("stacks companion fit: strip ${strip.top}..${strip.bottom}, play row bottom ${play.bottom} (limit ${limit}dp)")
        assertTrue("the map starts under the tabs", strip.top.value >= DECK_TABS)
        assertTrue("play row ends at ${play.bottom}, past ${limit}dp", play.bottom.value <= limit)
    }
}
