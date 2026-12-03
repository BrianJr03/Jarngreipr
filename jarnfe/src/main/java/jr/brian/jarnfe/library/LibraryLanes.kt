package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.wallpaper.rememberJarnIdleMotionAllowed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val LaneGap = 8.dp
private val LaneRevealTravel = 12.dp
private const val LANE_SCROLL_TRIES = 3
private val ReadoutHeight = 56.dp
private val RailWidth = 3.dp
private const val LETTER_FLASH_MS = 650L

/**
 * The lane the player last had open, kept across tab switches, and a letter jump the Deck's lane
 * map asked for. The Stage and the Deck are separate windows in one process, so they share it here.
 */
internal object LibraryLanesMemory {
    var laneKey by mutableStateOf<String?>(null)
    var jump by mutableStateOf<LaneJump?>(null)
}

/** A letter jump from the lane map: lane [laneKey] moves to game [gameId] and shows the letter bubble. */
internal data class LaneJump(val laneKey: String, val gameId: String)

/**
 * Lanes: every system with games as a lane, Recent first, all on one screen. Up and Down open the
 * next lane in place at its remembered game, Left and Right browse it, and L1 and R1 jump by
 * letter (not on Recent). A plays. Focus reports wait [SHELF_SETTLE_MS] while a direction is held,
 * and a held Left or Right jumps by letter past [LETTER_JUMP_HOLD_MS], as on the shelf.
 *
 * While idle motion is allowed (the player's setting, with animations on), the closed strips drift
 * and their left off mark pulses. Focus movement never reads it.
 */
@Composable
internal fun LibraryLanes(library: JarnLibraryStore, primary: ThemePrimary.Lanes, content: LanesContent = DefaultLanesContent) {
    val idleMotion by rememberJarnIdleMotionAllowed()
    LaunchedEffect(library) { library.wantAllGames() }
    DisposableEffect(library) { onDispose { library.update { clearLaneFocus() } } }
    val state = library.state
    val recentTitle = stringResource(R.string.jarnfe_now_group_recent)
    val lanes = remember(state.systems.items, state.allGames.items, state.recent.items, recentTitle) {
        libraryLanes(state.systems.items, state.allGames.items, state.recent.items, recentTitle)
    }
    if (lanes.isEmpty()) return
    val chosen = remember { mutableStateMapOf<String, String>() }
    fun rememberedId(lane: LibraryLane): String? = chosen[lane.key]
        ?: if (lane.isRecent) state.focusedRecentId else state.focusedGameBySystem[lane.systemId]
    val open = laneIndexFor(lanes, LibraryLanesMemory.laneKey, state.focusedSystemId)
    val lane = lanes[open]
    val focused = laneFocusIndex(lane, rememberedId(lane))
    val browse = remember { LanesBrowse() }
    val focus = remember { LanesFocus() }
    val actions = remember { LanesActions() }
    val letters = state.allGames.letterJumpEnabled()
    val titleKey = state.allGames.letterJumpKey()

    fun choose(index: Int) {
        chosen[lane.key] = lane.games[index].id
    }
    fun openLane(index: Int) {
        if (browse.hasFocus) focus.holdDuringSwap()
        LibraryLanesMemory.laneKey = lanes[index].key
    }
    fun letterJump(forward: Boolean): Boolean {
        if (!letters) return false
        laneLetterTarget(lane, focused, forward, titleKey)?.let(::choose) ?: return false
        browse.flashLetter()
        return true
    }

    actions.choose = ::choose
    actions.openLane = ::openLane
    actions.play = library::play
    val leftOffs = lanes.map { laneFocusIndex(it, rememberedId(it)) }

    LanesTakeJump(lane, browse) { key, gameId -> chosen[key] = gameId }
    OfferLanesCompanion()
    LanesReportFocus(lane.games[focused], lane.isRecent, browse.fast, library)
    LanesLetterInput(browse.hasFocus, letters && !lane.isRecent) { forward -> letterJump(forward) }
    Column(
        Modifier
            .fillMaxSize()
            .onFocusChanged { browse.hasFocus = it.hasFocus }
            .onPreviewKeyEvent { event ->
                browse.onKey(event, open, lanes.size, focused, lane.games.size, letters && !lane.isRecent) { move ->
                    when (move) {
                        is LaneMove.Lane -> openLane(move.index)
                        is LaneMove.Tile -> choose(move.index)
                        is LaneMove.Letter -> letterJump(move.forward)
                    }
                }
            }
            .focusProperties { onEnter = { focus.tile(lane.games[focused].id).requestFocus() } }
            .focusGroup(),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LaneFocusHolder(focus)
            LaneList(lanes, open, leftOffs, primary, idleMotion, library.stageRefocus, LaneHandles(actions, focus, content))
            LaneRail(open, lanes.size)
            LibraryShelfBadge(titleKey(lane.games[focused].title), browse.badgeTick, browse.fast || browse.letterFlash)
        }
        LaneReadout(state, lane, focused)
    }
    LaunchedEffect(browse.letterTick) {
        if (browse.letterTick == 0) return@LaunchedEffect
        delay(LETTER_FLASH_MS)
        browse.letterFlash = false
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.LaneList(
    lanes: List<LibraryLane>,
    open: Int,
    leftOffs: List<Int>,
    primary: ThemePrimary.Lanes,
    idleMotion: Boolean,
    refocusSignal: Int,
    handles: LaneHandles,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(end = JarnTheme.space.lg)) {
        val openHeight = maxHeight * primary.openHeight.coerceIn(0.2f, 1f)
        val closedHeight = (maxHeight * primary.closedHeight.coerceIn(0.04f, 0.5f)).coerceAtLeast(32.dp)
        val closedAfterOpen = ((maxHeight - openHeight - closedHeight - LaneGap * 2) / (closedHeight + LaneGap)).toInt()
        val listState = rememberLazyListState(laneListFirst(lanes.size, open, closedAfterOpen))
        val reduced = JarnTheme.motion.reduced
        LaunchedEffect(open, lanes.size, closedAfterOpen) {
            listState.scrollToLane(laneListFirst(lanes.size, open, closedAfterOpen), reduced)
        }
        val rowSpec = LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides LaneListHoldsStill) {
            LazyColumn(
                state = listState,
                userScrollEnabled = false,
                verticalArrangement = Arrangement.spacedBy(LaneGap),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(lanes, key = { _, lane -> lane.key }) { index, lane ->
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rowSpec) {
                        LaneListItem(lane, index, index == open, leftOffs.getOrElse(index) { 0 }, primary, idleMotion, refocusSignal, handles, openHeight, closedHeight)
                    }
                }
            }
        }
    }
}

