package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import jr.brian.core.ui.focus.LocalJarnTabsFocus
import jr.brian.core.ui.focus.jarnClickable
import jr.brian.core.ui.theme.JarnMotion
import jr.brian.core.ui.theme.JarnMotionToken
import jr.brian.core.ui.theme.JarnTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val CARD_FILE_IDLE_SETTLE_MS = 180
private const val CARD_FILE_SWIPE_STRIPS = 1.5f

/**
 * What the card file shows for one item. [itemTrailing] is optional text at the far end of the front
 * card's header (a system's game count). [onOpen] runs for A, or a tap on the front card. [body]
 * fills a card of the [CardFileCardSize] it is handed under its title header, and a narrow card
 * passes true so it can drop what won't fit (see [LibraryCardFileDetails]).
 */
internal class LibraryCardFileContent<T>(
    val itemKey: (T) -> String,
    val itemTitle: (T) -> String,
    val onOpen: (T) -> Unit,
    val body: @Composable BoxScope.(item: T, size: CardFileCardSize, narrow: Boolean) -> Unit,
    val itemTrailing: (@Composable (T) -> String?)? = null,
)

/** Where the drum is turning to: [index], gliding when [token] is null, else on that token (instant at 0 ms). */
private data class CardFileMove(val index: Int, val token: JarnMotionToken?)

/**
 * The Card File layout: a drum of index cards, the focused one in front and a strip of each of
 * the next few readable behind it (see [cardFileLayout]), each flipping forward as the drum turns. Up and Down turn one card
 * (Up on the first card leaves, so the tabs stay in reach), Left and Right jump by letter, and a
 * held Up or Down jumps by letter after [LETTER_JUMP_HOLD_MS] as the grid does. Letters far away
 * spin on listSpin, at most [CARD_FILE_SPIN_MAX_STEPS] cards. Only a pool of [CARD_FILE_POOL]
 * cards is ever composed, and turning only redraws them.
 *
 * Focus works as the shelf's: [onFocused] waits for a held direction or a jump to settle,
 * [focusedKey] is remembered and put back after a tab switch ([refocusSignal]) or a sheet
 * ([takeFocusSignal]), and [jump] spins to a game on request, then calls [onLanded]. With
 * [letterJumpEnabled] off (a sort other than Name) there are no tabs, rail or letter jumps, and
 * [letterTabs] off hides only the tabs. [behindCount] is the most strips behind the front card;
 * the box's height may allow fewer. [idleMotion] lets the settled cards bob and sway gently.
 * [panelHeader] fills the top of the side panel for the card the drum settles on, in place of the
 * big letter (systems show their play stats there). With [drawer] (a list that
 * jumps by letter) the Drawer is offered to the Deck's Now tab, and while it shows there the A to
 * Z rail slides away, since the Drawer's grid takes its place.
 */
