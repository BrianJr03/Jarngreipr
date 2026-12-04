package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.JarnFocusGlide
import jr.brian.core.ui.focus.JarnFocusStyle
import jr.brian.core.ui.focus.jarnFocusGlideHost
import jr.brian.core.ui.focus.jarnFocusGlideItem
import jr.brian.core.ui.focus.jarnInteractive
import jr.brian.core.ui.focus.rememberJarnFocusGlide
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.core.ui.theme.LocalJarnScreenActive
import jr.brian.jarnfe.R

private val LaneRowHeight = 44.dp
private val LaneBarWidth = 3.dp
private val LaneDotSize = 8.dp
private val LaneTrackHeight = 2.dp
private val LetterCellHeight = 26.dp

/**
 * The lanes as the Stage shows them, with the open one and each lane's remembered game, read from
 * the library the Stage reports to. Null until Lanes has something to show.
 */
internal class LaneMapState(
    val lanes: List<LibraryLane>,
    val openIndex: Int,
    private val remembered: (LibraryLane) -> Int,
    val titleKey: (String) -> String,
    val letters: Boolean,
) {
    val open: LibraryLane get() = lanes[openIndex]

    fun focusedIn(lane: LibraryLane): Int = remembered(lane)

    /** The letters the open lane has games under; none on Recent or when the list isn't in name order. */
    val enabled: Set<Char> = if (letters) laneMapLetters(open, titleKey) else emptySet()

    val currentLetter: Char? = if (letters) laneMapCurrentLetter(open, remembered(open), titleKey) else null

    fun entryLetter(): Char? = laneMapEntryLetter(currentLetter, enabled)
}

@Composable
internal fun rememberLaneMapState(): LaneMapState? {
    val state = JarnLibrary.state
    val recentTitle = stringResource(R.string.jarnfe_now_group_recent)
    val lanes = remember(state.systems.items, state.allGames.items, state.recent.items, recentTitle) {
        libraryLanes(state.systems.items, state.allGames.items, state.recent.items, recentTitle)
    }
    if (lanes.isEmpty()) return null
    val open = laneIndexFor(lanes, LibraryLanesMemory.laneKey, state.focusedSystemId)
    val remembered: (LibraryLane) -> Int = { lane ->
        laneFocusIndex(lane, if (lane.isRecent) state.focusedRecentId else state.focusedGameBySystem[lane.systemId])
    }
    return LaneMapState(lanes, open, remembered, state.allGames.letterJumpKey(), state.allGames.letterJumpEnabled())
}

/**
 * The lane list. Moving focus to a row opens that lane on the Stage at once (section 3), A hands
 * control to the Stage there, and Right goes to Play. The open lane keeps its accent bar wherever
 * focus is, and one ring glides down the list.
 */
@Composable
internal fun LaneMapList(map: LaneMapState, focus: LaneMapFocus, hint: LaneMapHint, gameId: String, modifier: Modifier) {
    val glide = rememberJarnFocusGlide(JarnTheme.radius.mdShape)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
        JarnText(
            text = stringResource(R.string.jarnfe_theme_template_lanes).uppercase(),
            style = JarnTheme.baseType.captionStrong,
            color = JarnTheme.colors.textLow,
            maxLines = 1,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .jarnFocusGlideHost(glide)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
        ) {
            map.lanes.forEachIndexed { index, lane ->
                LaneMapRow(lane, index == map.openIndex, map.focusedIn(lane), focus, hint, gameId, glide)
            }
        }
    }
}

@Composable
private fun LaneMapRow(
    lane: LibraryLane,
    open: Boolean,
    focusedIndex: Int,
    focus: LaneMapFocus,
    hint: LaneMapHint,
    gameId: String,
    glide: JarnFocusGlide,
) {
    val source = remember { MutableInteractionSource() }
    val shape = JarnTheme.radius.mdShape
    val colors = JarnTheme.colors
    LaneMapFollowsGame(focus, LaneMapSpot.Lane(lane.key), gameId)
    Box(
        Modifier
            .fillMaxWidth()
            .height(LaneRowHeight)
            .focusRequester(focus.lane(lane.key))
            .onFocusChanged {
                if (!it.isFocused) return@onFocusChanged
                focus.remember(LaneMapSpot.Lane(lane.key), gameId)
                if (!open) LibraryLanesMemory.laneKey = lane.key
            }
            .focusProperties { right = focus.play }
            .laneMapHint(hint, R.string.jarnfe_lanes_map_hint_open)
            .jarnFocusGlideItem(glide)
            .jarnInteractive(shape, source, focusStyle = JarnFocusStyle.Glide, onClick = ::openLaneOnStage)
            .then(if (open) Modifier.background(colors.raised, shape) else Modifier),
    ) {
        if (open) LaneMapBar(Modifier.align(Alignment.CenterStart))
        LaneMapRowText(lane, open, Modifier.padding(start = JarnTheme.space.md, end = JarnTheme.space.sm, top = 5.dp))
        LaneMapTrack(laneMapTrack(focusedIndex, lane.games.size), open, Modifier.align(Alignment.BottomStart))
    }
}

