package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnToggleRow
import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.R

/** The top screen previewing the bottom screen's focus. Two screens only. */
@Composable
internal fun SpotlightSettingsGroup(store: JarnLookStore, display: JarnDisplayPrefs) {
    SettingsGroup(R.string.jarnfe_settings_spotlight_title) {
        SpotlightVisibleRow(store, display.spotlightVisible)
    }
}

@Composable
private fun SpotlightVisibleRow(store: JarnLookStore, visible: Boolean) {
    JarnToggleRow(
        label = stringResource(R.string.jarnfe_settings_spotlight_show),
        checked = visible,
        onCheckedChange = { show -> store.updateDisplay { it.copy(spotlightVisible = show) } },
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_settings_spotlight_show_hint),
    )
}
