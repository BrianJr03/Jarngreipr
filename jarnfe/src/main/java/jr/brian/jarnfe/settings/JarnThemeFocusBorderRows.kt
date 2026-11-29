package jr.brian.jarnfe.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnToggleRow
import jr.brian.jarnfe.R
import jr.brian.jarnfe.look.jarnLookStoreOrNull

/** [layoutId]'s System and Game focus border options, saved for that layout alone. */
@Composable
internal fun JarnThemeFocusBorderSettings(layoutId: String) {
    val context = LocalContext.current
    val store = remember(context) { context.jarnLookStoreOrNull() } ?: return
    val display by store.displayState.collectAsState()
    JarnThemeFocusBorderRows(
        system = display.systemFocusBorder(layoutId),
        game = display.gameFocusBorder(layoutId),
        onSystem = { on -> store.updateDisplay { it.withSystemFocusBorder(layoutId, on) } },
        onGame = { on -> store.updateDisplay { it.withGameFocusBorder(layoutId, on) } },
    )
}

@Composable
internal fun JarnThemeFocusBorderRows(
    system: Boolean,
    game: Boolean,
    onSystem: (Boolean) -> Unit,
    onGame: (Boolean) -> Unit,
) {
    FocusBorderRow(R.string.jarnfe_theme_system_focus_border, R.string.jarnfe_theme_system_focus_border_hint, system, onSystem)
    FocusBorderRow(R.string.jarnfe_theme_game_focus_border, R.string.jarnfe_theme_game_focus_border_hint, game, onGame)
}

@Composable
private fun FocusBorderRow(@StringRes labelRes: Int, @StringRes hintRes: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    JarnToggleRow(
        label = stringResource(labelRes),
        checked = on,
        onCheckedChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(hintRes),
    )
}
