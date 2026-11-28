package jr.brian.jarnfe.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColors
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.core.ui.components.JarnNoticeDialog
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.core.ui.theme.JarnColors
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.frontend.look.JarnLookStore
import jr.brian.core.ui.theme.JarnLook
import jr.brian.frontend.library.setup.EsdeSettings
import jr.brian.frontend.look.esde.EsdeSystemRef
import jr.brian.frontend.look.esde.EsdeTranslateOptions
import jr.brian.frontend.look.esde.selectionFor
import jr.brian.frontend.look.themes.EsdeThemeScan
import jr.brian.frontend.look.themes.EsdeThemeUpdate
import jr.brian.frontend.look.themes.ThemeImportResult
import jr.brian.frontend.look.themes.readEsdeThemeStamp
import jr.brian.jarnfe.themes.JarnEsdeThemeReads
import java.io.File
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.library.LIBRARY_HEADER_BAND
import jr.brian.jarnfe.look.jarnLookStoreOrNull
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.themekit.rememberThemeFilePicker
import jr.brian.jarnfe.themekit.themeImportMessage
import jr.brian.jarnfe.themes.EsdeImportStep
import jr.brian.jarnfe.themes.JarnEsdeThemeImportFlow
import jr.brian.jarnfe.themes.JarnEsdeThemeUpdatePending
import jr.brian.jarnfe.themes.JarnImportedThemes
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import jr.brian.jarnfe.themes.JarnThemeChoice
import jr.brian.jarnfe.themes.applyThemeChoice
import jr.brian.jarnfe.themes.jarnEsdeThemeImport
import jr.brian.jarnfe.themes.jarnThemeImportOrNull
import jr.brian.jarnfe.themes.jarnThemesRoot
import kotlinx.coroutines.launch

/** Which import the panel runs: the theme list, or a re-import of an updated theme. */
internal sealed interface EsdeImportMode {
    data object Browse : EsdeImportMode
    data class Reimport(val update: EsdeThemeUpdate) : EsdeImportMode
}

/**
 * The Layout section's import entries: an update offer for the active ES-DE theme, Import from
 * ES-DE (opens in place), the theme copy script and Load a theme file. Coming back from the
 * script reopens Import from ES-DE. The first browse shows the ES-DE theme notice first.
 */
@Composable
internal fun JarnThemeImportRows(store: JarnLookStore, saved: JarnThemeChoice, onOpenCopyScript: () -> Unit) {
    val entry = remember(store) {
        EsdeImportEntryState(
            noticeSeen = { store.esdeThemeNoticeShown },
            markNoticeSeen = store::markEsdeThemeNoticeShown,
            returningFromScript = JarnThemeCopyScriptView.consumeReturnToImport(),
        )
    }
    val mode = entry.mode
    val entryFocus = remember { FocusRequester() }
    RestoreOfferRows { entry.mode = EsdeImportMode.Reimport(it) }
    PendingUpdateRows(saved) { entry.mode = EsdeImportMode.Reimport(it) }
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_esde_import_entry),
        onClick = entry::toggle,
        modifier = Modifier.fillMaxWidth().focusRequester(entryFocus),
        supporting = stringResource(R.string.jarnfe_esde_import_entry_hint),
    )
    EsdeThemeNotice(entry, entryFocus)
    mode?.let { current ->
        val close = {
            runCatching { entryFocus.requestFocus() }
            entry.mode = null
        }
        EsdeImportPanel(
            mode = current,
            onUse = { id -> useImported(store, saved, id); close() },
            onClose = close,
            onOpenCopyScript = onOpenCopyScript,
        )
    }
    JarnCopyScriptRow(onOpenCopyScript)
    ThemeFileRow()
}

/**
 * Gets Got it or B, which both count as seen. The list opens only once the notice has left, so
 * focus moves from Import from ES-DE to the list's first row.
 */
@Composable
private fun EsdeThemeNotice(entry: EsdeImportEntryState, entryFocus: FocusRequester) {
    JarnNoticeDialog(
        visible = entry.noticeOpen,
        title = stringResource(R.string.jarnfe_esde_theme_notice_title),
        message = stringResource(R.string.jarnfe_esde_theme_notice_message),
        buttonLabel = stringResource(R.string.jarnfe_esde_theme_notice_ok),
        onDismiss = entry::dismissNotice,
        restoreFocusTo = entryFocus,
        onClosed = entry::noticeClosed,
    )
}

