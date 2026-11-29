package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnDialog
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.R
import jr.brian.jarnfe.shell.JarnNotices
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.deleteLayout
import jr.brian.jarnfe.themes.jarnUserThemeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** A focus target per layout card, by id, so focus can land on a card after the list changes. */
@Stable
internal class JarnThemeCardFocus {
    private val requesters = mutableMapOf<String, FocusRequester>()

    fun requester(key: String): FocusRequester = requesters.getOrPut(key) { FocusRequester() }
}

/**
 * The delete confirmation. Keep it hands focus back to the card; a delete hands it to the card
 * beside it. A second A press while the delete runs does nothing.
 */
@Stable
internal class JarnThemeDeleteState(
    private val scope: CoroutineScope,
    private val delete: suspend (JarnThemeEntry) -> Boolean,
) {
    var asking by mutableStateOf<JarnThemeEntry?>(null)
        private set

    var returnFocusKey by mutableStateOf<String?>(null)
        private set

    private var neighbor: String? = null
    private var running = false

    fun ask(entry: JarnThemeEntry, neighborKey: String?) {
        neighbor = neighborKey
        returnFocusKey = entry.id
        asking = entry
    }

    fun cancel() {
        if (!running) asking = null
    }

    fun confirm() {
        val entry = asking ?: return
        if (running) return
        running = true
        scope.launch {
            try {
                if (delete(entry)) returnFocusKey = neighbor else JarnNotices.show(R.string.jarnfe_theme_delete_failed)
            } finally {
                running = false
                asking = null
            }
        }
    }
}

@Composable
internal fun rememberJarnThemeDeleteState(lookStore: JarnLookStore): JarnThemeDeleteState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, lookStore, scope) {
        val themes = context.jarnUserThemeStore()
        JarnThemeDeleteState(scope) { entry -> themes.deleteLayout(entry, lookStore) }
    }
}

@Composable
internal fun JarnThemeDeleteRow(onClick: () -> Unit) {
    JarnNavigateRow(
        label = stringResource(R.string.jarnfe_theme_delete),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Opens on Keep it, so a quick double A press never deletes. B keeps the layout too. */
@Composable
internal fun JarnThemeDeleteDialog(state: JarnThemeDeleteState, focus: JarnThemeCardFocus) {
    val asking = state.asking
    var lastName by remember { mutableStateOf("") }
    if (asking != null) lastName = asking.displayName()
    JarnDialog(
        visible = asking != null,
        title = stringResource(R.string.jarnfe_theme_delete_title, lastName),
        message = stringResource(R.string.jarnfe_theme_delete_message),
        confirmLabel = stringResource(R.string.jarnfe_theme_delete),
        dismissLabel = stringResource(R.string.jarnfe_theme_delete_keep),
        onConfirm = state::confirm,
        onDismiss = state::cancel,
        destructive = true,
        restoreFocusTo = state.returnFocusKey?.let(focus::requester),
    )
}
