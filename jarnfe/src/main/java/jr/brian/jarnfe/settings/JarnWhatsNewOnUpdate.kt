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
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.session.JarnSession
import jr.brian.jarnfe.session.JarnSessionStore

/**
 * Opens the What's new reader once after an update, through the same jump as Back shortcuts, so
 * it lands where Settings lives and closing it returns the player to where they were.
 */
internal class JarnWhatsNewLaunch(private val session: JarnSessionStore) {
    /** Holds other launch prompts back until the reader closes. */
    var isOpen by mutableStateOf(false)
        private set

    private var checked = false
    private var settings: JarnLauncherSettings? = null

    fun openIfDue(settings: JarnLauncherSettings) {
        if (checked) return
        checked = true
        if (!settings.whatsNewDue()) return
        this.settings = settings
        isOpen = true
        JarnSettingsJump.open(JarnSettingsPanel.WhatsNew, session)
    }

    /** Takes input to the screen showing the reader, since Settings can open while the other screen is active. */
    fun onReaderShown(screen: JarnScreen) {
        if (isOpen) session.update { activate(screen) }
    }

    /** B in the reader, or Settings closing around it, both count as read. */
    fun onReaderGone() {
        if (!isOpen) return
        isOpen = false
        settings?.markWhatsNewSeen()
        settings = null
    }
}

internal val JarnWhatsNewOnUpdate = JarnWhatsNewLaunch(JarnSession)

/**
 * Checks once per launch, after the first-run guide is done, while nothing covers the shell, and
 * once a second screen's window is up, so the reader opens where Settings will stay.
 */
@Composable
internal fun JarnWhatsNewOnUpdateHost(shellCovered: Boolean) {
    val context = LocalContext.current
    val settings = remember(context) { context.jarnLauncherSettingsOrNull() } ?: return
    val store = remember(context) { context.jarnLookStoreOrNull() } ?: return
    val tourDone by store.firstRunDoneState.collectAsState()
    val state = JarnSession.state
    val screensSettled = state.settingsOnDeck == state.deckDisplayAvailable
    LaunchedEffect(tourDone, shellCovered, screensSettled) {
        if (tourDone && !shellCovered && screensSettled) JarnWhatsNewOnUpdate.openIfDue(settings)
    }
}
