package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.LocalJarnTabsFocus
import jr.brian.core.ui.theme.JarnTheme
import kotlinx.coroutines.delay
import kotlin.math.floor

/** How dim the open lane's other tiles are, so the selected one reads without its ring. */
private const val LANE_TILE_DIM = 0.7f

/** How long a newly opened lane staggers its tiles' art in. */
private const val LANE_STAGGER_WINDOW_MS = 600L

/**
 * An open lane's tile: [width] wide at [aspect], [gap] apart, [visible] of them across the row.
 * The size is fixed while the lane is open, so a lane switch never resizes its tiles.
 */
internal data class LaneTileSize(val width: Dp, val aspect: Float, val gap: Dp, val visible: Int)

/**
 * The open lane: its name and count, then a row of tiles at [itemAspect]. [focused] is the
 * selected tile; the row scrolls so one tile shows before it, and it takes focus there when the
 * Library hands content focus (see [libraryContentTakesFocus]). Its height is fixed, so opening
 * it costs one layout, not one per animation frame.
 */
@Composable
internal fun LibraryOpenLane(
    lane: LibraryLane,
    focused: Int,
    itemAspect: Float,
    refocusSignal: Int,
    handles: LaneHandles,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
        LaneOpenHeading(lane)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val gap = JarnTheme.space.md
            val tileWidth = maxHeight * itemAspect
            val visible = floor((maxWidth / (tileWidth + gap))).toInt().coerceAtLeast(1)
            val size = remember(tileWidth, itemAspect, gap, visible) { LaneTileSize(tileWidth, itemAspect, gap, visible) }
            LaneTiles(lane, focused, size, refocusSignal, handles)
        }
    }
}

@Composable
private fun LaneOpenHeading(lane: LibraryLane) {
    Row(
        Modifier.padding(horizontal = JarnTheme.space.stageMargin),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
        verticalAlignment = Alignment.Bottom,
    ) {
        JarnText(lane.title, JarnTheme.type.heading, JarnTheme.colors.textHigh, maxLines = 1)
        LaneCount(lane)
    }
}

@Composable
private fun LaneTiles(
    lane: LibraryLane,
    focused: Int,
    size: LaneTileSize,
    refocusSignal: Int,
    handles: LaneHandles,
) {
    val focus = handles.focus
    val firstShown = laneRowOffset(lane.games.size, focused, size.visible)
    val rowState = rememberLazyListState(firstShown)
    var staggering by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(LANE_STAGGER_WINDOW_MS)
        staggering = false
    }
    LaneScrollsAndTakesFocus(lane, focused, size.visible, refocusSignal, rowState, focus)
    LazyRow(
        state = rowState,
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(size.gap),
        contentPadding = PaddingValues(horizontal = JarnTheme.space.stageMargin),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(lane.games, key = { _, game -> game.id }) { index, game ->
            val selected = index == focused
            val delayMs = if (staggering) laneTileArtDelay(index, firstShown, size.visible) else 0L
            LaneTile(game, index, selected, delayMs, size, focus.tile(game.id), handles)
        }
    }
}

/**
 * One tile. Its art waits [delayMs] after the lane opens, so a lane switch composes a cover or two
 * per frame instead of a whole row at once; the selected tile never waits, since focus lands on it.
 */
@Composable
private fun LaneTile(
    game: JarnLibraryGame,
    index: Int,
    selected: Boolean,
    delayMs: Long,
    size: LaneTileSize,
    requester: FocusRequester,
    handles: LaneHandles,
) {
    var ready by remember(game.id) { mutableStateOf(delayMs <= 0L) }
    if (!ready && delayMs > 0L) {
        LaunchedEffect(game.id) {
            delay(delayMs)
            ready = true
        }
    }
    val modifier = Modifier
        .width(size.width)
        .fillMaxHeight()
        .focusRequester(requester)
        .graphicsLayer { alpha = if (selected) 1f else LANE_TILE_DIM }
    if (ready || selected) {
        val actions = handles.actions
        handles.content.tile(game, modifier, size.aspect) { if (selected) actions.play(game) else actions.choose(index) }
    } else {
        LaneTilePlaceholder(modifier)
    }
}

@Composable
private fun LaneTilePlaceholder(modifier: Modifier) {
    Box(modifier.clip(JarnTheme.radius.smShape).background(JarnTheme.colors.surface))
}

/** Scrolls the open lane to the selected tile, then moves focus onto it the way the shelf does. */
@Composable
private fun LaneScrollsAndTakesFocus(
    lane: LibraryLane,
    focused: Int,
    visible: Int,
    refocusSignal: Int,
    rowState: LazyListState,
    focus: LanesFocus,
) {
    val motion = JarnTheme.motion
    val tabsFocus = LocalJarnTabsFocus.current
    val gate = LocalLibraryRevealGate.current
    val game = lane.games.getOrNull(focused) ?: return
    LaunchedEffect(lane.key, game.id, refocusSignal, tabsFocus.handoffs) {
        val offset = laneRowOffset(lane.games.size, focused, visible)
        if (motion.reduced) rowState.scrollToItem(offset) else rowState.animateScrollToItem(offset)
        withFrameNanos { }
        gate.whenOpen {
            libraryContentTakesFocus(gate.forcing, tabsFocus.hasFocus, LibraryLaunchFocus.isPending) &&
                LibraryLaunchFocus.settle { runCatching { focus.tile(game.id).requestFocus() }.getOrDefault(false) }
        }
    }
}
