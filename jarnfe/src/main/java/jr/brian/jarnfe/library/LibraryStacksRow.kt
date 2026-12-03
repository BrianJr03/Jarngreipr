package jr.brian.jarnfe.library

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themekit.LocalThemeArtFocus
import kotlin.math.floor
import kotlin.math.roundToInt

/** Where a pulled-out cover's art fills from, for the card a theme or the library draws. */
private const val STACKS_COVER_ASPECT = STACKS_COVER / STACKS_COVER_HEIGHT

/** A turned-out cover draws over its own spine and its neighbours. */
private const val STACKS_COVER_Z = 0.5f

private const val COVER_SLOT_KEY = "stacks-cover-"

/** A letter tab's letter, and whether it is the focused item's letter. */
@Immutable
internal data class StacksTabMark(val letter: String, val on: Boolean)

/**
 * The spines on screen and the covers turned out, laid out by hand: each is measured once at a
 * fixed size, and the glide only moves, tilts and lifts them, so scrolling never measures a spine
 * and a step recomposes only what changed.
 *
 * Covers come from a pool of [STACKS_COVER_SLOTS] slots that keep their game while it stays in
 * reach (see [stacksAssignSlots]): a step re-labels which slot holds the focus and swaps at most
 * one game, and no cover is ever rebuilt. Focus sits on the slot holding the focused game. While
 * [rapid] only [coverIndex], the last game it settled on (turned in by then, see
 * [StacksScroll.pullScale]), is wanted, so a fast sweep swaps nothing at all.
 */
@Composable
internal fun <T : Any> StacksRow(
    items: List<T>,
    content: LibraryShelfContent<T>,
    spine: LibraryStacksSpine<T>,
    scroll: StacksScroll,
    metrics: StacksMetrics,
    center: Int,
    coverIndex: Int,
    rapid: Boolean,
    tabs: ((Int) -> String)?,
    requesterFor: (String) -> FocusRequester,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val base by remember(scroll) { derivedStateOf { floor(scroll.position.value).toInt() } }
    val window = stacksWindow(base.toFloat(), items.size, metrics.before, metrics.after)
    val composed = remember(window, center) { (window.toList() + center).distinct().sorted() }
    val slots = rememberStacksCoverSlots(stacksCoverWants(center, base, items.size, rapid, coverIndex), items.size)
    val covers = slots.filter { it >= 0 }
    val focusTarget = if (rapid) coverIndex else center
    val centerRequester = requesterFor(content.itemKey(items[center]))
    val focusGroup = tabs?.invoke(center)
    val motion by rememberUpdatedState(JarnTheme.motion)
    val pick by rememberUpdatedState(onPick)
    val raised = JarnTheme.colors.raised
    val title = JarnTheme.colors.textHigh
    spine.sample?.let { sample -> StacksSettledSampling(window, rapid, scroll) { sample(window.map { items[it] }) } }
    Layout(
        modifier = modifier,
        content = {
            composed.forEach { index ->
                val item = items[index]
                val itemKey = content.itemKey(item)
                val caseBand = spine.caseBand?.invoke(item)
                key(itemKey) {
                    StacksItem(
                        pull = remember(scroll, index) { { scroll.pullOf(index) } },
                        metrics = metrics,
                        title = content.itemTitle(item),
                        label = spine.label(item),
                        colors = caseBand.let { band ->
                            stacksSpineColors(stacksSpineHue(itemKey), spine.tint?.invoke(item), raised, title, band?.case, band?.forGame ?: true)
                        },
                        tab = tabs?.takeIf { stacksStartsGroup(index, it) }?.invoke(index)?.let { StacksTabMark(it, it == focusGroup) },
                        onPick = remember(index) { { pick(index) } },
                        caseBand = caseBand,
                    )
                }
            }
            slots.forEachIndexed { slot, index ->
                if (index < 0) return@forEachIndexed
                key(COVER_SLOT_KEY + slot) {
                    StacksItemCover(
                        item = items[index],
                        content = content,
                        metrics = metrics,
                        pull = remember(scroll, index) { { scroll.pullOf(index) } },
                        requester = centerRequester.takeIf { index == focusTarget },
                        onClick = remember(index) { { pick(index) } },
                    )
                }
            }
        },
    ) { measurables, constraints ->
        val itemSize = Constraints.fixed(metrics.itemWidthPx, metrics.itemHeightPx)
        val coverSize = Constraints.fixed(metrics.itemWidthPx, metrics.coverHeightPx)
        val placeables = measurables.mapIndexed { slot, it -> it.measure(if (slot < composed.size) itemSize else coverSize) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val position = scroll.position.value
            val lefts = stacksLefts(position, window.first, window.last, metrics.anchorUnits, metrics.shape)
            val xOf = { index: Int ->
                if (index in window) metrics.px(lefts[index - window.first]) else stacksOffscreenX(index > window.last, metrics)
            }
            placeables.forEachIndexed { slot, placeable ->
                val isItem = slot < composed.size
                val index = if (isItem) composed[slot] else covers[slot - composed.size]
                placeStacksItem(placeable, xOf(index), index, scroll, metrics, motion.reduced, cover = !isItem)
            }
        }
    }
}