@Composable
private fun LaneListItem(
    lane: LibraryLane,
    index: Int,
    isOpen: Boolean,
    leftOff: Int,
    primary: ThemePrimary.Lanes,
    idleMotion: Boolean,
    refocusSignal: Int,
    handles: LaneHandles,
    openHeight: Dp,
    closedHeight: Dp,
) {
    val reveal = Modifier.laneReveal(isOpen)
    if (isOpen) {
        LibraryOpenLane(lane, leftOff, primary.itemAspect, refocusSignal, handles, Modifier.height(openHeight).then(reveal))
    } else {
        LibraryClosedLane(
            lane = lane,
            index = index,
            leftOff = leftOff,
            showStrip = primary.showStrip,
            showLeftOff = primary.showLeftOff,
            idleMotion = idleMotion,
            handles = handles,
            modifier = Modifier.height(closedHeight).testTag(laneTag(lane.key)).then(reveal),
        )
    }
}

/** The test tag of a closed lane's bar. */
internal fun laneTag(key: String): String = "lanes.closed.$key"

/**
 * The lane list never scrolls to bring a focused tile into view: Lanes scrolls it itself, to the
 * lane above the open one, and a tile taking focus mid-scroll would otherwise cut that scroll
 * short and leave the list between lanes. Rows inside keep the usual behaviour.
 */
@OptIn(ExperimentalFoundationApi::class)
private object LaneListHoldsStill : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = 0f
}

/**
 * Scrolls to lane [first], animated unless [reduced]. Anything that still interrupts the scroll
 * (a touch, a bring into view) leaves it to be finished here, so the list always ends on [first].
 */
private suspend fun LazyListState.scrollToLane(first: Int, reduced: Boolean) {
    repeat(LANE_SCROLL_TRIES) {
        try {
            if (reduced) scrollToItem(first) else animateScrollToItem(first)
            if (firstVisibleItemIndex == first && firstVisibleItemScrollOffset == 0) return
        } catch (e: CancellationException) {
            if (!currentCoroutineContext().isActive) throw e
        }
    }
    scrollToItem(first)
}

