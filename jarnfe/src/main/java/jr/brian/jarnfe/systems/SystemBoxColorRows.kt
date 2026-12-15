package jr.brian.jarnfe.systems

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.model.theme.ThemeView
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.library.boxcolor.JarnBoxColorStore
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.StacksBoxColorRows
import jr.brian.jarnfe.library.jarnBoxColorsOrNull
import jr.brian.jarnfe.library.rememberJarnBoxColors
import jr.brian.jarnfe.library.rememberStacksShowing

/**
 * The system's Stacks box colour, worn by its own spine and by its games that have none of their
 * own. Shown only while the layout draws systems or games as Stacks.
 */
@Composable
internal fun SystemBoxColorRows(systemId: String) {
    if (!rememberStacksShowing(ThemeView.Systems, ThemeView.Games)) return
    val context = LocalContext.current
    val store = remember(context) { context.jarnBoxColorsOrNull() } ?: return
    val boxes = rememberJarnBoxColors() ?: return
    JarnText(stringResource(R.string.jarnfe_stacks_box_color), JarnTheme.type.heading, JarnTheme.colors.textHigh, maxLines = 1)
    JarnText(stringResource(R.string.jarnfe_stacks_box_color_hint), JarnTheme.type.body, JarnTheme.colors.textMid, maxLines = 2)
    StacksBoxColorRows(
        current = boxes.value.systems[systemId],
        fallback = boxes.value.assigned[systemId],
        defaultHintRes = R.string.jarnfe_stacks_box_color_default_system_hint,
        onChange = { store.setForSystem(systemId, it) },
    )
}

/**
 * Reset appearance: the system's look as [resetAppearance] clears it, and its box colour back to
 * Default. Its games keep their own box colours.
 */
internal fun resetSystemLook(systemId: String, resetAppearance: (String) -> Unit, boxColors: JarnBoxColorStore?) {
    resetAppearance(systemId)
    boxColors?.setForSystem(systemId, null)
}
