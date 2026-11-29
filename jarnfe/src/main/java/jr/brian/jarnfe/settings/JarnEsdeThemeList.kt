package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.core.ui.theme.LocalJarnScreenActive
import jr.brian.frontend.library.setup.EsdeSettings
import jr.brian.frontend.look.esde.EsdeSystemRef
import jr.brian.frontend.look.themes.EsdeThemeFolder
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.look.jarnLookStoreOrNull
import jr.brian.jarnfe.themes.EsdeImportStep
import jr.brian.jarnfe.themes.EsdeImportedState
import jr.brian.jarnfe.themes.EsdeThemeFit
import jr.brian.jarnfe.themes.JarnEsdeFocusPreview
import jr.brian.jarnfe.themes.JarnEsdePreviewFit
import jr.brian.jarnfe.themes.JarnEsdePreviewLoading
import jr.brian.jarnfe.themes.JarnEsdeThemeReads
import jr.brian.jarnfe.themes.JarnEsdeThemeReadsCache
import jr.brian.jarnfe.themes.JarnThemeChoice
import jr.brian.jarnfe.themes.ThemePreviewEffect

/**
 * The ES-DE themes to pick from. Resting on one shows it in the live preview, read in memory
 * from ES-DE's folder; nothing is installed until A. Every theme is read in the background, a
 * few at a time, so each row fills in how well it fits.
 */
@Composable
internal fun EsdeThemeList(step: EsdeImportStep.Choosing, focus: Modifier, onPick: (EsdeThemeFolder, EsdeSettings?) -> Unit) {
    val reads = rememberEsdeThemeReads(step.settings)
    val scope = rememberCoroutineScope()
    val preview = remember(reads) { JarnEsdeFocusPreview(reads, scope) }
    EsdeFocusedThemePreview(preview, reads)
    LaunchedEffect(reads, step.themes) { reads.fitAll(step.themes) }
    val imported by rememberEsdeImportedStates()
    step.themes.forEachIndexed { index, theme ->
        EsdeThemeRow(
            theme = theme,
            fit = reads.fits[theme.folder],
            imported = imported[theme.folder.path],
            onClick = { onPick(theme, step.settings) },
            onFocus = { focused -> if (focused) preview.focus(theme) else preview.blur(theme) },
            modifier = if (index == 0) focus else Modifier.fillMaxWidth(),
        )
    }
}

/**
 * A theme, with how well it fits (#601) once it has been read: words in the supporting line and an
 * icon with a word by the arrow. Under that badge, whether it's already imported or changed since.
 */
@Composable
private fun EsdeThemeRow(
    theme: EsdeThemeFolder,
    fit: EsdeThemeFit?,
    imported: EsdeImportedState?,
    onClick: () -> Unit,
    onFocus: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val level = fit?.level
    JarnValueRow(
        label = theme.name,
        value = if (theme.isCurrent) stringResource(R.string.jarnfe_esde_import_in_use) else "",
        onClick = onClick,
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) },
        supporting = fit?.supportingText(),
        statusIcon = { EsdeThemeRowBadges(level, imported) },
    )
}

/** Shows the focused theme on both screens while this screen is in front, with how well it fits, and names a first read in progress. */
@Composable
private fun EsdeFocusedThemePreview(preview: JarnEsdeFocusPreview, reads: JarnEsdeThemeReads) {
    val shown = preview.shown
    val choice = remember(shown) { shown?.let { JarnThemeChoice(it) } }
    val active = LocalJarnScreenActive.current
    ThemePreviewEffect(choice.takeIf { active }, ::settingsOpen)
    EsdePreviewFitEffect(preview.shownFit(reads.fits).takeIf { active && choice != null })
    val loading = preview.loading?.name
    DisposableEffect(loading) {
        JarnEsdePreviewLoading.name = loading
        onDispose { if (JarnEsdePreviewLoading.name == loading) JarnEsdePreviewLoading.name = null }
    }
}

@Composable
private fun EsdePreviewFitEffect(fit: EsdeThemeFit?) {
    DisposableEffect(fit) {
        JarnEsdePreviewFit.fit = fit
        onDispose { if (JarnEsdePreviewFit.fit == fit) JarnEsdePreviewFit.fit = null }
    }
}

/** The reads for the saved Look, the library's systems and ES-DE's own picks, shared while those stay the same. */
@Composable
private fun rememberEsdeThemeReads(settings: EsdeSettings?): JarnEsdeThemeReads {
    val context = LocalContext.current
    val lookId = context.jarnLookStoreOrNull()?.lookId
    val systems = JarnLibrary.state.systems.items.map { EsdeSystemRef(name = it.id, fullName = it.title) }
    return remember(lookId, systems, settings) {
        JarnEsdeThemeReadsCache.get(Triple(lookId, systems, settings)) {
            esdeThemeReads(context, JarnLooks.fromId(lookId), systems, settings)
        }
    }
}