@Composable
private fun RestoreOfferRows(onReimport: (EsdeThemeUpdate) -> Unit) {
    val offer = JarnEsdeThemeUpdatePending.restore ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    JarnValueRow(
        label = stringResource(R.string.jarnfe_esde_theme_restore),
        value = stringResource(R.string.jarnfe_esde_theme_reimport),
        onClick = { onReimport(offer) },
        modifier = Modifier.fillMaxWidth(),
    )
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_esde_import_not_now),
        onClick = {
            JarnEsdeThemeUpdatePending.restore = null
            scope.launch { context.jarnThemeImportOrNull()?.jarnEsdeThemeUpdates?.dropRestoreOffer() }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PendingUpdateRows(saved: JarnThemeChoice, onReimport: (EsdeThemeUpdate) -> Unit) {
    val update = JarnEsdeThemeUpdatePending.update?.takeIf { it.themeId == saved.layout.id } ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    JarnValueRow(
        label = stringResource(R.string.jarnfe_esde_theme_updated),
        value = stringResource(R.string.jarnfe_esde_theme_reimport),
        onClick = { onReimport(update) },
        modifier = Modifier.fillMaxWidth(),
    )
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_esde_import_not_now),
        onClick = {
            JarnEsdeThemeUpdatePending.update = null
            scope.launch { context.jarnThemeImportOrNull()?.jarnEsdeThemeUpdates?.dismiss(update) }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun EsdeImportPanel(
    mode: EsdeImportMode,
    onUse: (String) -> Unit,
    onClose: () -> Unit,
    onOpenCopyScript: () -> Unit,
) {
    val context = LocalContext.current
    val flow = remember(mode) { esdeImportFlow(context) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(flow) {
        when (mode) {
            EsdeImportMode.Browse -> flow.start()
            is EsdeImportMode.Reimport -> flow.reimport(mode.update)
        }
    }
    val step = flow.step
    LaunchedEffect(step) {
        if (step is EsdeImportStep.Done) JarnImportedThemes.refresh(context.jarnThemesRoot())
    }
    JarnEsdeImportSteps(
        step = step,
        onPick = { theme, settings -> scope.launch { flow.import(theme, settings) } },
        onRescan = { scope.launch { flow.start() } },
        onAllowAccess = { openAllFilesAccess(context) },
        onUse = { id ->
            if (JarnEsdeThemeUpdatePending.update?.themeId == id) JarnEsdeThemeUpdatePending.update = null
            if (mode is EsdeImportMode.Reimport && mode.update == JarnEsdeThemeUpdatePending.restore) {
                JarnEsdeThemeUpdatePending.restore = null
                scope.launch { context.jarnThemeImportOrNull()?.jarnEsdeThemeUpdates?.dropRestoreOffer() }
            }
            onUse(id)
        },
        onClose = onClose,
        onOpenCopyScript = onOpenCopyScript,
        modifier = Modifier.fillMaxWidth().focusGroup(),
    )
}

@Composable
internal fun JarnCopyScriptRow(onOpen: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_esde_script_entry),
        onClick = onOpen,
        modifier = modifier,
        supporting = stringResource(R.string.jarnfe_esde_script_entry_hint),
    )
}

@Composable
private fun ThemeFileRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberThemeFilePicker { uri ->
        val importer = context.jarnThemeImportOrNull()?.jarnThemeFileImporter ?: return@rememberThemeFilePicker
        scope.launch {
            val result = importer.import(uri)
            if (result is ThemeImportResult.Installed) JarnImportedThemes.refresh(context.jarnThemesRoot())
            JarnNotices.show(themeImportMessage(result) ?: R.string.jarnfe_theme_file_added)
        }
    }
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_theme_file_entry),
        onClick = pick,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_theme_file_entry_hint),
    )
}

/** Each import reads with the saved Look as the colors' floor, and the player's systems from the library. */
private fun esdeImportFlow(context: Context): JarnEsdeThemeImportFlow {
    val locator = context.jarnThemeImportOrNull()?.jarnEsdeThemeLocator
    return JarnEsdeThemeImportFlow(
        scan = { locator?.scan() ?: EsdeThemeScan.NotFound(null) },
        runImport = { source, selection ->
            val look = JarnLooks.fromId(context.jarnLookStoreOrNull()?.lookId)
            val systems = JarnLibrary.state.systems.items.map { EsdeSystemRef(name = it.id, fullName = it.title) }
            context.jarnEsdeThemeImport(look).run(source, systems, selection, esdeTranslateOptions(look, source))
        },
    )
}

/** In-memory reads for the theme list, with the same Look, systems and picks an import of each would use. */
internal fun esdeThemeReads(context: Context, look: JarnLook, systems: List<EsdeSystemRef>, settings: EsdeSettings?): JarnEsdeThemeReads {
    val importer = context.jarnEsdeThemeImport(look)
    return JarnEsdeThemeReads(
        stampOf = ::readEsdeThemeStamp,
        read = { theme -> importer.translate(theme.folder, systems, settings.selectionFor(theme), esdeTranslateOptions(look, theme.folder)) },
        preview = importer::preview,
    )
}

private fun esdeTranslateOptions(look: JarnLook, source: File) =
    EsdeTranslateOptions(look.colors.toThemeColors(), source.name, LIBRARY_HEADER_BAND)

private fun useImported(store: JarnLookStore, saved: JarnThemeChoice, id: String) {
    val entry = JarnImportedThemes.entries.firstOrNull { it.id == id } ?: return
    store.applyThemeChoice(saved.copy(layout = entry))
}

private fun openAllFilesAccess(context: Context) {
    val host = context as? Activity ?: return
    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, "package:${host.packageName}".toUri())
    runCatching { host.startActivity(intent) }
}

internal fun JarnColors.toThemeColors() = ThemeColors(
    bg = bg.theme(), surface = surface.theme(), raised = raised.theme(), textHigh = textHigh.theme(),
    textMid = textMid.theme(), textLow = textLow.theme(), accent = accent.theme(), danger = danger.theme(),
    success = success.theme(), line = line.theme(),
)

private fun Color.theme() = ThemeColor(toArgb())
