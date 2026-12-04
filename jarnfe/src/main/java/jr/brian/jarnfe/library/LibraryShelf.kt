package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.ui.focus.LocalJarnTabsFocus
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themekit.LocalThemeArtFocus
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SHELF_SETTLED_PX = 0.5f
internal const val SHELF_SETTLED_FRACTION = 0.001f

/**
 * What the shelf hands a card: its slot shape, focus and click wiring, how dim its art is, how the
 * art fills it ([artFit], null for the card's own way), which system picture a theme shows
 * ([artKind]) and whether a [plate] sits behind the art.
 */
internal class LibraryShelfSlotCard(
    val aspectRatio: Float,
    val modifier: Modifier,
    val onClick: () -> Unit,
    val description: String,
    val artAlpha: () -> Float,
    val artFit: ThemeFit? = null,
    val artKind: SystemArtKind? = null,
    val plate: Boolean = true,
)

/**
 * What a shelf shows for one item. [onOpen] runs for A, or a tap on the centered card. [headline]
 * is the line under the centered card and [caption] an optional second line. With
 * [showsCaption] off neither shows, and the card takes their room. [card] draws one
 * item, by default [art] on a card.
 */
internal class LibraryShelfContent<T>(
    val itemKey: (T) -> String,
    val itemTitle: (T) -> String,
    val onOpen: (T) -> Unit,
    val itemModifier: (T) -> Modifier = { Modifier },
    val headline: @Composable (T) -> String = { heroTitle(itemTitle(it)) },
    val caption: @Composable (T) -> String? = { null },
    val showsCaption: Boolean = true,
    val art: @Composable BoxScope.(T) -> Unit,
    val card: @Composable (T, LibraryShelfSlotCard) -> Unit = { item, slot ->
        LibraryShelfCard(slot) { art(this, item) }
    },
)

/**
 * One flat row with the focused item large in the center. Left and Right move one item and wrap
 * at [SHELF_WRAP_MIN_ITEMS] or more, Down is reserved, and only items near the center are
 * composed, so a list of thousands stays smooth. While a direction is held, the letter badge
 * shows and [onFocused] waits [SHELF_SETTLE_MS] for the row to settle, so the Deck doesn't
 * flicker through every cover. With [letterJumpEnabled], a hold past [LETTER_JUMP_HOLD_MS] jumps
 * by letter instead (see [letterJumpTarget]). Groups and the badge read [titleKey], the list's
 * sort key. [geometry] sizes and spaces the cards, by default [kind]'s own.
 */
