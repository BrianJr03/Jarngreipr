package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val FAST_STEP_MS = 150L

/**
 * Spines ask for their covers' colours only once the shelf rests: never during a fast sweep,
 * then once for the spines in view.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryStacksCoverSamplingTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `no sampling during a fast sweep, then the spines in view once it settles`() {
        val games = List(2000) { "Game %04d".format(it) }
        var focused by mutableStateOf(games[100])
        val asked = ArrayList<List<String>>()
        val spine = LibraryStacksSpine<String>(sample = { shown -> asked += shown })
        val content = LibraryShelfContent<String>(
            itemKey = { it },
            itemTitle = { it },
            onOpen = {},
            art = {},
            card = { _, slot -> Box(slot.modifier.focusable().size(10.dp)) },
        )
        rule.mainClock.autoAdvance = false
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(783.dp, 223.dp)) {
                    LibraryStacks(games, content, focused, onFocused = { focused = it }, modifier = Modifier.fillMaxSize(), spine = spine)
                }
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        assertEquals("the shelf at rest asks once", 1, asked.size)
        assertTrue(games[100] in asked.single())
        asked.clear()
        repeat(20) { step ->
            rule.runOnUiThread {
                focused = games[101 + step]
                Snapshot.sendApplyNotifications()
            }
            rule.mainClock.advanceTimeBy(FAST_STEP_MS)
        }
        assertTrue("sampled during the sweep: $asked", asked.isEmpty())
        rule.mainClock.advanceTimeBy(2000)
        assertEquals("asked once after the sweep settled", 1, asked.size)
        assertTrue(games[120] in asked.single())
    }
}
