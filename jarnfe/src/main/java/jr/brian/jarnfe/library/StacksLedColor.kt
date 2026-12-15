package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.toArgb
import jr.brian.core.model.CommandPanelPalette
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.look.commandpanel.rememberCommandPanelPalette

private const val OPAQUE_ALPHA = 0xFF shl 24

/**
 * The colour LED boxes show: Command Panel's accent, live, whether or not the Look matches Command
 * Panel. While Command Panel can't be read (not installed, not verified, never opened) it is the
 * active look's accent. Command Panel is only read while [enabled], so a player with no LED boxes
 * never touches it.
 */
@Composable
internal fun rememberStacksLedArgb(enabled: Boolean): State<Int> {
    val palette = rememberCommandPanelPalette(enabled).value
    return rememberUpdatedState(stacksLedArgb(palette, JarnTheme.colors.accent.toArgb()))
}

/** [palette]'s accent, made opaque, or [lookAccent] when there is no palette or it has no accent. */
internal fun stacksLedArgb(palette: CommandPanelPalette?, lookAccent: Int): Int =
    palette?.accent?.takeIf { it != 0 }?.let { it or OPAQUE_ALPHA } ?: (lookAccent or OPAQUE_ALPHA)
