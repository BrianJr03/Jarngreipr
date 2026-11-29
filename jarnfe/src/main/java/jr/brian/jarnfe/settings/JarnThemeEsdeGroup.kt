package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnExpanderRow
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themes.JarnThemeGroups
import jr.brian.jarnfe.themes.JarnThemeOption

/**
 * The layout cards: built-ins, templates and other layouts in the grid, then imports from ES-DE in
 * a group that starts closed. It starts open, and opens again, whenever the active layout is in it,
 * so focus never has to reach a card that isn't shown. Open or closed lasts only while Settings is up.
 */
@Composable
internal fun JarnThemeCards(
    groups: JarnThemeGroups,
    focus: JarnThemeCardFocus,
    onPick: (JarnThemeOption) -> Unit,
    onFocusChanged: (key: String, isFocused: Boolean) -> Unit,
) {
    var esdeOpen by remember { mutableStateOf(groups.activeFromEsde) }
    LaunchedEffect(groups.activeFromEsde) { if (groups.activeFromEsde) esdeOpen = true }
    JarnThemeCardGrid(groups.main, focus, onPick, onFocusChanged)
    JarnThemeEsdeGroup(
        options = groups.esde,
        open = esdeOpen,
        onToggle = { esdeOpen = !esdeOpen },
        focus = focus,
        onPick = onPick,
        onFocusChanged = onFocusChanged,
    )
}

/** Gone once its last layout is deleted. Its cards are only composed while it's open. */
@Composable
private fun JarnThemeEsdeGroup(
    options: List<JarnThemeOption>,
    open: Boolean,
    onToggle: () -> Unit,
    focus: JarnThemeCardFocus,
    onPick: (JarnThemeOption) -> Unit,
    onFocusChanged: (key: String, isFocused: Boolean) -> Unit,
) {
    if (options.isEmpty()) return
    JarnExpanderRow(
        label = stringResource(R.string.jarnfe_theme_esde_group, options.size),
        expanded = open,
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(
            if (options.any { it.entry.ownColors }) R.string.jarnfe_theme_esde_group_hint_own_colors else R.string.jarnfe_theme_esde_group_hint,
        ),
    )
    if (open) JarnThemeCardGrid(options, focus, onPick, onFocusChanged)
}
