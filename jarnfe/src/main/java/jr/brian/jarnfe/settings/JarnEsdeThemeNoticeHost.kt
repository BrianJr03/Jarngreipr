package jr.brian.jarnfe.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnNoticeDialog
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnInputLayer
import jr.brian.jarnfe.input.JarnLayerMode
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.input.LocalJarnScreen

/**
 * The Import from ES-DE entry whose first-time notice the screen root shows. The rows register
 * it while they're on screen, so the notice dims the whole screen rather than only the list.
 */
internal object JarnEsdeThemeNotice {
    var owner by mutableStateOf<Owner?>(null)
        private set

    class Owner(val screen: JarnScreen, val entry: EsdeImportEntryState, val returnFocus: FocusRequester)

    fun register(owner: Owner): () -> Unit {
        this.owner = owner
        return { if (this.owner === owner) this.owner = null }
    }
}

/** Hands [entry]'s notice to this screen's root for as long as the rows are composed. */
@Composable
internal fun RegisterEsdeThemeNotice(entry: EsdeImportEntryState, returnFocus: FocusRequester) {
    val screen = LocalJarnScreen.current
    DisposableEffect(entry, screen, returnFocus) {
        val unregister = JarnEsdeThemeNotice.register(JarnEsdeThemeNotice.Owner(screen, entry, returnFocus))
        onDispose { unregister() }
    }
}

/**
 * The ES-DE theme notice on [screen], centered over a dimmed screen. Got it or B both count as
 * seen; the modal input layer keeps B from closing Settings underneath. The list opens only once
 * the notice has left, so focus moves from Import from ES-DE to the list's first row.
 */
@Composable
internal fun JarnEsdeThemeNoticeHost(screen: JarnScreen) {
    val owner = JarnEsdeThemeNotice.owner?.takeIf { it.screen == screen } ?: return
    val entry = owner.entry
    JarnInputLayer(
        mode = JarnLayerMode.Modal,
        enabled = entry.noticeOpen,
        bindings = {
            hint(JarnAction.Confirm, R.string.jarnfe_hint_confirm)
            on(JarnAction.Back, R.string.jarnfe_hint_back, onPress = entry::dismissNotice)
        },
    ) {
        JarnNoticeDialog(
            visible = entry.noticeOpen,
            title = stringResource(R.string.jarnfe_esde_theme_notice_title),
            message = stringResource(R.string.jarnfe_esde_theme_notice_message),
            buttonLabel = stringResource(R.string.jarnfe_esde_theme_notice_ok),
            onDismiss = entry::dismissNotice,
            restoreFocusTo = owner.returnFocus,
            onClosed = entry::noticeClosed,
        )
    }
}
