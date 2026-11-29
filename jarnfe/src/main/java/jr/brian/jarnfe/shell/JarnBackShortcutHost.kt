package jr.brian.jarnfe.shell

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.JarnAppDisplayAsk
import jr.brian.jarnfe.apps.JarnAppsData
import jr.brian.jarnfe.apps.jarnAppsDataOrNull
import jr.brian.jarnfe.apps.rememberJarnAppsCommands
import jr.brian.jarnfe.canvas.CanvasModalSheet
import jr.brian.jarnfe.tools.JarnBackChoice
import jr.brian.jarnfe.tools.JarnBackShortcut
import jr.brian.jarnfe.tools.JarnRootBack
import jr.brian.jarnfe.tools.jarnInputToolsOrNull
import kotlinx.coroutines.flow.emptyFlow

/** Lives on Stage, where Back at the root is pressed, and shows what a shortcut asks for. */
@Composable
internal fun JarnBackShortcutHost() {
    val context = LocalContext.current
    val tools = remember(context) { context.jarnInputToolsOrNull() } ?: return
    LaunchedEffect(tools) { tools.backShortcuts.collect { JarnBackShortcutRunner.shortcuts = it } }
    val apps = remember(context) { context.jarnAppsDataOrNull() }
    JarnBackShortcutRunner.choosing?.let { choosing ->
        BackShortcutChooser(choosing, apps, onClose = JarnBackShortcutRunner::closeChooser)
    }
    val asking = JarnBackShortcutRunner.askingDisplayFor
    if (asking != null && apps != null) {
        JarnAppDisplayAsk(asking, rememberJarnAppsCommands(apps), onClose = JarnBackShortcutRunner::closeDisplayAsk)
    }
}

@Composable
private fun BackShortcutChooser(choosing: JarnRootBack.Choose, apps: JarnAppsData?, onClose: () -> Unit) {
    val host = LocalActivity.current
    val first = remember { FocusRequester() }
    val labels = rememberAppLabels(apps)
    val pick: (JarnBackChoice) -> Unit = { choice ->
        onClose()
        host?.let { JarnBackShortcutRunner.open(it, choice.target) }
    }
    CanvasModalSheet(stringResource(R.string.jarnfe_back_shortcut_choose), first, onClose) {
        BackChoiceRow(choosing.first, labels, pick, Modifier.focusRequester(first))
        BackChoiceRow(choosing.second, labels, pick)
    }
}

@Composable
private fun BackChoiceRow(
    choice: JarnBackChoice,
    appLabels: Map<String, String>,
    onPick: (JarnBackChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val appLabel = choice.appPackage?.let(appLabels::get)
    val label = if (choice.shortcut == JarnBackShortcut.APP && appLabel != null) {
        appLabel
    } else {
        stringResource(choice.shortcut.labelRes)
    }
    JarnNavigateRow(label = label, onClick = { onPick(choice) }, modifier = modifier.fillMaxWidth())
}

@Composable
private fun rememberAppLabels(apps: JarnAppsData?): Map<String, String> {
    val flow = remember(apps) { apps?.snapshot ?: emptyFlow() }
    val snapshot by flow.collectAsState(initial = null)
    return remember(snapshot) { snapshot?.apps?.associate { it.packageName to it.label }.orEmpty() }
}