@Composable
internal fun <T : Any> LibraryShelf(
    items: List<T>,
    kind: LibraryShelfKind,
    content: LibraryShelfContent<T>,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
    refocusSignal: Int = 0,
    jump: LibraryJump? = null,
    onLanded: (String) -> Unit = {},
    letterJumpEnabled: Boolean = true,
    titleKey: (String) -> String = { it },
    geometry: LibraryShelfGeometry = kind.geometry,
) {
    if (items.isEmpty()) return
    geometry.stacks?.let { look ->
        LibraryShelfAsStacks(items, content, focusedKey, onFocused, modifier, refocusSignal, jump, onLanded, letterJumpEnabled, titleKey, geometry, look)
        return
    }
    var chosenKey by remember { mutableStateOf(focusedKey) }
    var fast by remember { mutableStateOf(false) }
    var spinning by remember { mutableStateOf(false) }
    val landing = remember { LibraryJumpLanding() }
    val pacer = remember { LetterJumpPacer() }
    var badgeTick by remember { mutableIntStateOf(0) }
    val center = shelfCenterIndex(items, content.itemKey, chosenKey, focusedKey)
    val centerKey = content.itemKey(items[center])
    val requesters = remember { HashMap<String, FocusRequester>() }
    fun requesterFor(key: String) = requesters.getOrPut(key) { FocusRequester() }

    ShelfFollowsLibrary(focusedKey, items, content.itemKey, fast || spinning) { chosenKey = it }
    ShelfReportsFocus(centerKey, fast, spinning, onFocused)
    ShelfTakesFocus(centerKey, refocusSignal, spinning) { requesterFor(centerKey) }
    LibraryShelfJump(
        jump = jump,
        center = center,
        targetIndex = items.indexOfFirst { content.itemKey(it) == jump?.gameId },
        size = items.size,
        landing = landing,
        stepTo = { index -> chosenKey = content.itemKey(items[index]) },
        setSpinning = { spinning = it },
        onLanded = onLanded,
    )

    var swipeStepPx by remember { mutableFloatStateOf(0f) }

    fun stepBy(delta: Int) {
        chosenKey = content.itemKey(items[shelfStep(center, delta, items.size)])
    }

    fun jumpBy(delta: Int) {
        letterJumpTarget(items.size, center, delta > 0) { letterJumpGroup(content.itemTitle(items[it]), titleKey) }
            ?.let { chosenKey = content.itemKey(items[it]) }
    }

    fun moveBy(delta: Int, event: KeyEvent) {
        val pace = if (letterJumpEnabled) pacer.pace(event) else LetterJumpPace.Step
        when (pace) {
            LetterJumpPace.Step -> stepBy(delta)
            LetterJumpPace.Jump -> jumpBy(delta)
            LetterJumpPace.Wait -> Unit
        }
    }

    val latestStep by rememberUpdatedState<(Int) -> Unit>(::stepBy)

    val onKey: (KeyEvent) -> Boolean = { event ->
        handleShelfKey(event, geometry.vertical, onFast = { repeat ->
            fast = repeat
            if (repeat) badgeTick++
        }, onStep = { delta -> moveBy(delta, event) })
    }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .libraryJumpStopper(landing)
            .onPreviewKeyEvent(onKey)
            .shelfSwipe(geometry.vertical, { swipeStepPx }) { delta -> latestStep(delta) }
            .focusProperties { onEnter = { requesterFor(centerKey).requestFocus() } }
            .focusGroup()
            .then(if (geometry.vertical) Modifier.clipTopAndBottom() else Modifier)
            .then(if (geometry.shelfClipsSides) Modifier.clipSides() else Modifier),
    ) {
        val narrow = maxWidth < SHELF_NARROW_WIDTH
        val showsCaption = content.showsCaption && geometry.showsCaption
        val fit = shelfFit(
            width = maxWidth.value,
            height = maxHeight.value,
            geometry = geometry,
            narrow = narrow,
            topMargin = JarnTheme.space.focusEdge.value,
            captionReserve = if (showsCaption) geometry.captionReserve else SHELF_NO_CAPTION,
        )
        val minGap = shelfMinGap(fit.cardWidth, fit.cardHeight, geometry.vertical)
        val shown = if (geometry.vertical) {
            geometry.withNeighborsThatFit(maxHeight.value, fit.cardHeight, minGap)
        } else {
            geometry.withNeighborsThatFit(maxWidth.value, fit.cardWidth, minGap, fit.centerX)
        }
        val metrics = ShelfMetrics(shown, maxWidth, fit, maxHeight)
        val cardWidth = metrics.cardWidth
        val alongCard = if (shown.vertical) metrics.cardHeight else cardWidth
        val pitch = shown.pitchFraction?.takeUnless { shown.vertical }?.let { maxWidth * it }
        swipeStepPx = with(LocalDensity.current) { (pitch ?: (alongCard * shown.neighborScale)).toPx() }
        LibraryShelfWash(items[center], content)
        shelfComposedIndices(center, items.size, shown.neighborsBefore, shown.neighborsAfter).forEach { index ->
            val item = items[index]
            val itemKey = content.itemKey(item)
            key(itemKey) {
                ShelfSlot(
                    distance = shownDistance(index, center, items.size, shown),
                    metrics = metrics,
                    modifier = content.itemModifier(item).focusRequester(requesterFor(itemKey)),
                    onClick = { if (itemKey == centerKey) content.onOpen(item) else chosenKey = itemKey },
                    description = content.itemTitle(item),
                ) { slot -> content.card(item, slot) }
            }
        }
        if (showsCaption) LibraryShelfCaption(items[center], content, metrics)
        LibraryShelfBadge(titleKey(content.itemTitle(items[center])), badgeTick, fast)
    }
}

internal val SHELF_NARROW_WIDTH = 600.dp

internal class ShelfMetrics(val geometry: LibraryShelfGeometry, val width: Dp, fit: ShelfFit, val height: Dp = 0.dp) {
    val cardWidth: Dp = fit.cardWidth.dp
    val cardHeight: Dp = fit.cardHeight.dp
    val centerY: Dp = fit.centerY.dp
    val centerX: Dp = fit.centerX.dp
    val aspectRatio: Float = fit.aspectRatio

