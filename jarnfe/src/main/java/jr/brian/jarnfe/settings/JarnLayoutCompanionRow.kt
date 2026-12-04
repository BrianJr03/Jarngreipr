package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnToggleRow
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.R

/** One switch for every layout. A layout without a companion keeps the usual Now. */
@Composable
internal fun JarnLayoutCompanionSetting(store: JarnLookStore) {
    val display by store.displayState.collectAsState()
    JarnToggleRow(
        label = stringResource(R.string.jarnfe_settings_layout_companion),
        checked = display.layoutCompanion,
        onCheckedChange = { on -> store.updateDisplay { it.copy(layoutCompanion = on) } },
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_settings_layout_companion_hint),
    )
}
