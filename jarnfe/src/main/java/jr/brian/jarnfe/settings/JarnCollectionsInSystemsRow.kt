package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnToggleRow
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.drawsCollectionsInSystems
import jr.brian.jarnfe.themes.rememberJarnActiveTheme

/** Stays in reach under Lanes and ES-DE layouts, which don't show collections, and says so. */
@Composable
internal fun CollectionsInSystemsRow(store: JarnLookStore, shown: Boolean) {
    val drawn = rememberJarnActiveTheme().systems.drawsCollectionsInSystems
    val hint = if (drawn) {
        R.string.jarnfe_settings_collections_in_systems_hint
    } else {
        R.string.jarnfe_settings_collections_in_systems_unsupported
    }
    JarnToggleRow(
        label = stringResource(R.string.jarnfe_settings_collections_in_systems),
        checked = shown,
        onCheckedChange = { show -> store.updateDisplay { it.copy(collectionsInSystems = show) } },
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(hint),
    )
}