@Composable
internal fun <T : Any> LibraryCardFile(
    items: List<T>,
    content: LibraryCardFileContent<T>,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
    refocusSignal: Int = 0,
    takeFocusSignal: Int = 0,
    jump: LibraryJump? = null,
    onLanded: (String) -> Unit = {},
    letterJumpEnabled: Boolean = true,
    titleKey: (String) -> String = { it },
    idleMotion: Boolean = false,
    behindCount: Int = CARD_FILE_BEHIND,
    letterTabs: Boolean = true,
    panelHeader: (@Composable ColumnScope.(T) -> Unit)? = null,
    drawer: Boolean = false,
) {
    if (items.isEmpty()) return
    val keys = remember(items) { items.map(content.itemKey) }
    val letters = remember(items, titleKey) { CardFileLetters(items.map { letterJumpGroup(content.itemTitle(it), titleKey) }) }
    var chosenKey by remember { mutableStateOf(focusedKey) }
    val index = cardFileIndex(keys, chosenKey, focusedKey)
    val currentKey = keys[index]
    val position = remember { Animatable(index.toFloat()) }
    var move by remember { mutableStateOf(CardFileMove(index, null)) }
    var fast by remember { mutableStateOf(false) }
    var spinning by remember { mutableStateOf(false) }
    var hasFocus by remember { mutableStateOf(false) }
    var badgeTick by remember { mutableIntStateOf(0) }
    val pacer = remember { LetterJumpPacer() }
    val landing = remember { LibraryJumpLanding() }
    val requester = remember { FocusRequester() }
    val motion = JarnTheme.motion

    fun moveTo(target: Int, token: JarnMotionToken?) {
        chosenKey = keys[target]
        move = CardFileMove(target, token)
    }

    CardFileTurns(position, { move }, motion)
    CardFileKeepsPlace(items, index, position)
    CardFileFollowsLibrary(focusedKey, keys, fast || spinning) { key ->
        val target = keys.indexOf(key)
        moveTo(target, if (abs(target - index) > CARD_FILE_BEHIND) JarnMotionToken(0, motion.listJump.easing) else null)
    }
    CardFileReportsFocus(currentKey, fast, { spinning || (move.token != null && position.isRunning) }, onFocused)
    CardFileTakesFocus(currentKey, refocusSignal, takeFocusSignal, spinning, requester)
    CardFileJump(jump, keys, position, landing, motion, setSpinning = { spinning = it }) { target, gameId ->
        moveTo(target, JarnMotionToken(0, motion.listJump.easing))
        onLanded(gameId)
    }

    fun letterJump(forward: Boolean): Boolean {
        val target = letterJumpTarget(items.size, index, forward) { letters.groups[it] } ?: return false
        moveTo(target, if (cardFileSpins(target - index)) motion.listSpin else motion.listJump)
        return true
    }

    fun turn(delta: Int, event: KeyEvent): Boolean {
        val repeat = event.nativeKeyEvent.repeatCount > 0
        if (cardFileLeavesUp(index, delta)) return repeat
        fast = repeat
        if (repeat) badgeTick++
        when (if (letterJumpEnabled) pacer.pace(event) else LetterJumpPace.Step) {
            LetterJumpPace.Step -> moveTo(cardFileStep(index, delta, items.size), null)
            LetterJumpPace.Jump -> letterJump(delta > 0)
            LetterJumpPace.Wait -> Unit
        }
        return true
    }

    val onKey: (KeyEvent) -> Boolean = { event ->
        val delta = when (event.key) {
            Key.DirectionDown -> 1
            Key.DirectionUp -> -1
            else -> 0
        }
        when {
            delta != 0 && event.type == KeyEventType.KeyDown -> turn(delta, event)
            delta != 0 && event.type == KeyEventType.KeyUp -> {
                fast = false
                pacer.reset()
                false
            }
            event.type != KeyEventType.KeyDown || !letterJumpEnabled -> false
            event.key == Key.DirectionRight -> letterJump(forward = true)
            event.key == Key.DirectionLeft -> letterJump(forward = false)
            else -> false
        }
    }

    val focusLetter by remember(letters) {
        derivedStateOf { letters.groups[cardFileIndexAt(if (spinning) position.value else move.index.toFloat(), items.size)] }
    }
    val idle = rememberCardFileIdle(idleMotion && !motion.reduced, settled = { !position.isRunning && !spinning && !fast })
    val drawerShown = if (drawer && letterJumpEnabled) {
        CardFileDrawerHost(letters, items.size, settled = { move.index }) { target -> moveTo(target, motion.listSpin) }
    } else {
        false
    }
    val railShown = cardFileRailVisible(letterJumpEnabled, drawerShown)
    val source = remember { MutableInteractionSource() }
    val latestOpen by rememberUpdatedState { content.onOpen(items[index]) }
    val latestTap by rememberUpdatedState<(Int) -> Unit> { tapped ->
        if (tapped == index) content.onOpen(items[tapped]) else moveTo(tapped, null)
    }
    val latestSwipe by rememberUpdatedState<(Int) -> Unit> { delta -> moveTo(cardFileStep(index, delta, items.size), null) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val layout = cardFileLayout(maxWidth.value, maxHeight.value, behindCount)
        val size = CardFileCardSize(layout.cardWidth.dp, layout.cardHeight.dp)
        val cardHeightPx = with(LocalDensity.current) { size.height.toPx() }
        val side = cardFileSide(maxWidth.value, layout, letterJumpEnabled)
        Box(
            Modifier
                .size(size.width, layout.drumHeight.dp)
                .libraryJumpStopper(landing)
                .onPreviewKeyEvent(onKey)
                .shelfSwipe(vertical = true, { cardHeightPx * CARD_FILE_STRIP / layout.cardHeight * CARD_FILE_SWIPE_STRIPS }) { latestSwipe(-it) }
                .focusRequester(requester)
                .onFocusChanged { hasFocus = it.isFocused }
                .semantics { contentDescription = content.itemTitle(items[index]) }
                .jarnClickable(source) { latestOpen() },
        ) {
            repeat(CARD_FILE_POOL) { slot ->
                CardFilePoolCard(
                    slot = slot,
                    items = items,
                    content = content,
                    letters = letters.takeIf { letterJumpEnabled && letterTabs },
                    focusLetter = { focusLetter },
                    frontIndex = { move.index },
                    position = position,
                    view = CardFileView(size, layout.cardTop.dp, cardHeightPx, motion.reduced, idle, layout.behind),
                    showRing = { hasFocus },
                    onTap = { latestTap(it) },
                )
            }
        }
        side.rail?.let { rail ->
            LibraryCardFileRail(
                letters = letters,
                focusedLetter = focusLetter,
                modifier = Modifier
                    .offset(x = rail.left.dp, y = layout.sideTop.dp)
                    .size(rail.width.dp, rail.height.dp)
                    .cardFileRailAway(railShown),
            )
        }
        side.panel?.let { panel ->
            LibraryCardFileSide(
                letter = focusLetter.takeIf { letterJumpEnabled },
                letterCount = letters.counts[focusLetter] ?: 0,
                count = items.size,
                settled = { move.index },
                position = { position.value },
                modifier = Modifier
                    .offset(x = panel.left.dp, y = layout.sideTop.dp)
                    .size(panel.width.dp, panel.height.dp),
                header = panelHeader?.let { header -> { at -> header(items[at.coerceIn(0, items.lastIndex)]) } },
            )
        }
        if (side.panel == null && letterJumpEnabled) {
            LibraryShelfBadge(titleKey(content.itemTitle(items[index])), badgeTick, fast)
        }
    }
}