/** A thin track on the right edge with a thumb at the open lane, so the player sees where they are. */
@Composable
private fun BoxScope.LaneRail(open: Int, count: Int) {
    BoxWithConstraints(
        Modifier
            .align(Alignment.CenterEnd)
            .padding(end = JarnTheme.space.sm)
            .width(RailWidth)
            .fillMaxHeight()
            .background(JarnTheme.colors.surface, JarnTheme.radius.smShape),
    ) {
        val thumb = maxHeight / count.coerceAtLeast(1)
        val top = animateDpAsState(thumb * open, JarnTheme.motion.panel.spec(), label = "laneRail")
        Box(
            Modifier
                .offset { IntOffset(0, top.value.roundToPx()) }
                .width(RailWidth)
                .height(thumb)
                .background(JarnTheme.colors.accent, JarnTheme.radius.smShape),
        )
    }
}

/** The selected game's name, its system and play time, and where it sits in the lane. */
@Composable
private fun LaneReadout(state: JarnLibraryState, lane: LibraryLane, focused: Int) {
    val game = lane.games[focused]
    val system = state.systems.items.firstOrNull { it.id == game.systemId }?.title
    val facts = listOfNotNull(system, playSummary(game.metadata)).joinToString(PLAY_SUMMARY_SEPARATOR)
    Row(
        Modifier
            .fillMaxWidth()
            .height(ReadoutHeight)
            .padding(horizontal = JarnTheme.space.stageMargin),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            JarnText(heroTitle(game.title), JarnTheme.type.heading, JarnTheme.colors.textHigh, maxLines = 1)
            if (facts.isNotEmpty()) JarnText(facts, JarnTheme.type.caption, JarnTheme.colors.textLow, maxLines = 1)
        }
        JarnText(
            text = stringResource(R.string.jarnfe_library_game_position, focused + 1, lane.games.size),
            style = JarnTheme.type.captionStrong,
            color = JarnTheme.colors.textLow,
            maxLines = 1,
        )
    }
}

/** Applies the lane map's letter jump to the open lane, with the letter bubble, then clears it. */
@Composable
private fun LanesTakeJump(lane: LibraryLane, browse: LanesBrowse, choose: (laneKey: String, gameId: String) -> Unit) {
    val jump = LibraryLanesMemory.jump
    LaunchedEffect(jump, lane.key) {
        if (jump == null || jump.laneKey != lane.key) return@LaunchedEffect
        choose(jump.laneKey, jump.gameId)
        browse.flashLetter()
        LibraryLanesMemory.jump = null
    }
}

/** Tells the library the selected game once it settles, so Now, video and Select follow it. */
@Composable
private fun LanesReportFocus(game: JarnLibraryGame, recentLane: Boolean, fast: Boolean, library: JarnLibraryStore) {
    val current by rememberUpdatedState(game)
    LaunchedEffect(game.id, recentLane, fast) {
        if (fast) delay(SHELF_SETTLE_MS)
        library.update { focusLaneGame(current, recentLane) }
    }
}

/**
 * L1 and R1 jump by letter while a lane has focus. They are claimed on every lane, Recent
 * included, so the shoulders never switch Library tabs from inside Lanes; Up from the top lane
 * reaches the tab row for that.
 */
@Composable
private fun LanesLetterInput(active: Boolean, letters: Boolean, onJump: (Boolean) -> Unit) {
    JarnInputLayer(
        enabled = active,
        bindings = {
            val label = R.string.jarnfe_lanes_hint_letter.takeIf { letters }
            on(JarnAction.TabPrevious, label) { onJump(false) }
            on(JarnAction.TabNext, label) { onJump(true) }
        },
    )
}

/**
 * What draws a lane's tiles and strip thumbnails: the real cover tile and art by default. Tests
 * pass their own to count what a sweep builds.
 */
internal class LanesContent(
    val tile: @Composable (game: JarnLibraryGame, modifier: Modifier, aspect: Float, onClick: () -> Unit) -> Unit =
        { game, modifier, aspect, onClick -> LibraryGameTile(game, onClick, modifier, aspect) },
    val mini: @Composable BoxScope.(JarnLibraryGame) -> Unit = { LibraryArt(it.artPath, it.title) },
)

