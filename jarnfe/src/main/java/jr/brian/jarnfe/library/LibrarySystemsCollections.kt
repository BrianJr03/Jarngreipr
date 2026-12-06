package jr.brian.jarnfe.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.library.JARN_SYSTEM_TILE_ASPECT
import jr.brian.core.ui.library.JarnSystemTile
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnBindingsBuilder
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.session.StageRoute
import jr.brian.jarnfe.themekit.FocusedItem
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.transition.jarnDepthAnchor

private val CollectionMarkSize = 16.dp

/**
 * Keeps [JarnLibraryState.collectionsInSystems] on while the setting is on and [theme] draws
 * collections, and returns the Systems tab's tiles.
 */
@Composable
internal fun rememberSystemsTabEntries(library: JarnLibraryStore, theme: JarnThemeEntry): List<LibrarySystemsEntry> {
    val shown = rememberJarnDisplay().collectionsInSystems && theme.drawsCollectionsInSystems
    LaunchedEffect(library, shown) { library.showCollectionsInSystems(shown) }
    val state = library.state
    return remember(state.systems.items, state.collections.items, state.collectionsInSystems) { state.systemsTabEntries() }
}

/** Where A on a Systems tab tile goes: a system's games, or a collection's. */
@Composable
internal fun rememberSystemsTabOpen(
    onOpenSystem: (String) -> Unit,
    onOpenCollection: (Long) -> Unit,
): (LibrarySystemsEntry) -> Unit = remember(onOpenSystem, onOpenCollection) {
    { entry ->
        when (entry) {
            is LibrarySystemsEntry.System -> onOpenSystem(entry.system.id)
            is LibrarySystemsEntry.Collection -> onOpenCollection(entry.collection.id)
        }
    }
}

/** Marks where a tile sits for the open and back transitions, a system's or a collection's. */
internal fun Modifier.systemsTabAnchor(entry: LibrarySystemsEntry): Modifier = jarnDepthAnchor(entry.key)

/** The collection icon, tinted [tint], so a collection never relies on color alone among the systems. */
@Composable
internal fun LibraryCollectionMark(tint: Color, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_jarn_collection),
        contentDescription = stringResource(R.string.jarnfe_systems_collection_badge),
        modifier = modifier.size(CollectionMarkSize),
        colorFilter = ColorFilter.tint(tint),
    )
}

/** [LibraryCollectionMark] on a scrim chip, for the corner of art. */
@Composable
internal fun LibraryCollectionBadge(modifier: Modifier = Modifier) {
    val colors = JarnTheme.colors
    LibraryCollectionMark(
        tint = colors.textHigh,
        modifier = modifier
            .padding(JarnTheme.space.xs)
            .background(colors.artScrim, JarnTheme.radius.smShape)
            .padding(JarnTheme.space.xs),
    )
}

/** A collection's art with its badge, as every Systems tab view shows it. */
@Composable
internal fun BoxScope.LibrarySystemsCollectionArt(collection: JarnCollection, source: JarnCollectionSource) {
    val covers = rememberCollectionItems(source, collection.id, COLLECTION_MOSAIC_SIZE)
    LibraryCollectionArt(collection, covers)
    LibraryCollectionBadge(Modifier.align(Alignment.TopStart))
}

@Composable
private fun BoxScope.LibrarySystemsEntryArt(entry: LibrarySystemsEntry, source: JarnCollectionSource) {
    when (entry) {
        is LibrarySystemsEntry.System -> LibrarySystemArt(entry.system, logoAlignment = Alignment.Center)
        is LibrarySystemsEntry.Collection -> LibrarySystemsCollectionArt(entry.collection, source)
    }
}

/** A collection in the systems grid, shaped and captioned like the systems around it. */
@Composable
internal fun LibrarySystemsCollectionTile(
    collection: JarnCollection,
    source: JarnCollectionSource,
    onClick: () -> Unit,
    modifier: Modifier,
    namesVisible: Boolean,
    aspectRatio: Float,
    focusBorder: Boolean,
) {
    if (namesVisible) {
        JarnSystemTile(
            title = collection.name,
            subtitle = gameCountText(collection.gameCount),
            onClick = onClick,
            modifier = modifier,
            focusBorder = focusBorder,
            aspectRatio = aspectRatio,
        ) { LibrarySystemsCollectionArt(collection, source) }
    } else {
        LibraryNamelessCard(collection.name, onClick, modifier, aspectRatio, focusBorder) {
            LibrarySystemsCollectionArt(collection, source)
        }
    }
}