    /** How far the centered card sits right of the shelf's middle. */
    val centerShift: Dp get() = centerX - width / 2

    /** Room for the centered card's focus border, so it never reaches a neighbor. */
    val minGap: Dp = shelfMinGap(fit.cardWidth, fit.cardHeight, geometry.vertical).dp
}

internal fun <T> shelfCenterIndex(items: List<T>, itemKey: (T) -> String, chosen: String?, focused: String?): Int {
    val byChosen = items.indexOfFirst { itemKey(it) == chosen }
    if (byChosen >= 0) return byChosen
    return items.indexOfFirst { itemKey(it) == focused }.coerceAtLeast(0)
}

/**
 * A vertical shelf stays inside its box: a card sliding out past the top or bottom is cut there,
 * while the sides stay open for the centered card's focus border.
 */
private fun Modifier.clipTopAndBottom(): Modifier = drawWithContent {
    clipRect(left = -size.width, top = 0f, right = size.width * 2f, bottom = size.height) {
        this@drawWithContent.drawContent()
    }
}

private fun shownDistance(index: Int, center: Int, count: Int, shown: LibraryShelfGeometry): Int =
    if (shown.shelfClipsSides) {
        shelfDistance(index, center, count, shown.neighborsBefore, shown.neighborsAfter)
    } else {
        shelfDistance(index, center, count)
    }

/** A row filling to its edges is cut at its sides, while the top and bottom stay open for the focus float. */
private fun Modifier.clipSides(): Modifier = drawWithContent {
    clipRect(left = 0f, top = -size.height, right = size.width, bottom = size.height * 2f) {
        this@drawWithContent.drawContent()
    }
}

/**
 * A swipe steps once per neighbor dragged, so a long drag runs through several items. A
 * [vertical] shelf follows up and down drags instead.
 */
internal fun Modifier.shelfSwipe(vertical: Boolean, stepPx: () -> Float, onStep: (Int) -> Unit): Modifier = pointerInput(vertical) {
    var dragged = 0f
    val onDrag = { change: PointerInputChange, amount: Float ->
        change.consume()
        dragged += amount
        val step = stepPx()
        while (step > 0f && abs(dragged) >= step) {
            val delta = if (dragged > 0f) -1 else 1
            onStep(delta)
            dragged += delta * step
        }
    }
    if (vertical) {
        detectVerticalDragGestures(onDragStart = { dragged = 0f }, onVerticalDrag = onDrag)
    } else {
        detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onHorizontalDrag = onDrag)
    }
}

/**
 * Left and Right move a row, and Down is reserved, so it is swallowed rather than leaving the row.
 * Up and Down move a [vertical] shelf, and Left and Right leave it like Up leaves a row.
 */
internal fun handleShelfKey(event: KeyEvent, vertical: Boolean, onFast: (Boolean) -> Unit, onStep: (Int) -> Unit): Boolean {
    val delta = shelfKeyDelta(event.key, vertical) ?: return false
    when (event.type) {
        KeyEventType.KeyDown -> if (delta != 0) {
            onFast(event.nativeKeyEvent.repeatCount > 0)
            onStep(delta)
        }
        KeyEventType.KeyUp -> if (delta != 0) onFast(false)
        else -> return false
    }
    return true
}

/** A change made elsewhere, such as B back to Systems or closing Search, recenters the row. */
@Composable
internal fun <T> ShelfFollowsLibrary(
    focusedKey: String?,
    items: List<T>,
    itemKey: (T) -> String,
    fast: Boolean,
    onCenter: (String) -> Unit,
) {
    val currentFast by rememberUpdatedState(fast)
    LaunchedEffect(focusedKey, items) {
        if (focusedKey != null && !currentFast && items.any { itemKey(it) == focusedKey }) onCenter(focusedKey)
    }
}

@Composable
internal fun ShelfReportsFocus(centerKey: String, fast: Boolean, spinning: Boolean, onFocused: (String) -> Unit) {
    val report by rememberUpdatedState(onFocused)
    LaunchedEffect(centerKey, fast, spinning) {
        if (spinning) return@LaunchedEffect
        if (fast) delay(SHELF_SETTLE_MS)
        report(centerKey)
    }
}