@Composable
private fun LaneMapBar(modifier: Modifier) {
    Box(
        modifier
            .padding(start = JarnTheme.space.xs, top = 10.dp, bottom = 10.dp)
            .width(LaneBarWidth)
            .fillMaxHeight()
            .background(JarnTheme.colors.accent, JarnTheme.radius.smShape),
    )
}

@Composable
private fun LaneMapRowText(lane: LibraryLane, open: Boolean, modifier: Modifier) {
    val colors = JarnTheme.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md), verticalAlignment = Alignment.Top) {
        JarnText(lane.title, JarnTheme.baseType.labelStrong, if (open) colors.textHigh else colors.textMid, Modifier.weight(1f), maxLines = 1)
        val count = lane.games.size
        val text = if (lane.isRecent) {
            stringResource(R.string.jarnfe_lanes_recent_count, count)
        } else {
            pluralStringResource(R.plurals.jarnfe_library_game_count, count, count)
        }
        JarnText(text, JarnTheme.baseType.caption, colors.textLow, maxLines = 1)
    }
}

/** Where the lane was left: a dot along a thin track, accented on the open lane. */
@Composable
private fun LaneMapTrack(fraction: Float, open: Boolean, modifier: Modifier) {
    val colors = JarnTheme.colors
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .padding(start = JarnTheme.space.md, end = JarnTheme.space.sm, bottom = 9.dp)
            .height(LaneDotSize),
    ) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(LaneTrackHeight).background(colors.line, JarnTheme.radius.smShape))
        Box(
            Modifier
                .offset(x = (maxWidth - LaneDotSize) * fraction)
                .size(LaneDotSize)
                .background(if (open) colors.accent else colors.textLow, CircleShape),
        )
    }
}

/**
 * While the Deck has control and focus sits on [spot], the game the Stage shows follows along, so a
 * lane switch from the map still counts as the same place when the Deck comes back (rule 1).
 */
@Composable
private fun LaneMapFollowsGame(focus: LaneMapFocus, spot: LaneMapSpot, gameId: String) {
    val active = LocalJarnScreenActive.current
    SideEffect { if (active && focus.spot == spot) focus.leftFrom = gameId }
}

/**
 * The A to Z grid, 13 by 2, for the open lane. Letters without games, and every letter on Recent,
 * can't take focus. A jumps the Stage's lane there and focus stays; Up from the top row goes to
 * Play or Favourite by column, and Left from the first column to the open lane's row.
 */
@Composable
internal fun LaneMapGrid(map: LaneMapState, focus: LaneMapFocus, hint: LaneMapHint, gameId: String) {
    val glide = rememberJarnFocusGlide(JarnTheme.radius.smShape)
    JarnText(
        text = stringResource(R.string.jarnfe_lanes_map_jump_title).uppercase(),
        style = JarnTheme.baseType.captionStrong,
        color = JarnTheme.colors.textLow,
        maxLines = 1,
    )
    Column(Modifier.fillMaxWidth().jarnFocusGlideHost(glide), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LaneMapLetters.chunked(LANE_MAP_COLUMNS).forEachIndexed { row, letters ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                letters.forEachIndexed { column, letter ->
                    LaneMapLetter(letter, row, column, map, focus, hint, gameId, glide, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LaneMapLetter(
    letter: Char,
    row: Int,
    column: Int,
    map: LaneMapState,
    focus: LaneMapFocus,
    hint: LaneMapHint,
    gameId: String,
    glide: JarnFocusGlide,
    modifier: Modifier,
) {
    val enabled = letter in map.enabled
    val current = letter == map.currentLetter
    val colors = JarnTheme.colors
    val shape = JarnTheme.radius.smShape
    val source = remember { MutableInteractionSource() }
    val up: FocusRequester? = if (row == 0) {
        if (laneMapUp(column) == LaneMapUp.Favorite) focus.favorite else focus.play
    } else {
        null
    }
    LaneMapFollowsGame(focus, LaneMapSpot.Letter(letter), gameId)
    Box(
        modifier = modifier
            .height(LetterCellHeight)
            .focusRequester(focus.letter(letter))
            .onFocusChanged { if (it.isFocused) focus.remember(LaneMapSpot.Letter(letter), gameId) }
            .focusProperties {
                canFocus = enabled
                up?.let { this.up = it }
                if (column == 0) left = focus.lane(map.open.key)
            }
            .laneMapHint(hint, R.string.jarnfe_lanes_map_hint_jump)
            .jarnFocusGlideItem(glide)
            .jarnInteractive(shape, source, enabled = enabled, focusStyle = JarnFocusStyle.Glide) { jumpTo(map, letter) }
            .then(if (current) Modifier.background(colors.accent, shape) else Modifier)
            .semantics { contentDescription = letter.toString() },
        contentAlignment = Alignment.Center,
    ) {
        val color = when {
            current -> colors.onAccent
            enabled -> colors.textMid
            else -> colors.line
        }
        JarnText(letter.toString(), JarnTheme.baseType.labelStrong, color, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** A on a letter: the open lane jumps to its first game under [letter], with the Stage's letter bubble. */
private fun jumpTo(map: LaneMapState, letter: Char) {
    val lane = map.open
    val index = laneMapLetterTarget(lane, letter, map.titleKey) ?: return
    LibraryLanesMemory.jump = LaneJump(lane.key, lane.games[index].id)
}