internal val DefaultLanesContent = LanesContent()

/** The lanes' shared, stable helpers, passed down as one so lanes and tiles can skip. */
internal class LaneHandles(val actions: LanesActions, val focus: LanesFocus, val content: LanesContent)

/**
 * The latest lane callbacks, held in one remembered object so lanes and tiles get the same
 * instance every frame and skip recomposing when nothing about them changed.
 */
internal class LanesActions {
    var choose: (Int) -> Unit = {}
    var openLane: (Int) -> Unit = {}
    var play: (JarnLibraryGame) -> Unit = {}
}

/**
 * A lane that just opened or closed fades and slides into place. Its height changes in one step
 * and only this layer animates, so a lane switch lays the list out once, not every frame.
 */
@Composable
private fun Modifier.laneReveal(open: Boolean): Modifier {
    val reveal = remember(open) { Animatable(0f) }
    val spec = JarnTheme.motion.panel
    LaunchedEffect(reveal) { reveal.animateTo(1f, spec.spec()) }
    val travel = with(LocalDensity.current) { LaneRevealTravel.toPx() }
    return graphicsLayer {
        alpha = reveal.value
        translationY = (1f - reveal.value) * travel
    }
}

/**
 * Where focus waits while lanes swap. The focused tile belongs to the open lane's row, which goes
 * away when another lane opens, and focus would then fall to the tab row (which Lanes, like the
 * shelf, never takes focus back from). So before a swap focus moves to [holder], an empty spot
 * inside Lanes, and the new lane's row moves it on to its tile once that is laid out.
 */
internal class LanesFocus {
    val holder = FocusRequester()
    private val tiles = HashMap<String, FocusRequester>()

    fun tile(gameId: String): FocusRequester = tiles.getOrPut(gameId) { FocusRequester() }

    fun holdDuringSwap() {
        runCatching { holder.requestFocus() }
    }
}

/** The empty, invisible spot [LanesFocus.holder] points at. D-pad entry skips it (see onEnter). */
@Composable
private fun LaneFocusHolder(focus: LanesFocus) {
    Box(Modifier.size(1.dp).focusRequester(focus.holder).focusable())
}

internal sealed interface LaneMove {
    data class Lane(val index: Int) : LaneMove
    data class Tile(val index: Int) : LaneMove
    data class Letter(val forward: Boolean) : LaneMove
}

/** Key handling and the held-direction state for Lanes, kept apart from drawing. */
internal class LanesBrowse {
    var fast by mutableStateOf(false)
    var hasFocus by mutableStateOf(false)
    var badgeTick by mutableIntStateOf(0)
        private set
    var letterTick by mutableIntStateOf(0)
        private set
    var letterFlash by mutableStateOf(false)
    private val pacer = LetterJumpPacer()

    fun flashLetter() {
        letterFlash = true
        letterTick++
    }

    /**
     * Up and Down step lanes, Left and Right step tiles (or jump letters once held, with
     * [letters]). Up from the first lane is left alone so focus can reach the tab row.
     */
    fun onKey(event: KeyEvent, lane: Int, laneCount: Int, tile: Int, tileCount: Int, letters: Boolean, move: (LaneMove) -> Unit): Boolean {
        val vertical = when (event.key) {
            Key.DirectionUp, Key.DirectionDown -> true
            Key.DirectionLeft, Key.DirectionRight -> false
            else -> return false
        }
        val delta = if (event.key == Key.DirectionUp || event.key == Key.DirectionLeft) -1 else 1
        if (event.type == KeyEventType.KeyUp) {
            fast = false
            return !(vertical && delta < 0 && lane == 0)
        }
        if (event.type != KeyEventType.KeyDown) return false
        val repeat = event.nativeKeyEvent.repeatCount > 0
        fast = repeat
        if (vertical) {
            val next = laneStep(lane, delta, laneCount) ?: return !(delta < 0 && lane == 0)
            move(LaneMove.Lane(next))
            return true
        }
        if (repeat) badgeTick++
        when (if (letters) pacer.pace(event) else LetterJumpPace.Step) {
            LetterJumpPace.Step -> laneStep(tile, delta, tileCount)?.let { move(LaneMove.Tile(it)) }
            LetterJumpPace.Jump -> move(LaneMove.Letter(delta > 0))
            LetterJumpPace.Wait -> Unit
        }
        return true
    }
}

