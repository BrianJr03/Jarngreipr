package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnButton
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.deck.JarnDeckEntryTarget
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.launch.GameActionsHost
import jr.brian.jarnfe.launch.JarnGameActions
import jr.brian.jarnfe.launch.JarnGameActionsController
import jr.brian.jarnfe.session.JarnSession

internal const val LANES_COMPANION_ID = "lanes.lane-map"

/** The lane list takes this share of the Deck's width, the game and the A to Z grid the rest (196 of 620 in the design). */
private const val LANE_MAP_LIST_SHARE = 0.32f

/** Offers the Lane map to the Deck's Now tab while Lanes is on the Stage. */
@Composable
internal fun OfferLanesCompanion() {
    val companion = remember { JarnLayoutCompanion(LANES_COMPANION_ID) { selection -> LanesLaneMap(selection) } }
    OfferLayoutCompanion(companion)
}

/** What A does on the lane map's focused control, for the hint bar. */
internal class LaneMapHint {
    @get:StringRes
    var label by mutableStateOf<Int?>(null)
}

/** Sets [hint] to [label] while this has focus, and clears it when focus leaves. */
internal fun Modifier.laneMapHint(hint: LaneMapHint, @StringRes label: Int): Modifier =
    onFocusChanged { state ->
        when {
            state.hasFocus -> hint.label = label
            hint.label == label -> hint.label = null
        }
    }

/**
 * The lane map's focus targets, kept across games so the Deck can return to where the player left
 * (rule 1): [spot] is the lane row or letter last focused, [leftFrom] the game on the Stage then.
 */
internal class LaneMapFocus {
    val play = FocusRequester()
    val favorite = FocusRequester()
    private val lanes = HashMap<String, FocusRequester>()
    private val letters = HashMap<Char, FocusRequester>()
    var spot: LaneMapSpot? = null
    var leftFrom: String? = null

    fun lane(key: String): FocusRequester = lanes.getOrPut(key) { FocusRequester() }

    fun letter(letter: Char): FocusRequester = letters.getOrPut(letter) { FocusRequester() }

    fun remember(spot: LaneMapSpot, gameId: String) {
        this.spot = spot
        leftFrom = gameId
    }

    fun forget() {
        spot = null
    }

    /** Where the Deck's entry focus goes for [gameId]: the spot left from when the game is the same, else Play. */
    fun entryFor(gameId: String): FocusRequester = when (val back = laneMapReturn(spot, leftFrom, gameId)) {
        is LaneMapSpot.Lane -> lane(back.key)
        is LaneMapSpot.Letter -> letter(back.letter)
        null -> play
    }
}

/**
 * The Lane map: the lane list on the left, and on the right the selected game (case, title,
 * facts), Play and Favourite, then the A to Z grid. Focus follows the companion spec, section 3.
 * Anything but a game in a lane, such as before Lanes has loaded, falls back to Now itself.
 */
@Composable
internal fun LanesLaneMap(selection: LibrarySelection) {
    val map = rememberLaneMapState()
    val game = (selection as? LibrarySelection.Game)?.takeUnless { it.resume }?.game
    if (game == null || map == null) {
        LibraryNowPanel(selection)
        return
    }
    val focus = remember { LaneMapFocus() }
    val hint = remember { LaneMapHint() }
    JarnInputLayer(enabled = hint.label != null, bindings = { hint.label?.let { hint(JarnAction.Confirm, it) } })
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = JarnTheme.space.deckMargin, vertical = JarnTheme.space.md),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
    ) {
        LaneMapList(map, focus, hint, game.id, Modifier.weight(LANE_MAP_LIST_SHARE).fillMaxHeight())
        Column(Modifier.weight(1f - LANE_MAP_LIST_SHARE), verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
            key(game.id) { LaneMapGame(game, map, focus, hint) }
            LaneMapGrid(map, focus, hint, game.id)
        }
    }
}

/** The selected game's case, title and facts, then Play and Favourite wired into the map's focus order. */
@Composable
private fun LaneMapGame(game: JarnLibraryGame, map: LaneMapState, focus: LaneMapFocus, hint: LaneMapHint) {
    val controller = JarnGameActions.controller
    Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md), verticalAlignment = Alignment.Bottom) {
        NowGameCase(game.title, rememberNowGameArt(game), CompactPoster)
        Column(verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
            JarnText(heroTitle(game.title), JarnTheme.baseType.heading, JarnTheme.colors.textHigh, maxLines = 2)
            NowFactsPlate(remember(game.metadata) { game.metadata.nowFacts() })
        }
    }
    if (controller == null) {
        LaneMapPlayRow(game, null, map, focus, hint)
    } else {
        GameActionsHost(game, controller) { entry ->
            LaneMapEntry(entry) { focus.entryFor(game.id) }
            LaneMapPlayRow(game, controller, map, focus, hint)
        }
    }
}

/**
 * Where the Deck's entry focus ([entry], the one Now gives Play) lands first. It passes focus on at
 * once to [target]: the lane row or letter the player left from when the game is unchanged, else Play.
 */
@Composable
private fun LaneMapEntry(entry: FocusRequester, target: () -> FocusRequester) {
    val latestTarget by rememberUpdatedState(target)
    JarnDeckEntryTarget(entry)
    Box(
        Modifier
            .size(1.dp)
            .focusRequester(entry)
            .onFocusChanged { if (it.isFocused) runCatching { latestTarget().requestFocus() } }
            .focusable(),
    )
}

/** Play and Favourite. Left from Play goes to the open lane's row, Down from either into the grid. */
@Composable
private fun LaneMapPlayRow(
    game: JarnLibraryGame,
    controller: JarnGameActionsController?,
    map: LaneMapState,
    focus: LaneMapFocus,
    hint: LaneMapHint,
) {
    val down = map.entryLetter()?.let(focus::letter) ?: FocusRequester.Cancel
    val left = focus.lane(map.open.key)
    Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm), verticalAlignment = Alignment.CenterVertically) {
        JarnButton(
            label = stringResource(R.string.jarnfe_hint_play),
            onClick = { JarnLibrary.play(game) },
            icon = painterResource(R.drawable.ic_jarn_play),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus.play)
                .onFocusChanged { if (it.isFocused) focus.forget() }
                .focusProperties {
                    this.left = left
                    this.down = down
                }
                .laneMapHint(hint, R.string.jarnfe_hint_play),
        )
        controller?.let { LaneMapFavorite(game, it, focus, hint, down) }
    }
}

@Composable
private fun LaneMapFavorite(
    game: JarnLibraryGame,
    controller: JarnGameActionsController,
    focus: LaneMapFocus,
    hint: LaneMapHint,
    down: FocusRequester,
) {
    val setup = JarnGameActions.setup
    NowFavoriteButton(
        isFavorite = setup?.isFavorite == true,
        enabled = setup != null,
        onToggle = { controller.toggleFavorite(game) },
        modifier = Modifier
            .focusRequester(focus.favorite)
            .onFocusChanged { if (it.isFocused) focus.forget() }
            .focusProperties {
                left = focus.play
                this.down = down
            }
            .laneMapHint(hint, R.string.jarnfe_game_favorite),
    )
}

/** A on a lane row: the Stage takes control in that lane. */
internal fun openLaneOnStage() {
    JarnSession.update { activate(JarnScreen.Stage) }
}
