package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import jr.brian.jarnfe.themekit.FocusedItem

/**
 * The Systems tab's [entries] as a theme's text list, with the Continue playing card above, as in
 * the grid. A collection's row carries its mark.
 */
@Composable
internal fun LibrarySystemRows(
    library: JarnLibraryStore,
    entries: List<LibrarySystemsEntry>,
    geometry: LibraryListGeometry,
    onFocused: (String) -> Unit,
    onOpen: (LibrarySystemsEntry) -> Unit,
) {
    val state = library.state
    LibraryThemeList(
        items = entries,
        content = remember(onOpen) { systemsTabListContent(onOpen) },
        geometry = geometry,
        focusBorder = rememberSystemFocusBorder(),
        focusedKey = state.focusedSystemsKey,
        onFocused = onFocused,
        refocusSignal = library.collectionFocusTake,
        header = librarySystemsHeader(library),
        letterJumpEnabled = false,
    )
}

/** Games as a theme's text list. A game's own system comes along, for system fields on its second line. */
@Composable
internal fun rememberGameListContent(library: JarnLibraryStore): LibraryListContent<JarnLibraryGame> {
    val systemItems = library.state.systems.items
    return remember(library, systemItems) {
        val systems = systemItems.associateBy(JarnLibrarySystem::id)
        LibraryListContent(
            itemKey = JarnLibraryGame::id,
            itemTitle = JarnLibraryGame::title,
            itemFocus = { game -> FocusedItem.Game(game, systems[game.systemId]) },
            onOpen = library::play,
        )
    }
}
