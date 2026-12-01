package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.frontend.library.setup.FolderRemoveResult
import jr.brian.frontend.library.setup.GameFolder
import jr.brian.frontend.library.setup.GameFolderStatus
import jr.brian.frontend.library.setup.LibrarySetup
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.library.JarnFolderPicker
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.systems.SystemConfirmDialog
import kotlinx.coroutines.launch

@Composable
internal fun GameFoldersSection(setup: LibrarySetup) {
    val folders by setup.folders.collectAsState()
    val focus = remember { FolderRemovalFocus() }
    var pendingRemoval by remember { mutableStateOf<GameFolder?>(null) }
    val scope = rememberCoroutineScope()
    SettingsGroup(R.string.jarnfe_folders_title) {
        AddGameFolderRow(Modifier.focusRequester(focus.addFolder))
        RefreshLibraryRow()
        val target = focus.targetIndex(folders)
        folders.forEachIndexed { index, folder ->
            key(folder.treeUri) {
                GameFolderRow(
                    folder = folder,
                    onRemove = {
                        pendingRemoval = folder
                        focus.openerUri = folder.treeUri
                    },
                    modifier = focus.rowModifier(folder, isRemovalTarget = index == target),
                )
            }
        }
    }
    FolderRemovalFocusEffect(folders, focus)
    DialogDismissFocusEffect(focus)
    pendingRemoval?.let { folder ->
        RemoveGameFolderDialog(
            folder = folder,
            onConfirm = {
                pendingRemoval = null
                focus.openerUri = null
                focus.removed = FolderRemoval(folder.treeUri, folders.indexOf(folder))
                scope.launch {
                    val result = setup.removeFolder(folder.treeUri)
                    if (result != FolderRemoveResult.Removed) focus.removed = null
                    showRemoveResult(result)
                }
            },
            onDismiss = {
                pendingRemoval = null
                focus.returning = true
            },
        )
    }
}

@Composable
private fun AddGameFolderRow(modifier: Modifier) {
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_setup_add_folder),
        onClick = { JarnFolderPicker.open?.invoke(null) },
        modifier = modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_folders_add_hint),
    )
}

@Composable
private fun RefreshLibraryRow() {
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_settings_refresh),
        onClick = ::refreshLibrary,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(R.string.jarnfe_settings_refresh_hint),
    )
}

private fun refreshLibrary() {
    JarnLibrary.retry()
    JarnNotices.show(R.string.jarnfe_settings_refresh_started)
}

/** A asks to remove the folder. One that lost access reconnects on A and removes on Context. */
@Composable
private fun GameFolderRow(folder: GameFolder, onRemove: () -> Unit, modifier: Modifier) {
    val needsReconnect = folder.status == GameFolderStatus.NeedsReconnect
    var focused by remember { mutableStateOf(false) }
    RemoveFolderContextBinding(enabled = focused && needsReconnect, onRemove = onRemove)
    JarnNavigateRow(
        label = folder.name,
        onClick = {
            if (needsReconnect) JarnFolderPicker.open?.invoke(folder.reconnectHint()) else onRemove()
        },
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused },
        supporting = gameFolderStatusText(folder),
    )
}

@Composable
private fun RemoveFolderContextBinding(enabled: Boolean, onRemove: () -> Unit) {
    JarnInputLayer(
        enabled = enabled,
        bindings = { on(JarnAction.Context, R.string.jarnfe_systems_remove, onPress = onRemove) },
    )
}

@Composable
private fun RemoveGameFolderDialog(folder: GameFolder, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SystemConfirmDialog(
        title = stringResource(R.string.jarnfe_systems_remove_folder_title),
        message = stringResource(R.string.jarnfe_folders_remove_message, folder.name),
        confirmLabel = stringResource(R.string.jarnfe_systems_remove),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

private fun showRemoveResult(result: FolderRemoveResult) {
    when (result) {
        FolderRemoveResult.Removed -> JarnNotices.show(R.string.jarnfe_folders_removed)
        FolderRemoveResult.ScanRunning -> JarnNotices.show(R.string.jarnfe_folders_remove_busy)
        FolderRemoveResult.NotFound -> JarnNotices.show(R.string.jarnfe_folders_remove_failed)
    }
}

private fun GameFolder.reconnectHint() = treeUri.takeIf { it.startsWith("content://") }?.toUri()

@Composable
private fun gameFolderStatusText(folder: GameFolder): String = when (folder.status) {
    GameFolderStatus.NeedsReconnect -> stringResource(R.string.jarnfe_folders_reconnect)
    GameFolderStatus.InsideAnother -> stringResource(R.string.jarnfe_folders_inside)
    GameFolderStatus.Connected -> pluralStringResource(
        R.plurals.jarnfe_folders_connected,
        folder.gameCount,
        folder.gameCount,
    )
}

private data class FolderRemoval(val treeUri: String, val index: Int)

/**
 * Where focus lands once a removed row leaves the list: the row now in its place, or Add.
 * A dismissed remove dialog hands focus back to the row that opened it.
 */
private class FolderRemovalFocus {
    val addFolder = FocusRequester()
    val nextRow = FocusRequester()
    val opener = FocusRequester()
    var removed by mutableStateOf<FolderRemoval?>(null)
    var openerUri by mutableStateOf<String?>(null)
    var returning by mutableStateOf(false)

    fun rowModifier(folder: GameFolder, isRemovalTarget: Boolean): Modifier = when {
        isRemovalTarget -> Modifier.focusRequester(nextRow)
        folder.treeUri == openerUri -> Modifier.focusRequester(opener)
        else -> Modifier
    }

    fun isDone(folders: List<GameFolder>): Boolean {
        val removal = removed ?: return false
        return folders.none { it.treeUri == removal.treeUri }
    }

    fun targetIndex(folders: List<GameFolder>): Int? {
        val removal = removed ?: return null
        return removal.index.coerceAtMost(folders.lastIndex).takeIf { it >= 0 }
    }
}

@Composable
private fun FolderRemovalFocusEffect(folders: List<GameFolder>, focus: FolderRemovalFocus) {
    LaunchedEffect(folders, focus.removed) {
        if (!focus.isDone(folders)) return@LaunchedEffect
        withFrameNanos { }
        val requester = if (focus.targetIndex(folders) == null) focus.addFolder else focus.nextRow
        runCatching { requester.requestFocus() }
        focus.removed = null
    }
}

@Composable
private fun DialogDismissFocusEffect(focus: FolderRemovalFocus) {
    LaunchedEffect(focus.returning) {
        if (!focus.returning) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focus.opener.requestFocus() }
        focus.returning = false
        focus.openerUri = null
    }
}
