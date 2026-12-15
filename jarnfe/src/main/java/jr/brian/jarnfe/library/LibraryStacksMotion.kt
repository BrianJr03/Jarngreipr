package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import jr.brian.core.ui.theme.JarnMotion
import jr.brian.core.ui.theme.JarnTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Close enough to an item, in items, for the glide to call it settled. */
private const val STACKS_SETTLED_ITEMS = 0.001f

/**
 * Where the shelf is, in items: 3.5 is halfway from the fourth item to the fifth. [floatAmount]
 * eases the focused cover's bob in once the shelf settles, and [clockMs] times the bob.
 */
@Stable
internal class StacksScroll(initial: Float) {
    val position = Animatable(initial)
    val floatAmount = Animatable(0f)
    var clockMs by mutableLongStateOf(0L)

    /** How far covers may turn out: 1 normally, 0 while a fast sweep keeps them all in. */
    val pullScale = Animatable(1f)

    /** How far [index] is turned out right now; reading it ties a layer to the glide. */
    fun pullOf(index: Int): Float = stacksPull(index, position.value, pullScale.value)

    /** How far [index]'s slot is open, straight rather than eased, so slot widths stay in step. */
    fun openOf(index: Int): Float = stacksOpen(index, position.value) * pullScale.value

    /** Items per second, and none once the shelf has stopped, so no spine keeps leaning. */
    val velocity: Float get() = if (position.isRunning) position.velocity else 0f

    suspend fun moveTo(index: Int, move: StacksMove, motion: JarnMotion) {
        val target = index.toFloat()
        when (move) {
            StacksMove.Snap -> position.snapTo(target)
            StacksMove.Glide -> position.animateTo(target, motion.glide(STACKS_SETTLED_ITEMS))
            StacksMove.Jump -> position.animateTo(target, motion.listJump.spec())
            StacksMove.Spin -> position.animateTo(target, motion.listSpin.spec())
        }
    }
}

private data class StacksTarget(val index: Int, val cause: StacksCause, val spinning: Boolean)

/**
 * Moves the shelf to [center] as [cause] asks (see [stacksMoveFor]). The collector stays running,
 * so a held direction retargets the glide without losing its speed. A spin moves the shelf itself.
 */
@Composable
internal fun StacksFollowsCenter(scroll: StacksScroll, center: Int, cause: StacksCause, spinning: Boolean) {
    val motion by rememberUpdatedState(JarnTheme.motion)
    val target by rememberUpdatedState(StacksTarget(center, cause, spinning))
    LaunchedEffect(scroll) {
        snapshotFlow { target }.collect { next ->
            if (next.spinning) return@collect
            val move = stacksMoveFor(scroll.position.value, next.index, next.cause)
            launch { scroll.moveTo(next.index, move, motion) }
        }
    }
}

/**
 * The focused cover's bob, when [enabled]: it eases in over [STACKS_FLOAT_SETTLE_MS] once the shelf
 * stops and out again as it moves. The clock only ticks while the cover floats.
 */
@Composable
internal fun StacksFloat(scroll: StacksScroll, enabled: Boolean) {
    val floating = enabled && !scroll.position.isRunning
    LaunchedEffect(scroll, floating) {
        launch {
            scroll.floatAmount.animateTo(
                if (floating) 1f else 0f,
                tween(STACKS_FLOAT_SETTLE_MS, easing = LinearEasing),
            )
        }
        if (floating) while (true) withFrameMillis { scroll.clockMs = it }
    }
}

/**
 * Notices a fast sweep: a focus change within [STACKS_RAPID_MS] of the one before sets [setRapid],
 * and a pause that long clears it. While rapid every cover turns in, and they turn back out
 * once the sweep ends, so a held or hammered direction slides spines and builds no covers.
 */
@Composable
internal fun StacksRapid(center: Int, scroll: StacksScroll, rapid: Boolean, setRapid: (Boolean) -> Unit) {
    val lastChange = remember { longArrayOf(Long.MIN_VALUE / 2) }
    val motion by rememberUpdatedState(JarnTheme.motion)
    LaunchedEffect(center) {
        val now = withFrameMillis { it }
        if (now - lastChange[0] < STACKS_RAPID_MS) setRapid(true)
        lastChange[0] = now
        delay(STACKS_RAPID_MS)
        setRapid(false)
    }
    LaunchedEffect(scroll, rapid) {
        scroll.pullScale.animateTo(if (rapid) 0f else 1f, motion.small.spec())
    }
}

/**
 * Runs [jump] on the shelf. A spin starts at least [LIBRARY_SPIN_MIN_STEPS] items away and eases
 * along the list to the game, holding Now and focus until it lands. Any press lands it at once.
 * A plain jump eases there like a letter jump (see [stacksMoveFor]), so a move made from the
 * Deck reads as the shelf travelling rather than a cut.
 */
@Composable
internal fun StacksJump(
    jump: LibraryJump?,
    scroll: StacksScroll,
    targetIndex: Int,
    count: Int,
    landing: LibraryJumpLanding,
    choose: (Int) -> Unit,
    setSpinning: (Boolean) -> Unit,
    onLanded: (String) -> Unit,
) {
    val token = JarnTheme.motion.listSpin
    val land by rememberUpdatedState(onLanded)
    LaunchedEffect(jump?.id) {
        val request = jump ?: return@LaunchedEffect
        if (targetIndex < 0) {
            land(request.gameId)
            return@LaunchedEffect
        }
        if (!request.spin || token.durationMillis == 0) {
            choose(targetIndex)
            land(request.gameId)
            return@LaunchedEffect
        }
        val from = scroll.position.value.roundToInt()
        val start = librarySpinStartRow(from, targetIndex, count - 1, LIBRARY_SPIN_MIN_STEPS)
        setSpinning(true)
        choose(targetIndex)
        val run = launch {
            scroll.position.snapTo(start.toFloat())
            scroll.position.animateTo(targetIndex.toFloat(), token.spec())
        }
        landing.landNow = { run.cancel() }
        run.join()
        landing.landNow = null
        scroll.position.snapTo(targetIndex.toFloat())
        setSpinning(false)
        land(request.gameId)
    }
}
