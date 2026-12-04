package jr.brian.jarnfe.launch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.model.theme.ThemeView
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.StacksBoxColorRows
import jr.brian.jarnfe.library.StacksBoxPreset
import jr.brian.jarnfe.library.jarnBoxColorsOrNull
import jr.brian.jarnfe.library.rememberJarnBoxColors
import jr.brian.jarnfe.library.rememberStacksShowing

/** The More sheet's way into the game's box colour, shown only while its games draw as Stacks. */
@Composable
internal fun GameBoxColorRow(game: JarnLibraryGame, onOpen: () -> Unit) {
    if (!rememberStacksShowing(ThemeView.Games)) return
    val boxes = rememberJarnBoxColors() ?: return
    val focus = remember { FocusRequester() }
    ReturnFocusEffect(GameActionsPage.BoxColor, focus)
    val own = boxes.value.games[game.id]
    JarnValueRow(
        label = stringResource(R.string.jarnfe_stacks_box_color),
        value = stringResource(StacksBoxPreset.nameResOf(own)),
        supporting = stringResource(R.string.jarnfe_stacks_box_color_hint),
        onClick = onOpen,
        modifier = Modifier.focusRequester(focus),
    )
}

/** The game's own box colour. Default falls back to its system's own colour, then its assigned preset. */
@Composable
internal fun GameBoxColorPage(game: JarnLibraryGame, firstFocus: FocusRequester) {
    val context = LocalContext.current
    val store = remember(context) { context.jarnBoxColorsOrNull() } ?: return
    val boxes = rememberJarnBoxColors() ?: return
    JarnText(stringResource(R.string.jarnfe_stacks_box_color), JarnTheme.type.heading, JarnTheme.colors.textHigh, maxLines = 1)
    JarnText(game.title, JarnTheme.type.body, JarnTheme.colors.textMid, maxLines = 2)
    StacksBoxColorRows(
        current = boxes.value.games[game.id],
        fallback = boxes.value.forSystem(game.systemId),
        defaultHintRes = R.string.jarnfe_stacks_box_color_default_game_hint,
        onChange = { store.setForGame(game.id, it) },
        firstModifier = Modifier.focusRequester(firstFocus),
    )
}
