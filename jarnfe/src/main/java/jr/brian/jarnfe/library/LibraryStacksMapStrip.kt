package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.jarnFocus
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal const val STACKS_MAP_TAG = "stacks_map"

private val TrackHeight = STACKS_MAP_TRACK_DP.dp
private val MarksHeight = 18.dp
private val MarkGap = 16.dp
private val CaretWidth = 3.dp
private val BarGap = 1.5.dp
private val BarFloor = STACKS_MAP_BAR_INSET_DP.dp
private val WindowInset = 3.dp
private val WindowStroke = 2.dp
private val CalloutLift = 26.dp
private const val BAR_TINT_ALPHA = 0.45f
private const val BAR_SATURATION = 0.55f
private const val BAR_LIGHTNESS = 0.45f
private const val WINDOW_EDGE_ALPHA = 0.7f
private const val WINDOW_FILL_ALPHA = 0.09f

/**
 * The Shelf map strip: every game as a mini spine, the Stage's view as a bracket, the caret on the
 * focused game and the letter marks under it. Focused, Left and Right step the caret by letter
 * and its callout shows the letter; A moves the shelf to the caret ([onOpen]) and the Stage takes
 * over. The shelf itself only moves on A. A tap or drag scrubs the shelf at once and leaves the
 * controller where it is. Down goes to [playEntry].
 */
@Composable
internal fun StacksMapStrip(
    map: StacksShelfMap,
    mapFocus: FocusRequester,
    playEntry: FocusRequester,
    onOpen: (Int) -> Unit,
    onFocused: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(map.center) }
    val caret = remember { Animatable(map.center.toFloat()) }
    StacksCaretGlide(caret, { target })
    val stops = map.stops
    val shownStop = stacksMapStopOf(stops, if (focused) target else map.center)
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(TrackHeight)) {
            StacksMapTrack(
                map = map,
                caret = { if (focused) caret.value else map.position },
                focused = focused,
                modifier = Modifier
                    .testTag(STACKS_MAP_TAG)
                    .focusRequester(mapFocus)
                    .focusProperties { down = playEntry }
                    .onFocusChanged { state ->
                        if (state.isFocused && !focused) target = map.center
                        focused = state.isFocused
                        onFocused(state.isFocused)
                    }
                    .stacksCaretKeys(enabled = focused) { forward ->
                        stacksMapStep(stops, target, forward)?.let { target = it.index }
                    }
                    .stacksMapScrub(map),
                onOpen = { onOpen(target) },
            )
            if (focused && shownStop != null) StacksCaretCallout(shownStop.label, { caret.value }, map.count)
        }
        StacksMapMarks(stops, map.count, shownStop)
    }
}

/** The caret glides to [target] as the D-pad steps it, keeping its speed while a direction is held. */
@Composable
private fun StacksCaretGlide(caret: Animatable<Float, *>, target: () -> Int) {
    val motion by rememberUpdatedState(JarnTheme.motion)
    LaunchedEffect(caret) {
        snapshotFlow { target() }.collect { next ->
            launch { caret.animateTo(next.toFloat(), motion.glide()) }
        }
    }
}

private fun Modifier.stacksCaretKeys(enabled: Boolean, onStep: (forward: Boolean) -> Unit): Modifier =
    onPreviewKeyEvent { event ->
        if (!enabled) return@onPreviewKeyEvent false
        val forward = when (event.key) {
            Key.DirectionRight -> true
            Key.DirectionLeft -> false
            else -> return@onPreviewKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) onStep(forward)
        true
    }

/** A finger on the map moves the shelf under it, at once, as long as it stays down. */
private fun Modifier.stacksMapScrub(map: StacksShelfMap): Modifier = pointerInput(map) {
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        map.moveTo(stacksMapIndexAt(down.position.x, map.count, size.width.toFloat()), eased = false)
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull() ?: break
            if (!change.pressed) break
            change.consume()
            map.moveTo(stacksMapIndexAt(change.position.x, map.count, size.width.toFloat()), eased = false)
        }
    }
}

@Composable
private fun StacksMapTrack(
    map: StacksShelfMap,
    caret: () -> Float,
    focused: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
) {
    val shape = JarnTheme.radius.smShape
    val source = remember { MutableInteractionSource() }
    val description = stringResource(R.string.jarnfe_stacks_map_description, map.count)
    Box(
        modifier
            .fillMaxSize()
            .jarnFocus(JarnTheme.radius.mdShape, source)
            .focusable(interactionSource = source)
            .stacksMapConfirm(onOpen)
            .semantics { contentDescription = description }
            .clip(shape)
            .background(JarnTheme.colors.surface),
    ) {
        StacksMapBars(map)
        StacksMapOverlay(map, caret, focused)
    }
}

/**
 * A on the map opens the caret's game on the Stage. The map takes no click, so a tap only scrubs
 * and never hands control to the Stage.
 */
private fun Modifier.stacksMapConfirm(onOpen: () -> Unit): Modifier = onKeyEvent { event ->
    if (event.key !in StacksMapConfirmKeys) return@onKeyEvent false
    if (event.type == KeyEventType.KeyUp) onOpen()
    true
}

