package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.themes.rememberJarnActiveTheme

/** Whether system cards drawn by [layoutId] (by default, the layout drawing Systems) show Jarn's focus border. */
@Composable
internal fun rememberSystemFocusBorder(layoutId: String = rememberJarnActiveTheme().systems.id): Boolean =
    rememberJarnDisplay().systemFocusBorder(layoutId)

/** Whether game covers and rows drawn by [layoutId] (by default, the layout drawing Games) show Jarn's focus border. */
@Composable
internal fun rememberGameFocusBorder(layoutId: String = rememberJarnActiveTheme().games.id): Boolean =
    rememberJarnDisplay().gameFocusBorder(layoutId)