internal fun systemsTabShelfContent(
    onOpen: (LibrarySystemsEntry) -> Unit,
    namesVisible: Boolean,
    source: JarnCollectionSource,
) = LibraryShelfContent<LibrarySystemsEntry>(
    itemKey = LibrarySystemsEntry::key,
    itemTitle = LibrarySystemsEntry::title,
    onOpen = onOpen,
    itemModifier = { Modifier.systemsTabAnchor(it) },
    showsCaption = namesVisible,
    headline = { stringResource(R.string.jarnfe_library_system_line, it.title, gameCountText(it.gameCount)) },
    art = { LibrarySystemsEntryArt(it, source) },
    card = { entry, slot ->
        when (entry) {
            is LibrarySystemsEntry.System -> LibrarySystemShelfCard(entry.system, slot)
            is LibrarySystemsEntry.Collection -> LibraryShelfCard(slot, rememberSystemFocusBorder()) {
                LibrarySystemsCollectionArt(entry.collection, source)
            }
        }
    },
)

internal fun systemsTabListContent(onOpen: (LibrarySystemsEntry) -> Unit) = LibraryListContent<LibrarySystemsEntry>(
    itemKey = LibrarySystemsEntry::key,
    itemTitle = LibrarySystemsEntry::title,
    itemFocus = { it.focusedItem() },
    onOpen = onOpen,
    itemModifier = { Modifier.systemsTabAnchor(it) },
    itemLeading = { entry -> if (entry is LibrarySystemsEntry.Collection) { tint -> LibraryCollectionMark(tint) } else null },
)

/** A card per tile: the art with a system's logo or a collection's badge, and the game count in the header. */
@Composable
internal fun rememberSystemsTabCardFileContent(
    onOpen: (LibrarySystemsEntry) -> Unit,
    artAspect: Float?,
    source: JarnCollectionSource,
): LibraryCardFileContent<LibrarySystemsEntry> = remember(onOpen, artAspect, source) {
    LibraryCardFileContent(
        itemKey = LibrarySystemsEntry::key,
        itemTitle = LibrarySystemsEntry::title,
        onOpen = onOpen,
        body = { entry, size, narrow ->
            LibraryCardFileDetails(
                size = size,
                narrow = narrow,
                chips = emptyList(),
                blurb = null,
                fact = null,
                artAspect = artAspect,
            ) { LibrarySystemsEntryArt(entry, source) }
        },
        itemTrailing = { entry -> gameCountText(entry.gameCount) },
    )
}

/** The Card File side panel's top for [entry]: a system's play stats, or a collection's count. */
@Composable
internal fun ColumnScope.LibrarySystemsTabPanel(entry: LibrarySystemsEntry, state: JarnLibraryState) {
    when (entry) {
        is LibrarySystemsEntry.System -> LibraryCardFileSystemPanel(entry.system, state.lastPlayedIn(entry.system.id))
        is LibrarySystemsEntry.Collection -> LibraryCardFileCollectionPanel(entry.collection)
    }
}

/** Select on a collection among the systems opens its Manage sheet, as on the Collections tab. */
internal fun JarnBindingsBuilder.manageSystemsCollectionBinding(state: JarnSessionState, library: JarnLibraryStore) {
    if (state.stageRoute != StageRoute.Library || state.librarySection != LibrarySection.Systems) return
    if (library.heroFocused) return
    val selection = library.state.selection(state.stageRoute, state.librarySection)
    if (selection !is LibrarySelection.Collection) return
    on(JarnAction.Context, R.string.jarnfe_collection_manage) {
        library.collectionSheet = CollectionSheet.Menu(selection.collection.id)
    }
}

private fun LibrarySystemsEntry.focusedItem(): FocusedItem = when (this) {
    is LibrarySystemsEntry.System -> FocusedItem.System(system)
    is LibrarySystemsEntry.Collection -> FocusedItem.None
}

/** The systems grid's tile for [entry]; systems draw as [systemTile]. */
@Composable
internal fun LibrarySystemsGridTile(
    entry: LibrarySystemsEntry,
    modifier: Modifier,
    geometry: LibraryGridGeometry,
    focusBorder: Boolean,
    source: JarnCollectionSource,
    onOpen: (LibrarySystemsEntry) -> Unit,
    systemTile: @Composable (JarnLibrarySystem, Modifier) -> Unit,
) {
    val tileModifier = modifier.systemsTabAnchor(entry).fillMaxWidth()
    when (entry) {
        is LibrarySystemsEntry.System -> systemTile(entry.system, tileModifier)
        is LibrarySystemsEntry.Collection -> LibrarySystemsCollectionTile(
            collection = entry.collection,
            source = source,
            onClick = { onOpen(entry) },
            modifier = tileModifier,
            namesVisible = rememberJarnDisplay().systemNamesVisible && geometry.showTitle,
            aspectRatio = geometry.itemAspect ?: JARN_SYSTEM_TILE_ASPECT,
            focusBorder = focusBorder,
        )
    }
}