/**
 * How every pool card is drawn this frame: its [size], the front card's [cardTop], reduced motion,
 * the idle sway and how many cards show [behind].
 */
private class CardFileView(
    val size: CardFileCardSize,
    val cardTop: Dp,
    val cardHeightPx: Float,
    val reduced: Boolean,
    val idle: CardFileIdle,
    val behind: Int,
)

/**
 * One card of the pool. It shows the item whose index falls on [slot] within the visible range,
 * and only recomposes when that changes or it comes to the front ([frontIndex]); every frame of a
 * turn just redraws its layer.
 */
@Composable
private fun <T : Any> CardFilePoolCard(
    slot: Int,
    items: List<T>,
    content: LibraryCardFileContent<T>,
    letters: CardFileLetters?,
    focusLetter: () -> String,
    frontIndex: () -> Int,
    position: Animatable<Float, AnimationVector1D>,
    view: CardFileView,
    showRing: () -> Boolean,
    onTap: (Int) -> Unit,
) {
    val shown by remember(items, view.behind) { derivedStateOf { cardFilePoolIndex(slot, position.value, items.size, view.behind) } }
    val index = shown ?: return
    val item = items[index]
    val cardHeight = view.size.height.value
    val frame = { cardFileSlot(index - position.value, view.reduced, cardHeight, view.idle.amount(), view.idle.clockMs(), index, view.behind) }
    val tab = letters?.takeIf { it.startsGroup(index) }?.let { CardFileTab(it.groups[index], on = it.groups[index] == focusLetter()) }
    LibraryCardFileCard(
        title = content.itemTitle(item),
        front = index == frontIndex(),
        tab = tab,
        size = view.size,
        dim = { frame().dim },
        ring = { if (showRing()) frame().ring else 0f },
        modifier = Modifier
            .offset(y = view.cardTop)
            .zIndex(-index.toFloat())
            .cardFileLayer(view.cardHeightPx, frame)
            .pointerInput(index) { detectTapGestures { onTap(index) } },
        trailing = content.itemTrailing?.invoke(item),
    ) {
        content.body(this, item, view.size, cardFileNarrow(view.size.width.value))
    }
}