private val StacksMapConfirmKeys = setOf(Key.ButtonA, Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

/**
 * Every game as a bar, drawn once for the list and the size into its own layer, so the glide and
 * the caret never redraw them. Past one bar per [STACKS_MAP_MIN_BAR_PX], a bar stands for a bucket
 * of neighbouring games and takes its first game's colour and height.
 */
@Composable
private fun BoxScope.StacksMapBars(map: StacksShelfMap) {
    val raised = JarnTheme.colors.raised
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer()
            .drawWithCache {
                val keys = map.keys
                val bars = stacksMapBars(keys.size, size.width)
                val slot = if (bars > 0) size.width / bars else 0f
                val gap = if (slot > BarGap.toPx() * 2) BarGap.toPx() else 0f
                val floor = size.height - BarFloor.toPx()
                val rects = (0 until bars).map { bar ->
                    val key = keys[stacksMapBucketStart(bar, bars, keys.size)]
                    val height = stacksMapBarHeightDp(key).dp.toPx()
                    val tint = map.coverTint(key)?.copy(alpha = STACKS_COVER_MIX)
                        ?: Color.hsl(stacksSpineHue(key), BAR_SATURATION, BAR_LIGHTNESS, BAR_TINT_ALPHA)
                    Triple(Offset(bar * slot, floor - height), Size(slot - gap, height), tint)
                }
                onDrawBehind {
                    rects.forEach { (topLeft, barSize, tint) ->
                        drawRect(raised, topLeft, barSize)
                        drawRect(tint, topLeft, barSize)
                    }
                }
            },
    )
}

/** The bracket over what the Stage shows and the caret, redrawn as the shelf glides. */
@Composable
private fun BoxScope.StacksMapOverlay(map: StacksShelfMap, caret: () -> Float, focused: Boolean) {
    val colors = JarnTheme.colors
    val caretColor = if (focused) colors.accent else colors.textMid
    Box(
        Modifier
            .matchParentSize()
            .drawBehind {
                val count = map.count
                if (count == 0) return@drawBehind
                val window = stacksMapWindow(map.position, map.before, map.after, count)
                val inset = WindowInset.toPx()
                val left = stacksMapX(window.start, count, size.width) - inset
                val right = stacksMapX(window.endInclusive, count, size.width) + inset
                val radius = CornerRadius(inset * 2)
                drawRoundRect(colors.accent.copy(alpha = WINDOW_FILL_ALPHA), Offset(left, inset), Size(right - left, size.height - inset * 2), radius)
                drawRoundRect(
                    colors.accent.copy(alpha = WINDOW_EDGE_ALPHA),
                    Offset(left, inset),
                    Size(right - left, size.height - inset * 2),
                    radius,
                    style = Stroke(WindowStroke.toPx()),
                )
                val x = stacksMapX(caret(), count, size.width)
                drawRect(caretColor, Offset(x - CaretWidth.toPx() / 2, 0f), Size(CaretWidth.toPx(), size.height))
            },
    )
}

/** While the map has focus, the caret's letter rides above it so the player knows where A goes. */
@Composable
private fun BoxScope.StacksCaretCallout(label: String, caret: () -> Float, count: Int) {
    val colors = JarnTheme.colors
    JarnText(
        text = label,
        style = JarnTheme.baseType.captionStrong,
        color = colors.onAccent,
        maxLines = 1,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints())
                val width = constraints.maxWidth.toFloat()
                val x = (stacksMapX(caret(), count, width) - placeable.width / 2f).coerceIn(0f, (width - placeable.width).coerceAtLeast(0f))
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place(x.roundToInt(), -CalloutLift.roundToPx())
                }
            }
            .background(colors.accent, JarnTheme.radius.smShape)
            .padding(horizontal = JarnTheme.space.sm, vertical = 2.dp),
    )
}

/** The letters under the map, thinned so they never crowd, with the focused game's letter lit. */
@Composable
private fun StacksMapMarks(stops: List<StacksMapStop>, count: Int, lit: StacksMapStop?) {
    val colors = JarnTheme.colors
    val minGap = with(LocalDensity.current) { MarkGap.toPx() }
    Layout(
        modifier = Modifier.fillMaxWidth().height(MarksHeight),
        content = {
            stops.forEach { stop ->
                JarnText(
                    text = stop.label,
                    style = JarnTheme.baseType.captionStrong,
                    color = if (stop == lit) colors.accent else colors.textLow,
                    maxLines = 1,
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth.toFloat()
        val shown = stacksMapMarks(stops, count, width, minGap).toSet()
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { slot, placeable ->
                val stop = stops[slot]
                if (stop !in shown) return@forEachIndexed
                val x = stacksMapX(stop.index.toFloat(), count, width) - placeable.width / 2f
                placeable.place(x.roundToInt().coerceIn(0, (constraints.maxWidth - placeable.width).coerceAtLeast(0)), 0)
            }
        }
    }
}
