package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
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

private const val STEPS = 20

/** The jank check's fast taps on Android 13, standing in for a held direction. */
private const val FAST_STEP_MS = 150L

/** The jank check's single taps, each left to settle. */
private const val TAP_STEP_MS = 600L

/** Covers built, cards composed and shelf lanes laid out over a sweep, after the shelf has warmed up at rest. */
private class SweepCounts(val built: Int, val cards: Int, val lanes: Int)

/**
 * Off-device profile of the jank check's sweeps on 2,000 games: the focus steps one game at a
 * time, and the test counts the covers built and the cards composed while it does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryStacksRecompositionTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `a fast sweep builds no covers`() {
        val counts = sweep(FAST_STEP_MS)
        assertEquals("covers built over $STEPS fast steps", 0, counts.built)
        assertTrue("composed ${counts.cards} cards over $STEPS fast steps", counts.cards <= STEPS * 2)
    }

    @Test
    fun `single taps build no covers and swap at most one game each`() {
        val counts = sweep(TAP_STEP_MS)
        assertEquals("covers built over $STEPS taps", 0, counts.built)
        assertTrue("composed ${counts.cards} cards over $STEPS taps", counts.cards <= STEPS * STACKS_COVER_SLOTS)
    }

    @Test
    fun `a fast sweep lays out its lane once per item passed, not once per frame`() {
        val counts = sweep(FAST_STEP_MS)
        assertTrue("built ${counts.lanes} lanes over $STEPS fast steps", counts.lanes <= STEPS + 2)
    }

    @Test
    fun `taps lay out the lane once per item passed, not once per frame`() {
        val counts = sweep(TAP_STEP_MS)
        assertTrue("built ${counts.lanes} lanes over $STEPS taps", counts.lanes <= STEPS + 2)
    }

    private fun sweep(stepMs: Long): SweepCounts {
        val games = List(2000) { "Game %04d".format(it) }
        var focused by mutableStateOf(games[100])
        var built = 0
        var composed = 0
        val content = LibraryShelfContent<String>(
            itemKey = { it },
            itemTitle = { it },
            onOpen = {},
            art = {},
            card = { _, slot ->
                DisposableEffect(Unit) {
                    built++
                    onDispose { }
                }
                SideEffect { composed++ }
                Box(slot.modifier.focusable().size(10.dp))
            },
        )
        rule.mainClock.autoAdvance = false
        rule.setContent {
            JarnTheme {
                Box(Modifier.size(783.dp, 223.dp)) {
                    LibraryStacks(games, content, focused, onFocused = { focused = it }, modifier = Modifier.fillMaxSize())
                }
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        println("stacks profile ${stepMs}ms: warm-up built=$built cards=$composed")
        built = 0
        composed = 0
        val lanesBefore = StacksLaneStats.builds
        repeat(STEPS) { step ->
            rule.runOnUiThread {
                focused = games[101 + step]
                Snapshot.sendApplyNotifications()
            }
            rule.mainClock.advanceTimeBy(stepMs)
        }
        val counts = SweepCounts(built, composed, StacksLaneStats.builds - lanesBefore)
        println("stacks profile ${stepMs}ms: per step built=${counts.built / STEPS.toFloat()} cards=${counts.cards / STEPS.toFloat()} lanes=${counts.lanes / STEPS.toFloat()}")
        return counts
    }
}
