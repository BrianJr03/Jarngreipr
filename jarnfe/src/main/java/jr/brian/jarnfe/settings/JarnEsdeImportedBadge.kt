package jr.brian.jarnfe.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themes.EsdeImportedState
import jr.brian.jarnfe.themes.JarnImportedThemes
import jr.brian.jarnfe.themes.esdeImportedStates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ImportedIconSize = 16.dp

@get:DrawableRes
private val EsdeImportedState.icon: Int
    get() = when (this) {
        EsdeImportedState.Imported -> R.drawable.ic_jarn_check
        EsdeImportedState.UpdateAvailable -> R.drawable.ic_jarn_replay
    }

@get:StringRes
private val EsdeImportedState.word: Int
    get() = when (this) {
        EsdeImportedState.Imported -> R.string.jarnfe_esde_imported_word
        EsdeImportedState.UpdateAvailable -> R.string.jarnfe_esde_update_word
    }

@get:StringRes
private val EsdeImportedState.description: Int
    get() = when (this) {
        EsdeImportedState.Imported -> R.string.jarnfe_esde_imported_description
        EsdeImportedState.UpdateAvailable -> R.string.jarnfe_esde_update_description
    }

@Composable
private fun EsdeImportedState.color(): Color = when (this) {
    EsdeImportedState.Imported -> JarnTheme.colors.textMid
    EsdeImportedState.UpdateAvailable -> JarnTheme.colors.accent
}

/**
 * Which ES-DE folders already have a layout in Jarn, read off the main thread. It follows the
 * layout list, so it changes as soon as an import or a Delete refreshes it.
 */
@Composable
internal fun rememberEsdeImportedStates(): State<Map<String, EsdeImportedState>> {
    val entries = JarnImportedThemes.entries
    return produceState(emptyMap(), entries) {
        value = withContext(Dispatchers.IO) { esdeImportedStates(entries) }
    }
}

/** An icon with a word, so "Imported" and "Update available" never rely on color alone. */
@Composable
internal fun EsdeImportedBadge(state: EsdeImportedState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(state.icon),
            contentDescription = stringResource(state.description),
            colorFilter = ColorFilter.tint(state.color()),
            modifier = Modifier.size(ImportedIconSize),
        )
        JarnText(stringResource(state.word), JarnTheme.type.caption, state.color(), maxLines = 1)
    }
}

/** The badges by a theme row's arrow, stacked so the imported state never crowds the fit badge. */
@Composable
internal fun EsdeThemeRowBadges(fit: EsdeFitLevel?, imported: EsdeImportedState?) {
    if (fit == null && imported == null) return
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs)) {
        fit?.let { EsdeThemeFitBadge(it) }
        imported?.let { EsdeImportedBadge(it) }
    }
}
