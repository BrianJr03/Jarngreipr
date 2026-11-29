package jr.brian.jarnfe.themes

import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnLookStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only layouts stored on this device can go; built-ins and templates ship in code. */
internal val JarnThemeEntry.deletable: Boolean
    get() = kind == JarnThemeKind.Imported || kind == JarnThemeKind.User

/** The card focus moves to once [removed] is gone: the next one, else the one before. */
internal fun neighborAfterDelete(keys: List<String>, removed: String): String? {
    val index = keys.indexOf(removed)
    if (index < 0) return null
    return keys.getOrNull(index + 1) ?: keys.getOrNull(index - 1)
}

/**
 * Deletes [entry] from this device, off the main thread, and refreshes the layout list. When it
 * was the saved layout the grid takes over and the per-view overrides stay, and its focus border
 * options are forgotten. False when the folder
 * couldn't be removed.
 */
internal suspend fun JarnUserThemeStore.deleteLayout(entry: JarnThemeEntry, lookStore: JarnLookStore?): Boolean {
    if (!entry.deletable) return false
    val deleted = withContext(Dispatchers.IO) { delete(entry.id) }
    JarnImportedThemes.refresh(root)
    if (deleted) {
        lookStore?.fallBackFrom(entry.id)
        lookStore?.updateDisplay { it.withoutLayout(entry.id) }
    }
    return deleted
}

private fun JarnLookStore.fallBackFrom(deletedId: String) {
    if (activeThemeId != deletedId) return
    applyThemeChoice(
        JarnThemeChoice(
            layout = JarnThemeRegistry.Grid,
            systems = display.systemView.takeUnless { it == JarnBrowseView.SameAsLayout },
            games = display.gameView.takeUnless { it == JarnBrowseView.SameAsLayout },
        ),
    )
}
