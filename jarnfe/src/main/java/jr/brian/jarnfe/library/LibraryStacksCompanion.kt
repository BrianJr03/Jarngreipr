package jr.brian.jarnfe.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.core.ui.theme.LocalJarnScreenActive
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.session.JarnSession

/** Offers the Shelf map to the Deck's Now tab while a Stacks game shelf is on the Stage. */
@Composable
internal fun OfferStacksCompanion(map: StacksShelfMap) {
    val companion = remember(map) {
        JarnLayoutCompanion(STACKS_COMPANION_ID) { selection -> StacksShelfMapCompanion(map, selection) }
    }
    OfferLayoutCompanion(companion)
}

/**
 * Where the map last had focus, so coming back to the Deck lands there again while the Stage
 * still shows the same game (rule 1 of the companion controller spec). Otherwise focus goes to Play.
 */
private class StacksMapReturn {
    var gameId: String? = null
    var onMap = false
}

/**
 * The Shelf map companion: the map strip on top, then the pulled-out game as Now shows it (case,
 * title, facts, Play and Favourite, description). Anything but a game, such as a system while the
 * shelf loads, falls back to Now itself.
 */
@Composable
internal fun StacksShelfMapCompanion(map: StacksShelfMap, selection: LibrarySelection) {
    val game = (selection as? LibrarySelection.Game)?.takeUnless { it.resume }?.game
    if (game == null || map.count == 0) {
        LibraryNowPanel(selection)
        return
    }
    val mapFocus = remember { FocusRequester() }
    val playEntry = remember { FocusRequester() }
    val back = remember { StacksMapReturn() }
    val focus = remember(mapFocus, playEntry) { NowCompanionFocus(up = mapFocus, playEntry = playEntry) }
    StacksMapReturnsFocus(back, game.id, mapFocus)
    Column(Modifier.fillMaxSize()) {
        StacksMapSection(map, mapFocus, playEntry, onFocused = { onMap ->
            back.onMap = onMap
            if (onMap) back.gameId = game.id
        })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            CompositionLocalProvider(LocalNowCompanionFocus provides focus) { NowGameView(game) }
        }
    }
}

/** Puts focus back on the map when the Deck takes control again and the game hasn't changed. */
@Composable
private fun StacksMapReturnsFocus(back: StacksMapReturn, gameId: String, mapFocus: FocusRequester) {
    val active = LocalJarnScreenActive.current
    LaunchedEffect(active) {
        if (!active || !back.onMap || back.gameId != gameId) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        runCatching { mapFocus.requestFocus() }
    }
}

@Composable
private fun StacksMapSection(
    map: StacksShelfMap,
    mapFocus: FocusRequester,
    playEntry: FocusRequester,
    onFocused: (Boolean) -> Unit,
) {
    val space = JarnTheme.space
    var mapHasFocus by remember { mutableStateOf(false) }
    JarnInputLayer(enabled = mapHasFocus, bindings = { hint(JarnAction.Confirm, R.string.jarnfe_stacks_map_hint_open) })
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = space.deckMargin, end = space.deckMargin, top = space.md),
        verticalArrangement = Arrangement.spacedBy(space.sm),
    ) {
        StacksMapHeader(map)
        StacksMapStrip(
            map = map,
            mapFocus = mapFocus,
            playEntry = playEntry,
            onOpen = { index -> openOnStage(map, index) },
            onFocused = { has ->
                mapHasFocus = has
                onFocused(has)
            },
        )
    }
}

/** A on the map: the shelf eases to the caret's game and the Stage takes control there. */
private fun openOnStage(map: StacksShelfMap, index: Int) {
    map.moveTo(index, eased = true)
    JarnSession.update { activate(JarnScreen.Stage) }
}

@Composable
private fun StacksMapHeader(map: StacksShelfMap) {
    val colors = JarnTheme.colors
    val center = map.center.coerceIn(0, (map.count - 1).coerceAtLeast(0))
    val letter = stacksMapStopOf(map.stops, center)?.label.orEmpty()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        JarnText(
            text = stringResource(R.string.jarnfe_stacks_map_title).uppercase(),
            style = JarnTheme.baseType.captionStrong,
            color = colors.textLow,
            maxLines = 1,
        )
        JarnText(
            text = stringResource(R.string.jarnfe_stacks_map_position, center + 1, map.count, letter),
            style = JarnTheme.baseType.caption,
            color = colors.textMid,
            maxLines = 1,
        )
    }
}
