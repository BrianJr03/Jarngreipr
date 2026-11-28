package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.jarnfe.R
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.themes.JarnThorSettings

/** True when this device has the Thor settings screen Jarn can open. */
@Composable
internal fun rememberThorSettingsAvailable(): Boolean {
    val context = LocalContext.current
    return remember(context) { JarnThorSettings.isAvailable(context.packageManager) }
}

/** Opens Thor settings; with [stepsOnDeck] it goes to the top screen while the steps stay below. */
@Composable
internal fun OpenThorSettingsRow(stepsOnDeck: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val hint = if (stepsOnDeck) R.string.jarnfe_esde_script_open_thor_hint_top else R.string.jarnfe_esde_script_open_thor_hint
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_esde_script_open_thor),
        onClick = {
            if (!JarnThorSettings.open(context, stepsOnDeck)) JarnNotices.show(R.string.jarnfe_esde_script_open_thor_failed)
        },
        modifier = modifier.fillMaxWidth(),
        supporting = stringResource(hint),
    )
}
