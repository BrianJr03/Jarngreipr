package jr.brian.jarnfe.shell

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.jarnAppsDataOrNull
import jr.brian.jarnfe.apps.shouldAskDisplay
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.search.openJarnSearch
import jr.brian.jarnfe.session.JarnSession
import jr.brian.jarnfe.settings.JarnSettingsJump
import jr.brian.jarnfe.settings.JarnSettingsPanel
import jr.brian.jarnfe.tools.JarnBackShortcuts
import jr.brian.jarnfe.tools.JarnRootBack
import jr.brian.jarnfe.tools.JarnShortcutTarget
import jr.brian.jarnfe.tools.jarnRootBack

/**
 * Runs the back button shortcut Classic shares when Back has nothing left to close. The picker is
 * offered once per launch, so a player who sets nothing is never nagged.
 */
internal object JarnBackShortcutRunner {
    /** Kept fresh by [JarnBackShortcutHost] so a press can decide on key-down. */
    var shortcuts = JarnBackShortcuts()

    private var pickerOffered = false

    var choosing by mutableStateOf<JarnRootBack.Choose?>(null)
        private set

    var askingDisplayFor by mutableStateOf<String?>(null)
        private set

    fun next(): JarnRootBack = jarnRootBack(shortcuts, JarnHomeEntry.isHoldingBesideGame, pickerOffered)

    fun acts(): Boolean = next() != JarnRootBack.Nothing

    fun onBackAtRoot(host: Activity) {
        when (val action = next()) {
            JarnRootBack.Nothing -> Unit
            JarnRootBack.YieldToGame -> JarnHomeEntry.yieldToGame()
            is JarnRootBack.Run -> open(host, action.target)
            is JarnRootBack.Choose -> choosing = action
        }
    }

    fun closeChooser() {
        choosing = null
    }

    fun closeDisplayAsk() {
        askingDisplayFor = null
    }

    fun open(host: Activity, target: JarnShortcutTarget) {
        when (target) {
            JarnShortcutTarget.Picker -> {
                pickerOffered = true
                JarnSettingsJump.open(JarnSettingsPanel.BackShortcuts, JarnSession)
            }
            JarnShortcutTarget.Settings -> JarnSession.update { openSettings() }
            JarnShortcutTarget.Search -> openJarnSearch(JarnSession, JarnLibrary)
            JarnShortcutTarget.RecentApps -> JarnSettingsJump.open(JarnSettingsPanel.RecentApps, JarnSession)
            JarnShortcutTarget.Monitor -> JarnSettingsJump.open(JarnSettingsPanel.Monitor, JarnSession)
            JarnShortcutTarget.Volume -> JarnSettingsJump.open(JarnSettingsPanel.Volume, JarnSession)
            is JarnShortcutTarget.App -> launchApp(host, target.packageName)
            JarnShortcutTarget.ClassicOnly -> JarnNotices.show(R.string.jarnfe_back_shortcut_classic_only)
        }
    }

    private fun launchApp(host: Activity, packageName: String) {
        val apps = host.jarnAppsDataOrNull() ?: return
        if (apps.appOptions(packageName).shouldAskDisplay()) {
            askingDisplayFor = packageName
        } else {
            apps.launchApp(host, packageName)
        }
    }
}
