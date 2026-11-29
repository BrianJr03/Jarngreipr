package jr.brian.jarnfe.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jr.brian.jarnfe.session.JarnSessionStore
import jr.brian.jarnfe.session.SettingsSection

/**
 * Opens Settings straight on one of its panels, for shortcuts from outside Settings. Closing a
 * panel opened this way leaves Settings too, so Back lands where the player started.
 */
internal object JarnSettingsJump {
    var pending by mutableStateOf<JarnSettingsPanel?>(null)
        private set

    fun open(panel: JarnSettingsPanel, session: JarnSessionStore) {
        pending = panel
        session.update { openSettings().copy(settingsSection = SettingsSection.General) }
    }

    fun take(): JarnSettingsPanel? = pending.also { pending = null }
}

@Composable
internal fun ConsumeSettingsJump(onJump: (JarnSettingsPanel) -> Unit) {
    val pending = JarnSettingsJump.pending
    LaunchedEffect(pending) { JarnSettingsJump.take()?.let(onJump) }
}