/**
 * Places a [cardHeightPx] tall card where [slot] puts it this frame, read while drawing so a turn
 * never recomposes. A fading card's alpha scales what it draws instead of drawing into an
 * offscreen buffer first, which on a card this size cost whole frames.
 */
internal fun Modifier.cardFileLayer(cardHeightPx: Float, slot: () -> CardFileSlot): Modifier = graphicsLayer {
    val card = slot()
    val scale = cardFileDepthScale(card.depth.dp.toPx(), cardHeightPx)
    translationY = card.lift.dp.toPx()
    scaleX = scale
    scaleY = scale
    rotationX = card.rotationX
    transformOrigin = TransformOrigin(0.5f, if (card.pivotBottom) 1f else 0f)
    alpha = card.alpha
    compositingStrategy = CompositingStrategy.ModulateAlpha
    cameraDistance = cardFileCameraDistance(cardHeightPx)
}

/** The index the drum shows for [chosen], else for [focused], else the first. */
private fun cardFileIndex(keys: List<String>, chosen: String?, focused: String?): Int {
    val byChosen = keys.indexOf(chosen)
    if (byChosen >= 0) return byChosen
    return keys.indexOf(focused).coerceAtLeast(0)
}

private fun cardFileIndexAt(position: Float, count: Int): Int = position.roundToInt().coerceIn(0, count - 1)

/**
 * Turns the drum to each new move. A glide keeps the speed of the one before it, so a held
 * direction turns steadily, and a token move tweens, starting at most [CARD_FILE_SPIN_MAX_STEPS]
 * cards out.
 */
@Composable
private fun CardFileTurns(position: Animatable<Float, AnimationVector1D>, move: () -> CardFileMove, motion: JarnMotion) {
    val latestMotion by rememberUpdatedState(motion)
    LaunchedEffect(position) {
        snapshotFlow(move).collect { next ->
            launch {
                val token = next.token
                if (token == null) {
                    position.animateTo(next.index.toFloat(), latestMotion.glide(SHELF_SETTLED_FRACTION))
                } else {
                    position.turnTo(next.index, token, cardFileJumpStart(position.value.roundToInt(), next.index))
                }
            }
        }
    }
}

private suspend fun Animatable<Float, AnimationVector1D>.turnTo(index: Int, token: JarnMotionToken, start: Int) {
    if (token.durationMillis == 0) {
        snapTo(index.toFloat())
        return
    }
    if (start != value.roundToInt()) snapTo(start.toFloat())
    animateTo(index.toFloat(), tween(token.durationMillis, easing = token.easing))
}

/** A refresh that moves the focused item to another index puts the drum straight there, without turning. */
@Composable
private fun <T> CardFileKeepsPlace(items: List<T>, index: Int, position: Animatable<Float, AnimationVector1D>) {
    val latestIndex by rememberUpdatedState(index)
    LaunchedEffect(items) { if (!position.isRunning) position.snapTo(latestIndex.toFloat()) }
}

/** A change made elsewhere, such as B back to Systems or closing Search, turns the drum to it. */
@Composable
private fun CardFileFollowsLibrary(focusedKey: String?, keys: List<String>, busy: Boolean, onFollow: (String) -> Unit) {
    val latestBusy by rememberUpdatedState(busy)
    val follow by rememberUpdatedState(onFollow)
    LaunchedEffect(focusedKey, keys) {
        if (focusedKey != null && !latestBusy && focusedKey in keys) follow(focusedKey)
    }
}

