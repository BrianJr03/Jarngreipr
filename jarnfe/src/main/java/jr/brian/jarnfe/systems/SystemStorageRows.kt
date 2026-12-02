package jr.brian.jarnfe.systems

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.jarnfe.R
import jr.brian.jarnfe.shell.JarnNotices
import kotlinx.coroutines.launch

/** A picked folder becomes the only one the system's games come from, after a confirm. */
@Composable
internal fun StorageRows(system: JarnManagedSystem, manager: JarnSystemManager, first: Modifier) {
    val scope = rememberCoroutineScope()
    var status by remember(system.id) { mutableStateOf<FolderStatus>(FolderStatus.Idle) }
    var picked by remember(system.id) { mutableStateOf<Uri?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) picked = uri
    }
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_systems_folder),
        supporting = folderSupportingText(system, status),
        onClick = {
            runCatching { picker.launch(null) }
                .onFailure { JarnNotices.show(R.string.jarnfe_launch_folder_unavailable) }
        },
        modifier = first,
        enabled = !system.folderIsAdded,
        focusableWhenDisabled = true,
    )
    if (system.folderPath != null && !system.folderIsAdded) {
        JarnNavigateRow(
            label = stringResource(R.string.jarnfe_systems_clear_folder),
            onClick = { confirmClear = true },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    picked?.let { uri ->
        OnlyFolderDialog(
            system = system,
            uri = uri,
            onConfirm = {
                picked = null
                status = FolderStatus.Checking
                scope.launch { status = saveSystemFolder(manager, system.id, uri) }
            },
            onDismiss = { picked = null },
        )
    }
    if (confirmClear) {
        ClearFolderDialog(
            system = system,
            onConfirm = {
                manager.clearFolder(system.id)
                status = FolderStatus.Idle
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun OnlyFolderDialog(system: JarnManagedSystem, uri: Uri, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SystemConfirmDialog(
        title = stringResource(R.string.jarnfe_systems_only_folder_title),
        message = stringResource(R.string.jarnfe_systems_only_folder_message, system.title, pickedFolderName(uri)),
        confirmLabel = stringResource(R.string.jarnfe_systems_only_folder_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun ClearFolderDialog(system: JarnManagedSystem, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val message = if (system.folderIsOnly) {
        R.string.jarnfe_systems_clear_only_folder_message
    } else {
        R.string.jarnfe_systems_clear_folder_message
    }
    SystemConfirmDialog(
        title = stringResource(R.string.jarnfe_systems_clear_folder),
        message = stringResource(message),
        confirmLabel = stringResource(R.string.jarnfe_systems_clear),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/** The picked folder's own name, or its whole id for a storage root. */
private fun pickedFolderName(uri: Uri): String {
    val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        ?: return uri.toString()
    return documentId.substringAfter(':').trimEnd('/').substringAfterLast('/').ifBlank { documentId }
}

private sealed interface FolderStatus {
    data object Idle : FolderStatus
    data object Checking : FolderStatus
    data object Failed : FolderStatus
    data object HoldsOtherSystems : FolderStatus
    data class Checked(val result: JarnFolderCheck) : FolderStatus
}

private suspend fun saveSystemFolder(
    manager: JarnSystemManager,
    systemId: String,
    uri: Uri,
): FolderStatus = when (manager.setFolder(systemId, uri)) {
    JarnFolderSave.Saved -> FolderStatus.Checked(manager.checkFolder(systemId, uri))
    JarnFolderSave.HoldsOtherSystems -> FolderStatus.HoldsOtherSystems
    JarnFolderSave.Failed -> FolderStatus.Failed
}

@Composable
private fun folderSupportingText(system: JarnManagedSystem, status: FolderStatus): String {
    val path = system.folderPath ?: stringResource(R.string.jarnfe_systems_folder_none)
    val only = stringResource(R.string.jarnfe_systems_folder_only).takeIf { system.folderIsOnly }
    val detail = when (status) {
        FolderStatus.Idle -> if (system.folderIsAdded) stringResource(R.string.jarnfe_systems_folder_added) else null
        FolderStatus.Checking -> stringResource(R.string.jarnfe_systems_folder_checking)
        FolderStatus.Failed -> stringResource(R.string.jarnfe_systems_folder_failed)
        FolderStatus.HoldsOtherSystems -> stringResource(R.string.jarnfe_systems_folder_other_systems)
        is FolderStatus.Checked -> folderCheckText(status.result)
    }
    return listOfNotNull(path, only, detail).joinToString("\n")
}

@Composable
internal fun folderCheckText(result: JarnFolderCheck): String = when (result) {
    is JarnFolderCheck.Found ->
        pluralStringResource(R.plurals.jarnfe_systems_folder_found, result.gameCount, result.gameCount)
    JarnFolderCheck.NoGames -> stringResource(R.string.jarnfe_systems_folder_no_games)
    JarnFolderCheck.AccessLost -> stringResource(R.string.jarnfe_systems_folder_access_lost)
}
