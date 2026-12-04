package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** The layout id the Stacks companion is offered under. */
internal const val STACKS_COMPANION_ID = "stacks"

/**
 * What the Shelf map on the Deck needs from the Stacks shelf on the Stage: the games in shelf
 * order, the letter stops, how many spines show each side of the focus, and the live shelf
 * position. The two windows share one process, so the map reads the shelf's own glide. [moveTo]
 * moves the shelf to a game, easing there when [eased] (a map stop) or following at once (a
 * finger scrubbing).
 */
@Stable
internal class StacksShelfMap {
    var keys by mutableStateOf<List<String>>(emptyList())
        private set
    var stops by mutableStateOf<List<StacksMapStop>>(emptyList())
        private set
    var before by mutableIntStateOf(0)
        private set
    var after by mutableIntStateOf(0)
        private set
    var center by mutableIntStateOf(0)
        private set
    private var scroll by mutableStateOf<StacksScroll?>(null)

    /** A game spine's body colour by its key, as its case shows it, or null to keep the hashed hue. */
    var coverTint by mutableStateOf<(String) -> Color?>({ null })
    private var mover: (Int, Boolean) -> Unit = { _, _ -> }

    val count: Int get() = keys.size

    /** Where the shelf is right now, in games; reading it ties a drawing to the glide. */
    val position: Float get() = scroll?.position?.value ?: center.toFloat()

    fun moveTo(index: Int, eased: Boolean) {
        if (index in keys.indices) mover(index, eased)
    }

    fun update(
        keys: List<String>,
        stops: List<StacksMapStop>,
        before: Int,
        after: Int,
        center: Int,
        scroll: StacksScroll,
        mover: (Int, Boolean) -> Unit,
    ) {
        if (this.keys != keys) this.keys = keys
        if (this.stops != stops) this.stops = stops
        this.before = before
        this.after = after
        this.center = center
        this.scroll = scroll
        this.mover = mover
    }
}

/** Keeps [map] in step with the shelf after each composition. */
@Composable
internal fun <T : Any> StacksMapFeed(
    map: StacksShelfMap,
    items: List<T>,
    itemKey: (T) -> String,
    groupAt: ((Int) -> String)?,
    metrics: StacksMetrics,
    center: Int,
    scroll: StacksScroll,
    moveTo: (Int, Boolean) -> Unit,
) {
    val keys = remember(items) { items.map(itemKey) }
    val stops = remember(items, groupAt != null) { stacksMapStops(items.size, groupAt) }
    val mover by rememberUpdatedState(moveTo)
    SideEffect {
        map.update(keys, stops, metrics.before, metrics.after, center, scroll) { index, eased -> mover(index, eased) }
    }
}