/** The cover pool's slots for [wanted], each keeping its game from the last composition while it can. */
@Composable
private fun rememberStacksCoverSlots(wanted: List<Int>, count: Int): IntArray {
    val last = remember { arrayOf(IntArray(STACKS_COVER_SLOTS) { -1 }) }
    val slots = remember(wanted, count) { stacksAssignSlots(last[0], wanted, count) }
    SideEffect { last[0] = slots }
    return slots
}

/** Where an item outside the window waits: just past the edge it will slide in from. */
private fun stacksOffscreenX(after: Boolean, metrics: StacksMetrics): Float =
    if (after) metrics.widthPx + metrics.px(STACKS_COVER) else -2 * metrics.px(STACKS_COVER)

/**
 * Places a spine (with its tab room) or a [cover] (level with the spine under it), tilted and
 * lifted together so a cover never drifts off its spine.
 */
private fun Placeable.PlacementScope.placeStacksItem(
    placeable: Placeable,
    x: Float,
    index: Int,
    scroll: StacksScroll,
    metrics: StacksMetrics,
    reduced: Boolean,
    cover: Boolean,
) {
    val origin = TransformOrigin(metrics.shape.spine / 2 / STACKS_COVER, 1f)
    val y = metrics.topPx + if (cover) metrics.tabPx else 0f
    val z = stacksZ(index, scroll.position.value) + if (cover) STACKS_COVER_Z else 0f
    placeable.placeWithLayer(x.roundToInt(), y.roundToInt(), z) {
        transformOrigin = origin
        if (reduced) return@placeWithLayer
        val position = scroll.position.value
        val pull = scroll.pullOf(index)
        rotationZ = stacksLean(index - position, scroll.velocity, pull, metrics.shape.leanDegrees)
        val float = if (pull > 0f) scroll.floatAmount.value else 0f
        val time = if (float > 0f) scroll.clockMs else 0L
        translationY = metrics.px(stacksLift(pull, float, time))
    }
}

@Composable
private fun StacksItem(
    pull: () -> Float,
    metrics: StacksMetrics,
    title: String,
    label: String?,
    colors: StacksSpineColors,
    tab: StacksTabMark?,
    onPick: () -> Unit,
    caseBand: StacksCaseBand?,
) {
    val pick by rememberUpdatedState(onPick)
    Box(Modifier.pointerInput(Unit) { detectTapGestures { pick() } }) {
        tab?.let { StacksTab(it, pull, metrics) }
        Box(Modifier.offset(y = metrics.tabRoom)) {
            StacksSpine(title, label, colors, pull, metrics, caseBand)
        }
    }
}

@Composable
private fun <T : Any> StacksItemCover(
    item: T,
    content: LibraryShelfContent<T>,
    metrics: StacksMetrics,
    pull: () -> Float,
    requester: FocusRequester?,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(metrics.dp(STACKS_COVER), metrics.dp(STACKS_COVER_HEIGHT))
            .graphicsLayer {
                val shown = pull()
                transformOrigin = TransformOrigin(0f, 0.5f)
                scaleX = stacksCoverScale(shown, metrics.shape)
                alpha = stacksCoverAlpha(shown)
            },
    ) {
        CompositionLocalProvider(LocalThemeArtFocus provides pull) {
            content.card(
                item,
                LibraryShelfSlotCard(
                    aspectRatio = STACKS_COVER_ASPECT,
                    modifier = content.itemModifier(item).then(requester?.let { Modifier.focusRequester(it) } ?: Modifier),
                    onClick = onClick,
                    description = content.itemTitle(item),
                    artAlpha = { 1f },
                ),
            )
        }
        StacksCoverShade(pull)
    }
}