/**
 * Reports [key] once the drum stops [moving] (a jump or spin), after [SHELF_SETTLE_MS] while a
 * direction is held. [moving] is read in the effect, so a turn starting and stopping never
 * recomposes the drum.
 */
@Composable
private fun CardFileReportsFocus(key: String, fast: Boolean, moving: () -> Boolean, onFocused: (String) -> Unit) {
    val report by rememberUpdatedState(onFocused)
    val latestMoving by rememberUpdatedState(moving)
    LaunchedEffect(key, fast) {
        snapshotFlow { latestMoving() }.first { !it }
        if (fast) delay(SHELF_SETTLE_MS)
        report(key)
    }
}

/**
 * Leaves a user on the tab row where they are, as the grid does, except right after a tab switch
 * or launch. A sheet handing focus back ([takeFocusSignal]) always takes it.
 */
@Composable
private fun CardFileTakesFocus(key: String, refocusSignal: Int, takeFocusSignal: Int, spinning: Boolean, requester: FocusRequester) {
    val tabsFocus = LocalJarnTabsFocus.current
    val gate = LocalLibraryRevealGate.current
    LaunchedEffect(key, refocusSignal, spinning, tabsFocus.handoffs) {
        if (spinning) return@LaunchedEffect
        withFrameNanos { }
        gate.whenOpen {
            libraryContentTakesFocus(gate.forcing, tabsFocus.hasFocus, LibraryLaunchFocus.isPending) &&
                LibraryLaunchFocus.settle { requester.requestFocus() }
        }
    }
    val atEntry = remember { takeFocusSignal }
    LaunchedEffect(takeFocusSignal) {
        if (takeFocusSignal == atEntry) return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
}

/**
 * Spins the drum to [jump]'s game, then lands it there with [onLand]. Any press while it spins
 * lands it at once (see [libraryJumpStopper]).
 */
@Composable
private fun CardFileJump(
    jump: LibraryJump?,
    keys: List<String>,
    position: Animatable<Float, AnimationVector1D>,
    landing: LibraryJumpLanding,
    motion: JarnMotion,
    setSpinning: (Boolean) -> Unit,
    onLand: (index: Int, gameId: String) -> Unit,
) {
    val land by rememberUpdatedState(onLand)
    val latestKeys by rememberUpdatedState(keys)
    LaunchedEffect(jump?.id) {
        val request = jump ?: return@LaunchedEffect
        val target = latestKeys.indexOf(request.gameId)
        if (target < 0) return@LaunchedEffect
        val token = if (request.spin) motion.listSpin else motion.listJump
        val from = position.value.roundToInt()
        val start = if (request.spin) {
            librarySpinStartRow(from, target, latestKeys.lastIndex, LIBRARY_SPIN_MIN_STEPS).let { cardFileJumpStart(it, target) }
        } else {
            cardFileJumpStart(from, target)
        }
        setSpinning(true)
        val run = launch { position.turnTo(target, token, start) }
        landing.landNow = { run.cancel() }
        run.join()
        landing.landNow = null
        setSpinning(false)
        land(target, request.gameId)
    }
}

/** How far the idle sway has eased in, 0 to 1, and the clock it sways by, both read while drawing. */
private class CardFileIdle(val amount: () -> Float, val clockMs: () -> Float)

/** Eases the idle sway in over [CARD_FILE_IDLE_SETTLE_MS] once the drum settles with [enabled], and out when it moves. */
@Composable
private fun rememberCardFileIdle(enabled: Boolean, settled: () -> Boolean): CardFileIdle {
    val amount = remember { Animatable(0f) }
    var clock by remember { mutableFloatStateOf(0f) }
    val latestSettled by rememberUpdatedState(settled)
    LaunchedEffect(enabled) {
        snapshotFlow { enabled && latestSettled() }.collectLatest { on ->
            amount.animateTo(if (on) 1f else 0f, tween(CARD_FILE_IDLE_SETTLE_MS))
        }
    }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        while (true) withInfiniteAnimationFrameMillis { clock = it.toFloat() }
    }
    return remember(amount) { CardFileIdle({ amount.value }, { clock }) }
}