/** Leaves a user on the tab row where they are, as the grid does, except right after a tab switch or launch. */
@Composable
internal fun ShelfTakesFocus(centerKey: String, refocusSignal: Int, spinning: Boolean, requester: () -> FocusRequester) {
    val tabsFocus = LocalJarnTabsFocus.current
    val gate = LocalLibraryRevealGate.current
    LaunchedEffect(centerKey, refocusSignal, spinning, tabsFocus.handoffs) {
        if (spinning) return@LaunchedEffect
        withFrameNanos { }
        gate.whenOpen {
            libraryContentTakesFocus(gate.forcing, tabsFocus.hasFocus, LibraryLaunchFocus.isPending) &&
                LibraryLaunchFocus.settle { requester().requestFocus() }
        }
    }
}

@Composable
private fun BoxScope.ShelfSlot(
    distance: Int,
    metrics: ShelfMetrics,
    modifier: Modifier,
    onClick: () -> Unit,
    description: String,
    card: @Composable (LibraryShelfSlotCard) -> Unit,
) {
    val density = LocalDensity.current
    val widthPx = with(density) { metrics.width.toPx() }
    val cardPx = with(density) { metrics.cardWidth.toPx() }
    val minGapPx = with(density) { metrics.minGap.toPx() }
    val geometry = metrics.geometry
    val alongPx = with(density) { if (geometry.vertical) metrics.height.toPx() else widthPx }
    val alongCardPx = with(density) { if (geometry.vertical) metrics.cardHeight.toPx() else cardPx }
    val targetX = shelfSlotX(distance, alongPx, geometry, alongCardPx, minGapPx)
    val targetScale = shelfSlotScale(distance, geometry)
    val targetAlpha = shelfSlotAlpha(distance, geometry.neighborsBefore, geometry.neighborsAfter)
    val x = remember { Animatable(targetX) }
    val scale = remember { Animatable(targetScale) }
    val alpha = remember { Animatable(targetAlpha) }
    val motion by rememberUpdatedState(JarnTheme.motion)
    val slot by rememberUpdatedState(ShelfSlotTarget(distance, targetX, targetScale, targetAlpha))
    LaunchedEffect(x, scale, alpha) {
        var previous: Int? = null
        snapshotFlow { slot }.collect { next ->
            val snap = motion.reduced || shelfSlotJumps(previous, next.distance)
            previous = next.distance
            launch { x.glideTo(next.x, snap, motion.glide(SHELF_SETTLED_PX)) }
            launch { scale.glideTo(next.scale, snap, motion.glide(SHELF_SETTLED_FRACTION)) }
            launch { alpha.glideTo(next.alpha, snap, motion.glide(SHELF_SETTLED_FRACTION)) }
        }
    }
    val top = with(density) { (metrics.centerY - metrics.cardHeight / 2).roundToPx() }
    val shift = with(density) { metrics.centerShift.toPx() }
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .offset {
                if (geometry.vertical) IntOffset(0, top + x.value.roundToInt()) else IntOffset((shift + x.value).roundToInt(), top)
            }
            .zIndex((SHELF_COMPOSED_REACH - abs(distance)).toFloat())
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = shelfSlotVisibility(alpha.value)
            }
            .width(metrics.cardWidth),
    ) {
        val artFocus = remember(alpha) { { shelfArtFocus(alpha.value) } }
        CompositionLocalProvider(LocalThemeArtFocus provides artFocus) {
            card(
                LibraryShelfSlotCard(
                    aspectRatio = metrics.aspectRatio,
                    modifier = modifier,
                    onClick = onClick,
                    description = description,
                    artAlpha = { shelfArtAlpha(alpha.value) },
                    artFit = geometry.artFit,
                    artKind = geometry.artKind,
                    plate = geometry.plate,
                ),
            )
        }
    }
}

private data class ShelfSlotTarget(val distance: Int, val x: Float, val scale: Float, val alpha: Float)

/**
 * A step keeps the speed of the one before it, so holding a direction slides the row steadily. The
 * effect that calls this stays running, so a retarget never resets the speed first.
 */
private suspend fun Animatable<Float, *>.glideTo(target: Float, snap: Boolean, spec: AnimationSpec<Float>) {
    if (snap) snapTo(target) else animateTo(target, spec)
}
