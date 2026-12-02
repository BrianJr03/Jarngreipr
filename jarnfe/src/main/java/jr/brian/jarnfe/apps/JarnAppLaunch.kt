package jr.brian.jarnfe.apps

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import jr.brian.jarnfe.canvas.CanvasDisplayChoiceSheet
import jr.brian.jarnfe.canvas.findActivity

@Composable
internal fun rememberJarnAppsCommands(data: JarnAppsData): JarnAppsCommands {
    val host = LocalActivity.current
    return remember(data, host) { jarnAppsCommands(data, host) }
}

/** Null when the host has no apps data, as in previews and tests without it. */
@Composable
internal fun rememberJarnAppsCommandsOrNull(): JarnAppsCommands? {
    val context = LocalContext.current
    val host = LocalActivity.current
    return remember(context, host) { context.jarnAppsDataOrNull()?.let { jarnAppsCommands(it, host) } }
}

private fun jarnAppsCommands(data: JarnAppOptionsData, host: Activity?) = JarnAppsCommands(
    open = { packageName -> host?.let { data.launchApp(it, packageName) } },
    options = data,
)

/** What A on an app does, in the Apps drawer and in Search: [ask] for a screen when the app wants that, else open it. */
internal fun JarnAppsCommands.launchOrAsk(packageName: String, ask: (String) -> Unit) {
    if (options.appOptions(packageName).shouldAskDisplay()) ask(packageName) else open(packageName)
}

/** Which screen to open [packageName] on. [onClose] runs before the launch, and on cancel. */
@Composable
internal fun JarnAppDisplayAsk(packageName: String, commands: JarnAppsCommands, onClose: () -> Unit) {
    val activity = LocalContext.current.findActivity()
    CanvasDisplayChoiceSheet(
        onPick = { display ->
            onClose()
            activity?.let { commands.options.launchAppOn(it, packageName, display) }
        },
        onClose = onClose,
    )
}
