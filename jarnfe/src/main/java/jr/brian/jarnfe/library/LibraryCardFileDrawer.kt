package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnButton
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.deck.JarnDeckEntryTarget
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.launch.GameActionsHost
import jr.brian.jarnfe.launch.JarnGameActions
import jr.brian.jarnfe.launch.JarnGameActionsController

/** The card's back takes this share of the Deck's width, the drawer's grid the rest (250 of 620 in the design). */
private const val CARD_FILE_BACK_SHARE = 0.42f
private val CardFileDrawerTitleSize = 24.sp
private val CardFileDrawerTitleLine = 26.sp

/** What A does on the Drawer's focused control, for the hint bar. */
internal class CardFileDrawerHint {
    @get:StringRes
    var label by mutableStateOf<Int?>(null)
}

/** Sets [hint] to [label] while this has focus, and clears it when focus leaves. */
internal fun Modifier.cardFileDrawerHint(hint: CardFileDrawerHint, @StringRes label: Int): Modifier =
    onFocusChanged { state ->
        when {
            state.hasFocus -> hint.label = label
            hint.label == label -> hint.label = null
        }
    }

/**
 * The Card File's companion on the Deck's Now tab: the back of the [selection]'s card on the left
 * (Now's compact case, title, the facts plate with its rating, Play and Favourite stacked) and the drawer's A to Z grid on the
 * right. Focus follows the companion spec, section 5: Play and Favourite go right into the grid at
 * the current letter, and Left from the grid's first column comes back to Play.
 */
@Composable
internal fun LibraryCardFileDrawer(selection: LibrarySelection) {
    val view = CardFileDrawerLink.view ?: return
    val hint = remember { CardFileDrawerHint() }
    val focus = remember { CardFileDrawerFocus() }
    JarnInputLayer(
        enabled = hint.label != null,
        bindings = { hint.label?.let { hint(JarnAction.Confirm, it) } },
    )
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = JarnTheme.space.deckMargin, vertical = JarnTheme.space.md),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.lg),
    ) {
        Box(Modifier.weight(CARD_FILE_BACK_SHARE)) {
            (selection as? LibrarySelection.Game)?.game?.let { game ->
                key(game.id) { CardFileDrawerBack(game, focus, { focus.entry(view) }, hint) }
            }
        }
        CardFileDrawerGrid(view, focus, hint, (selection as? LibrarySelection.Game)?.game?.id, Modifier.weight(1f - CARD_FILE_BACK_SHARE))
    }
}

/** The back of the focused game's card, with Play and Favourite wired into the Drawer's focus order. */
@Composable
private fun CardFileDrawerBack(
    game: JarnLibraryGame,
    focus: CardFileDrawerFocus,
    gridEntry: () -> FocusRequester,
    hint: CardFileDrawerHint,
) {
    val controller = JarnGameActions.controller
    Column(verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
        NowGameCase(game.title, rememberNowGameArt(game), CompactPoster)
        JarnText(
            text = heroTitle(game.title),
            style = JarnTheme.baseType.heading.copy(fontSize = CardFileDrawerTitleSize, lineHeight = CardFileDrawerTitleLine, fontWeight = FontWeight.SemiBold),
            color = JarnTheme.colors.textHigh,
            maxLines = 1,
        )
        NowFactsPlate(remember(game.metadata) { game.metadata.nowFacts() })
        if (controller == null) {
            CardFileDrawerPlay(game, focus, gridEntry, hint)
        } else {
            GameActionsHost(game, controller) { entry ->
                CardFileDrawerEntry(entry) { cardFileDrawerReturn(focus.spot, game.id)?.let(focus::cell) ?: focus.play }
                Column(verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm)) {
                    CardFileDrawerPlay(game, focus, gridEntry, hint)
                    CardFileDrawerFavorite(game, controller, focus, gridEntry, hint)
                }
            }
        }
    }
}

/**
 * Where the Deck's entry focus ([entry], the one Now gives Play) lands first. It passes focus on at
 * once to [target]: the letter cell the player left from when the game is unchanged, else Play.
 */
@Composable
internal fun CardFileDrawerEntry(entry: FocusRequester, target: () -> FocusRequester) {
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

/** Play; Down goes to Favourite and Right into the grid. Focusing it forgets the grid spot. */
@Composable
private fun CardFileDrawerPlay(
    game: JarnLibraryGame,
    focus: CardFileDrawerFocus,
    gridEntry: () -> FocusRequester,
    hint: CardFileDrawerHint,
) {
    JarnButton(
        label = stringResource(R.string.jarnfe_hint_play),
        onClick = { JarnLibrary.play(game) },
        icon = painterResource(R.drawable.ic_jarn_play),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus.play)
            .onFocusChanged { if (it.isFocused) focus.spot = null }
            .focusProperties {
                down = focus.favorite
                right = gridEntry()
            }
            .cardFileDrawerHint(hint, R.string.jarnfe_hint_play),
    )
}

/** Favourite, stacked under Play since the card's column is narrow; Up goes to Play and Right into the grid. */
@Composable
private fun CardFileDrawerFavorite(
    game: JarnLibraryGame,
    controller: JarnGameActionsController,
    focus: CardFileDrawerFocus,
    gridEntry: () -> FocusRequester,
    hint: CardFileDrawerHint,
) {
    val setup = JarnGameActions.setup
    NowFavoriteButton(
        isFavorite = setup?.isFavorite == true,
        enabled = setup != null,
        onToggle = { controller.toggleFavorite(game) },
        modifier = Modifier
            .focusRequester(focus.favorite)
            .onFocusChanged { if (it.isFocused) focus.spot = null }
            .focusProperties {
                up = focus.play
                right = gridEntry()
            }
            .cardFileDrawerHint(hint, R.string.jarnfe_game_favorite),
    )
}
