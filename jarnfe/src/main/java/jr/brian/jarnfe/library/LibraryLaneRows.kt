package jr.brian.jarnfe.library

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import kotlinx.coroutines.delay

private const val LANE_STRIP_DIM = 0.55f
private const val LEFT_OFF_PULSE_LOW = 0.6f
private const val LEFT_OFF_PULSE_MS = 1400
private const val STRIP_DRIFT_MS = 9000
private val StripDrift = 6.dp
private val MiniWidth = 22.dp
private val MiniHeight = 30.dp
private val MiniGap = 3.dp
private val MiniMark = 2.dp

/** Strip thumbnails bring in their art a step apart, so a lane closing builds a few covers a frame. */
private const val LANE_MINI_STAGGER_MS = 16L

/**
 * A closed lane: a bar with its name, a strip of thumbnails around the game it was left on
 * ([showStrip]), that game's name ([showLeftOff]) and its count. A tap opens it. With
 * [idleMotion] the strip drifts slowly and the left off mark pulses.
 */
@Composable
internal fun LibraryClosedLane(
    lane: LibraryLane,
    index: Int,
    leftOff: Int,
    showStrip: Boolean,
    showLeftOff: Boolean,
    idleMotion: Boolean,
    handles: LaneHandles,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = JarnTheme.space.lg)
            .clip(JarnTheme.radius.mdShape)
            .background(JarnTheme.colors.surface)
            .focusProperties { canFocus = false }
            .clickable { handles.actions.openLane(index) }
            .padding(horizontal = JarnTheme.space.md),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        JarnText(lane.title, JarnTheme.type.labelStrong, JarnTheme.colors.textMid, Modifier.weight(1f, fill = false), maxLines = 1)
        if (showStrip) LaneStrip(lane, leftOff, idleMotion, handles.content, Modifier.weight(1f))
        if (showLeftOff) LaneLeftOff(lane.games.getOrNull(leftOff))
        LaneCount(lane)
    }
}

@Composable
internal fun LaneCount(lane: LibraryLane) {
    val count = lane.games.size
    val text = if (lane.isRecent) {
        stringResource(R.string.jarnfe_lanes_recent_count, count)
    } else {
        pluralStringResource(R.plurals.jarnfe_library_game_count, count, count)
    }
    JarnText(text, JarnTheme.type.caption, JarnTheme.colors.textLow, maxLines = 1)
}

@Composable
private fun LaneLeftOff(game: JarnLibraryGame?) {
    game ?: return
    JarnText(
        text = stringResource(R.string.jarnfe_lanes_left_off, heroTitle(game.title)),
        style = JarnTheme.type.caption,
        color = JarnTheme.colors.textLow,
        maxLines = 1,
    )
}

/**
 * Thumbnails around the left off game: as many as the strip shows, at most [LANE_STRIP_WINDOW].
 * Nothing is composed until the strip knows its width, so a lane closing never builds covers it
 * would clip away.
 */
@Composable
private fun LaneStrip(lane: LibraryLane, leftOff: Int, idleMotion: Boolean, content: LanesContent, modifier: Modifier) {
    val drift = laneIdleValue(idleMotion, 0f, 1f, STRIP_DRIFT_MS)
    val pulse = laneIdleValue(idleMotion, 1f, LEFT_OFF_PULSE_LOW, LEFT_OFF_PULSE_MS)
    val density = LocalDensity.current
    var fit by remember { mutableIntStateOf(0) }
    Row(
        modifier
            .height(MiniHeight)
            .onSizeChanged { fit = with(density) { laneStripFit(it.width.toDp().value, MiniWidth.value, MiniGap.value) } }
            .clip(JarnTheme.radius.smShape)
            .graphicsLayer { translationX = -drift() * StripDrift.toPx() },
        horizontalArrangement = Arrangement.spacedBy(MiniGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (fit > 0) {
            val range = laneStripRange(lane.games.size, leftOff, minOf(LANE_STRIP_WINDOW, fit))
            range.forEach { index ->
                val delayMs = (index - range.first) * LANE_MINI_STAGGER_MS
                LaneMini(lane.games[index], marked = index == leftOff, markAlpha = pulse, delayMs = delayMs, content = content)
            }
        }
    }
}

@Composable
private fun LaneMini(game: JarnLibraryGame, marked: Boolean, markAlpha: () -> Float, delayMs: Long, content: LanesContent) {
    val shape = JarnTheme.radius.smShape
    var ready by remember(game.id) { mutableStateOf(delayMs <= 0L) }
    if (!ready) {
        LaunchedEffect(game.id) {
            delay(delayMs)
            ready = true
        }
    }
    Box(
        Modifier
            .width(MiniWidth)
            .height(MiniHeight)
            .graphicsLayer { alpha = if (marked) markAlpha() else LANE_STRIP_DIM }
            .then(if (marked) Modifier.border(MiniMark, JarnTheme.colors.focus, shape) else Modifier)
            .clip(shape),
    ) { if (ready) content.mini(this, game) }
}

/**
 * A value that swings between [from] and [to] while [idleMotion] is on and motion isn't reduced,
 * else stays at [from]. Read it in a draw or layer block so it never recomposes the lane.
 */
@Composable
private fun laneIdleValue(idleMotion: Boolean, from: Float, to: Float, periodMs: Int): () -> Float {
    if (!idleMotion || JarnTheme.motion.ambientReduced) return { from }
    val transition = rememberInfiniteTransition(label = "laneIdle")
    val value by transition.animateFloat(
        initialValue = from,
        targetValue = to,
        animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "laneIdleValue",
    )
    return { value }
}
