package jr.brian.core.ui.focus

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import jr.brian.core.ui.theme.JarnGlideOmega
import jr.brian.core.ui.theme.JarnMotion
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val GLIDE_SCROLL_NANOS_PER_SECOND = 1_000_000_000f
private const val GLIDE_SCROLL_BLOCKED_PX = 0.5f

/**
 * Scrolls [state] by D-pad steps. Each step adds to the distance still to go and keeps the current
 * speed, so a held direction scrolls steadily instead of restarting from rest on every repeat.
 */
@Stable
class JarnGlideScroll internal constructor(private val state: ScrollableState, private val scope: CoroutineScope) {
    private var axis = JarnGlideAxis(0f, 0f)
    private var reduced = false
    private var job: Job? = null

    fun step(by: Float, motion: JarnMotion) {
        axis = axis.copy(offset = axis.offset + by)
        reduced = motion.reduced
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                state.scroll { glide { delta -> scrollBy(delta) } }
            } finally {
                axis = JarnGlideAxis(0f, 0f)
            }
        }
    }

    private suspend fun glide(scrollBy: (Float) -> Float) {
        var last = withFrameNanos { it } - FIRST_FRAME_NANOS
        while (!axis.isSettled) {
            withFrameNanos { now ->
                val seconds = (now - last) / GLIDE_SCROLL_NANOS_PER_SECOND
                val next = if (reduced) JarnGlideAxis(0f, 0f) else jarnGlideStep(axis, seconds, JarnGlideOmega)
                val delta = axis.offset - next.offset
                val used = scrollBy(delta)
                axis = if (abs(used - delta) > GLIDE_SCROLL_BLOCKED_PX) JarnGlideAxis(0f, 0f) else next
                last = now
            }
        }
        if (axis.offset != 0f) scrollBy(axis.offset)
    }

    private companion object {
        const val FIRST_FRAME_NANOS = 16_666_667L
    }
}

@Composable
fun rememberJarnGlideScroll(state: ScrollableState): JarnGlideScroll {
    val scope = rememberCoroutineScope()
    return remember(state, scope) { JarnGlideScroll(state, scope) }
}
