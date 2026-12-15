package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.JarnAppDisplayAsk
import jr.brian.jarnfe.apps.JarnAppOptionsExtra
import jr.brian.jarnfe.apps.JarnAppOptionsFlow
import jr.brian.jarnfe.apps.JarnAppOptionsTarget
import jr.brian.jarnfe.apps.JarnAppsCommands
import jr.brian.jarnfe.apps.launchOrAsk
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.input.JarnBindingsBuilder
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.StageRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Select on an app in a collection: a tap opens its options, a hold hides the UI, as on a game. */
internal fun JarnBindingsBuilder.collectionAppBinding(state: JarnSessionState, library: JarnLibraryStore) {
    if (state.stageRoute != StageRoute.Collection || library.collectionAppSheet != null) return
    val selection = library.state.selection(state.stageRoute, state.librarySection) as? LibrarySelection.App ?: return
    optionsOrHideUi(R.string.jarnfe_hint_context) { library.collectionAppSheet = selection.app.packageName }
}

/** A on an app tile opens it like the Apps tab, or asks which screen first when the app wants that. */
@Stable
internal class CollectionAppLauncher(private val commands: JarnAppsCommands?) {
    var asking by mutableStateOf<String?>(null)
        private set

    fun open(packageName: String) {
        commands?.launchOrAsk(packageName) { asking = it }
    }

    fun closeAsk() {
        asking = null
    }
}

/** What the app's sheet does. Every way out puts focus back on a tile. */
internal class CollectionAppActions(
    private val library: JarnLibraryStore,
    private val scope: CoroutineScope,
) {
    fun close() {
        library.collectionAppSheet = null
        library.requestStageRefocus()
    }

    /** Focus goes to the next tile, or the one before when the app was last. */
    fun remove(collectionId: Long, packageName: String) {
        library.update { focusAfterRemovingFromCollection(jarnCollectionAppKey(packageName)) }
        close()
        scope.launch { library.source.collections.removeAppFromCollection(collectionId, packageName) }
    }

    /** Back to Hidden items, still hidden everywhere else. Focus goes to the neighbour, as on Remove. */
    fun stopShowing(collectionId: Long, packageName: String) {
        library.update { focusAfterRemovingFromCollection(jarnCollectionAppKey(packageName)) }
        close()
        scope.launch {
            library.source.collections.setShownWhenHidden(collectionId, JarnCollectionMember.App(packageName), shown = false)
        }
    }
}

private fun JarnLibraryState.openCollectionApp(packageName: String): JarnDockApp? =
    openCollectionItems.items.firstNotNullOfOrNull { item ->
        (item as? JarnCollectionItem.App)?.app?.takeIf { it.packageName == packageName }
    }

/** The screen question for an app that asks, and the options sheet Select opens on an app tile. */
@Composable
internal fun LibraryCollectionAppHost(
    library: JarnLibraryStore,
    launcher: CollectionAppLauncher,
    commands: JarnAppsCommands?,
) {
    if (commands == null) return
    launcher.asking?.let { packageName ->
        JarnAppDisplayAsk(packageName, commands) {
            launcher.closeAsk()
            library.requestStageRefocus()
        }
    }
    CollectionAppOptions(library, commands)
}

@Composable
private fun CollectionAppOptions(library: JarnLibraryStore, commands: JarnAppsCommands) {
    val scope = rememberCoroutineScope()
    val actions = remember(library, scope) { CollectionAppActions(library, scope) }
    DisposableEffect(library) { onDispose { library.collectionAppSheet = null } }
    val packageName = library.collectionAppSheet ?: return
    val collectionId = library.state.openCollectionId
    val lastShown = remember(packageName) { arrayOfNulls<JarnDockApp>(1) }
    val app = library.state.openCollectionApp(packageName)?.also { lastShown[0] = it } ?: lastShown[0]
    if (collectionId == null || app == null) {
        LaunchedEffect(packageName) { actions.close() }
        return
    }
    val shownHere = jarnCollectionAppKey(app.packageName) in rememberShownWhenHidden(library.source.collections, collectionId)
    JarnAppOptionsFlow(
        data = commands.options,
        target = JarnAppOptionsTarget(app.packageName, app.label, app.iconPath != null),
        extras = listOfNotNull(
            JarnAppOptionsExtra(R.string.jarnfe_collection_remove_item) { actions.remove(collectionId, app.packageName) },
            JarnAppOptionsExtra(R.string.jarnfe_collection_stop_showing_here) {
                actions.stopShowing(collectionId, app.packageName)
            }.takeIf { shownHere },
        ),
        onClose = actions::close,
        onLeave = actions::close,
        onListChange = actions::close,
    )
}
