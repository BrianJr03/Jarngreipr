package jr.brian.jarnfe.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnToggleRow
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.frontend.look.JarnLookStore
import jr.brian.frontend.look.JarnSpotlightPreview
import jr.brian.jarnfe.R
import jr.brian.jarnfe.wallpaper.jarnDisabledRowBacking

/** The top screen previewing the bottom screen's focus. Two screens only. */
@Composable
internal fun SpotlightSettingsGroup(store: JarnLookStore, display: JarnDisplayPrefs) {
    SettingsGroup(R.string.jarnfe_settings_spotlight_title) {
        SpotlightVisibleRow(store, display.spotlightVisible)
        SpotlightPreviewRow(display.spotlightPreview, enabled = display.spotlightVisible) {
            store.updateDisplay { it.copy(spotlightPreview = it.spotlightPreview.next()) }
        }
        SpotlightDetailsRow(!display.spotlightArtView, enabled = display.spotlightVisible) { show ->
            store.updateDisplay { it.copy(spotlightArtView = !show) }
        }
    }
}

/** The same choice as holding Select while Spotlight shows. Stays focusable while Spotlight is off. */
@Composable
private fun SpotlightDetailsRow(shown: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    JarnToggleRow(
        label = stringResource(R.string.jarnfe_settings_spotlight_details),
        checked = shown,
        onCheckedChange = onChange,
        modifier = Modifier.fillMaxWidth().jarnDisabledRowBacking(enabled),
        supporting = stringResource(R.string.jarnfe_settings_spotlight_details_hint),
        enabled = enabled,
        focusableWhenDisabled = true,
    )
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

/** Stays focusable while Spotlight is off, so the D-pad walk doesn't skip it. */
@Composable
private fun SpotlightPreviewRow(preview: JarnSpotlightPreview, enabled: Boolean, onClick: () -> Unit) {
    JarnValueRow(
        label = stringResource(R.string.jarnfe_settings_spotlight_previews),
        value = stringResource(preview.labelRes),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().jarnDisabledRowBacking(enabled),
        supporting = stringResource(preview.hintRes),
        enabled = enabled,
        focusableWhenDisabled = true,
    )
}

@get:StringRes
private val JarnSpotlightPreview.labelRes: Int
    get() = when (this) {
        JarnSpotlightPreview.Video -> R.string.jarnfe_settings_spotlight_previews_video
        JarnSpotlightPreview.Art -> R.string.jarnfe_settings_spotlight_previews_art
    }

@get:StringRes
private val JarnSpotlightPreview.hintRes: Int
    get() = when (this) {
        JarnSpotlightPreview.Video -> R.string.jarnfe_settings_spotlight_previews_video_hint
        JarnSpotlightPreview.Art -> R.string.jarnfe_settings_spotlight_previews_art_hint
    }

internal fun JarnSpotlightPreview.next(): JarnSpotlightPreview =
    JarnSpotlightPreview.entries[(ordinal + 1) % JarnSpotlightPreview.entries.size]
