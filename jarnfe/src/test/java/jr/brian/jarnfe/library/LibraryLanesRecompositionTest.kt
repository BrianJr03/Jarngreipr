package jr.brian.jarnfe.library

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.input.JarnInputRouter
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.ProvideJarnInput
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SYSTEMS = 8
private const val GAMES_PER_SYSTEM = 40
private const val STEPS = 12

/** The jank check's single taps, each left to settle. */
private const val TAP_STEP_MS = 600L

/** The jank check's fast taps on Android 13, standing in for a held direction. */
private const val FAST_STEP_MS = 150L

/** Most tiles a lane switch may build or recompose: the new row's visible tiles, then their art. */
private const val TILES_PER_SWITCH = 24

/** Most strip thumbnails a switch may build: the lane that closes and one that scrolls into view. */
private const val MINIS_PER_SWITCH = 2 * LANE_STRIP_WINDOW

/** One frame at 60 Hz, and enough of them to cover a switch's staggered art. */
private const val FRAME_MS = 16L
private const val FRAMES_AFTER_SWITCH = 60

/** Most covers (tiles and strip thumbnails) one frame may build after a switch. */
private const val PEAK_COVERS_PER_FRAME = 8

private class LanesSweepCounts(val tilesBuilt: Int, val tilesComposed: Int, val minisBuilt: Int)

/**
 * Off-device profile of the jank check's between-lanes sweep: the open lane steps down and back up
 * one lane at a time, and the test counts tiles and strip thumbnails built and recomposed. A lane
 * switch builds one row once; nothing recomposes per animation frame.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w1280dp-h720dp")
class LibraryLanesRecompositionTest {
    @get:Rule
    val rule = createComposeRule()

    private val testSystems = List(SYSTEMS) { JarnLibrarySystem("sys$it", "System $it", GAMES_PER_SYSTEM) }
    private val testGames = testSystems.flatMap { system ->
        List(GAMES_PER_SYSTEM) { JarnLibraryGame("${system.id}-$it", system.id, "Game %02d".format(it)) }
    }

    @Before
    fun forgetLane() {
        LibraryLanesMemory.laneKey = null
    }

    @Test
    fun `single taps between lanes build one row each and never recompose per frame`() {
        val counts = sweep(TAP_STEP_MS)
        assertTrue("tiles built: ${counts.tilesBuilt}", counts.tilesBuilt <= STEPS * TILES_PER_SWITCH)
        assertTrue("tiles composed: ${counts.tilesComposed}", counts.tilesComposed <= STEPS * TILES_PER_SWITCH * 2)
        assertTrue("thumbnails built: ${counts.minisBuilt}", counts.minisBuilt <= STEPS * MINIS_PER_SWITCH)
    }

    @Test
    fun `fast steps between lanes stay within the same budget`() {
        val counts = sweep(FAST_STEP_MS)
        assertTrue("tiles built: ${counts.tilesBuilt}", counts.tilesBuilt <= STEPS * TILES_PER_SWITCH)
        assertTrue("tiles composed: ${counts.tilesComposed}", counts.tilesComposed <= STEPS * TILES_PER_SWITCH * 2)
        assertTrue("thumbnails built: ${counts.minisBuilt}", counts.minisBuilt <= STEPS * MINIS_PER_SWITCH)
    }

    @Test
    fun `a lane switch spreads its covers over frames instead of building them in one`() {
        var built = 0
        val content = countingContent(onBuilt = { built++ })
        val library = show(content)
        rule.mainClock.advanceTimeBy(2000)
        var peak = 0
        rule.runOnUiThread {
            LibraryLanesMemory.laneKey = testSystems[3].id
            Snapshot.sendApplyNotifications()
        }
        repeat(FRAMES_AFTER_SWITCH) {
            val before = built
            rule.mainClock.advanceTimeBy(FRAME_MS)
            peak = maxOf(peak, built - before)
        }
        println("lanes profile: most covers built in one frame after a switch=$peak (library ${library.state.allGames.items.size} games)")
        assertTrue("most covers built in one frame: $peak", peak <= PEAK_COVERS_PER_FRAME)
    }

    private fun countingContent(onBuilt: () -> Unit) = LanesContent(
        tile = { _, modifier, _, _ ->
            DisposableEffect(Unit) {
                onBuilt()
                onDispose { }
            }
            Box(modifier.focusable())
        },
        mini = {
            DisposableEffect(Unit) {
                onBuilt()
                onDispose { }
            }
        },
    )

    private fun show(content: LanesContent): JarnLibraryStore {
        val library = JarnLibraryStore().apply {
            onPlay = {}
            update { copy(systems = JarnLibraryFeed.ready(testSystems), allGames = JarnLibraryFeed.ready(testGames)) }
        }
        val primary = ThemePrimary.Lanes(ThemeRect(0f, 0f, 1f, 1f), openHeight = 0.6f, closedHeight = 0.1f)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Stage) {
                    Box(Modifier.fillMaxSize()) { LibraryLanes(library, primary, content) }
                }
            }
        }
        return library
    }

    private fun sweep(stepMs: Long): LanesSweepCounts {
        var tilesBuilt = 0
        var tilesComposed = 0
        var minisBuilt = 0
        val content = LanesContent(
            tile = { _, modifier, _, _ ->
                DisposableEffect(Unit) {
                    tilesBuilt++
                    onDispose { }
                }
                SideEffect { tilesComposed++ }
                Box(modifier.focusable())
            },
            mini = {
                DisposableEffect(Unit) {
                    minisBuilt++
                    onDispose { }
                }
            },
        )
        val library = JarnLibraryStore().apply {
            onPlay = {}
            update { copy(systems = JarnLibraryFeed.ready(testSystems), allGames = JarnLibraryFeed.ready(testGames)) }
        }
        val primary = ThemePrimary.Lanes(ThemeRect(0f, 0f, 1f, 1f), openHeight = 0.6f, closedHeight = 0.1f)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            JarnTheme {
                ProvideJarnInput(JarnInputRouter(), JarnScreen.Stage) {
                    Box(Modifier.fillMaxSize()) { LibraryLanes(library, primary, content) }
                }
            }
        }
        rule.mainClock.advanceTimeBy(2000)
        println("lanes profile ${stepMs}ms: warm-up tiles built=$tilesBuilt composed=$tilesComposed minis=$minisBuilt")
        tilesBuilt = 0
        tilesComposed = 0
        minisBuilt = 0
        val keys = testSystems.map { it.id }
        val path = (1..STEPS / 2).map { keys[it] } + (STEPS / 2 - 1 downTo 0).map { keys[it] }
        path.forEach { key ->
            rule.runOnUiThread {
                LibraryLanesMemory.laneKey = key
                Snapshot.sendApplyNotifications()
            }
            rule.mainClock.advanceTimeBy(stepMs)
        }
        rule.mainClock.advanceTimeBy(1000)
        val counts = LanesSweepCounts(tilesBuilt, tilesComposed, minisBuilt)
        println(
            "lanes profile ${stepMs}ms: per switch tiles built=${tilesBuilt / STEPS.toFloat()} " +
                "composed=${tilesComposed / STEPS.toFloat()} minis=${minisBuilt / STEPS.toFloat()}",
        )
        return counts
    }
}
