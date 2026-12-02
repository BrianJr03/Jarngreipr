package jr.brian.jarnfe.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import jr.brian.jarnfe.look.jarnLookStoreOrNull
import jr.brian.jarnfe.session.JarnSession

/**
 * Opens the What's new reader once after an update, through the same jump as Back shortcuts, so
 * it lands where Settings lives and closing it returns the player to where they were.
 */
internal object JarnWhatsNewOnUpdate {
    /** Holds other launch prompts back until the reader closes. */
    var isOpen by mutableStateOf(false)
        private set

    private var checked = false

    fun openIfDue(settings: JarnLauncherSettings) {
        if (checked) return
        checked = true
        if (!settings.whatsNewDue()) return
        isOpen = true
        JarnSettingsJump.open(JarnSettingsPanel.WhatsNew, JarnSession)
    }

    fun onReaderGone() {
        isOpen = false
    }
}

/** Checks once per launch, after the first-run guide is done and while nothing covers the shell. */
@Composable
internal fun JarnWhatsNewOnUpdateHost(shellCovered: Boolean) {
    val context = LocalContext.current
    val settings = remember(context) { context.jarnLauncherSettingsOrNull() } ?: return
    val store = remember(context) { context.jarnLookStoreOrNull() } ?: return
    val tourDone by store.firstRunDoneState.collectAsState()
    LaunchedEffect(tourDone, shellCovered) {
        if (tourDone && !shellCovered) JarnWhatsNewOnUpdate.openIfDue(settings)
    }
}
