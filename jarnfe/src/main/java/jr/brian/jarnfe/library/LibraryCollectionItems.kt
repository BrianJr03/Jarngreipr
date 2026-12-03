package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.ui.library.JARN_GAME_TILE_ASPECT
import jr.brian.core.ui.library.JarnGameTile
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.apps.JarnAppIcon
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.themekit.FocusedItem
import jr.brian.jarnfe.themes.rememberJarnActiveTheme
import jr.brian.jarnfe.wallpaper.rememberJarnIdleMotionAllowed

private const val APP_ICON_FRACTION = 0.5f

internal fun collectionAppTileTag(packageName: String): String = "collection_app:$packageName"

/** A on a collection item: a game plays like anywhere else, an app opens as the Apps tab opens it. */
internal fun JarnCollectionItem.open(playGame: (JarnLibraryGame) -> Unit, openApp: (String) -> Unit) = when (this) {
    is JarnCollectionItem.Game -> playGame(game)
    is JarnCollectionItem.App -> openApp(app.packageName)
}

/** What a theme's decor sees: the game with its system, or the app. */
internal fun JarnCollectionItem.focusedItem(systemOf: (String) -> JarnLibrarySystem?): FocusedItem = when (this) {
    is JarnCollectionItem.Game -> FocusedItem.Game(game, systemOf(game.systemId))
    is JarnCollectionItem.App -> FocusedItem.App(app)
}

/** An app's icon centred on a raised card, the way an app reads among covers. */
@Composable
internal fun BoxScope.CollectionAppArt(app: JarnDockApp) {
    Box(
        modifier = Modifier.matchParentSize().background(JarnTheme.colors.raised),
        contentAlignment = Alignment.Center,
    ) {
        JarnAppIcon(app.icon, app.iconPath, app.iconVersion, Modifier.fillMaxSize(APP_ICON_FRACTION))
    }
}

@Composable
private fun LibraryCollectionAppTile(
    app: JarnDockApp,
    onClick: () -> Unit,
    modifier: Modifier,
    slotAspectRatio: Float,
    artAlpha: () -> Float = { 1f },
) {
    JarnGameTile(
        title = app.label,
        onClick = onClick,
        modifier = modifier.testTag(collectionAppTileTag(app.packageName)),
        aspectRatio = slotAspectRatio,
        focusBorder = rememberGameFocusBorder(),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = artAlpha() }) { CollectionAppArt(app) }
    }
}

/** A game keeps its cover tile, an app gets its icon on the same tile shape. */
@Composable
internal fun LibraryCollectionItemTile(
    item: JarnCollectionItem,
    onClick: () -> Unit,
    modifier: Modifier,
    slotAspectRatio: Float = JARN_GAME_TILE_ASPECT,
    artAlpha: () -> Float = { 1f },
    artFit: ThemeFit? = null,
) {
    when (item) {
        is JarnCollectionItem.Game -> LibraryGameTile(
            game = item.game,
            onClick = onClick,
            modifier = modifier,
            slotAspectRatio = slotAspectRatio,
            artAlpha = artAlpha,
            artFit = artFit,
        )
        is JarnCollectionItem.App -> LibraryCollectionAppTile(item.app, onClick, modifier, slotAspectRatio, artAlpha)
    }
}

@Composable
private fun BoxScope.CollectionItemArt(item: JarnCollectionItem) {
    when (item) {
        is JarnCollectionItem.Game -> LibraryCoverArt(item.game)
        is JarnCollectionItem.App -> CollectionAppArt(item.app)
    }
}

@Composable
internal fun CollectionItemCaption(item: JarnCollectionItem): String? = when (item) {
    is JarnCollectionItem.Game -> playSummary(item.game.metadata)
    is JarnCollectionItem.App -> null
}

/** A collection item's card: a game's cover, year, genre and play stats, or an app's icon. */
@Composable
private fun rememberCollectionCardFileContent(onOpen: (JarnCollectionItem) -> Unit, artAspect: Float?) =
    remember(onOpen, artAspect) {
        LibraryCardFileContent<JarnCollectionItem>(
            itemKey = JarnCollectionItem::key,
            itemTitle = JarnCollectionItem::title,
            onOpen = onOpen,
            body = { item, size, narrow ->
                val game = (item as? JarnCollectionItem.Game)?.game
                LibraryCardFileDetails(
                    size = size,
                    narrow = narrow,
                    chips = game?.let(::gameCardChips).orEmpty(),
                    blurb = game?.metadata?.description?.takeIf { it.isNotBlank() },
                    fact = CollectionItemCaption(item),
                    artAspect = artAspect,
                    rating = game?.let(::gameCardRating),
                ) { CollectionItemArt(item) }
            },
        )
    }

private fun collectionShelfContent(onOpen: (JarnCollectionItem) -> Unit) = LibraryShelfContent<JarnCollectionItem>(
    itemKey = JarnCollectionItem::key,
    itemTitle = JarnCollectionItem::title,
    onOpen = onOpen,
    caption = { CollectionItemCaption(it) },
    art = { CollectionItemArt(it) },
    card = { item, slot ->
        LibraryCollectionItemTile(
            item = item,
            onClick = slot.onClick,
            modifier = slot.modifier.fillMaxWidth(),
            slotAspectRatio = slot.aspectRatio,
            artAlpha = slot.artAlpha,
            artFit = slot.artFit,
        )
    },
)

@Composable
private fun rememberCollectionListContent(
    library: JarnLibraryStore,
    onOpen: (JarnCollectionItem) -> Unit,
): LibraryListContent<JarnCollectionItem> {
    val systemItems = library.state.systems.items
    return remember(systemItems, onOpen) {
        val systems = systemItems.associateBy(JarnLibrarySystem::id)
        LibraryListContent(
            itemKey = JarnCollectionItem::key,
            itemTitle = JarnCollectionItem::title,
            itemFocus = { item -> item.focusedItem(systems::get) },
            onOpen = onOpen,
        )
    }
}

/**
 * A collection's games and apps in the games layout the theme picks, grid, shelf or list. A plays
 * a game or opens an app through [onOpenApp].
 */
@Composable
internal fun LibraryCollectionItems(
    feed: JarnLibraryFeed<JarnCollectionItem>,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    library: JarnLibraryStore,
    onOpenApp: (String) -> Unit,
    empty: @Composable () -> Unit,
) {
    val cellMinSize = GameCellMinSize * rememberJarnDisplay().gameTileScale
    val letterJumpEnabled = feed.letterJumpEnabled()
    val letterJumpKey = feed.letterJumpKey()
    val idleMotion = rememberJarnIdleMotionAllowed()
    val onOpen: (JarnCollectionItem) -> Unit = remember(library, onOpenApp) {
        { item -> item.open(library::play, onOpenApp) }
    }
    LibraryFeedContent(
        feed = feed,
        cellMinSize = cellMinSize,
        tileRatio = GAME_SKELETON_RATIO,
        onRetry = library::retry,
        empty = empty,
    ) {
        LibraryThemedBrowse(
            theme = rememberJarnActiveTheme().games,
            kind = LibraryShelfKind.Games,
            cellMinSize = cellMinSize,
            focused = {
                val systems = library.state.systems.items
                feed.items.firstOrNull { it.key == focusedKey }
                    ?.focusedItem { id -> systems.firstOrNull { it.id == id } } ?: FocusedItem.None
            },
            grid = { geometry ->
                LibraryFocusGrid(
                    items = feed.items,
                    itemKey = JarnCollectionItem::key,
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    geometry = geometry,
                    refocusSignal = library.stageRefocus,
                    itemTitle = JarnCollectionItem::title,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                    dimNeighbors = !rememberGameFocusBorder(),
                ) { item, modifier ->
                    LibraryCollectionItemTile(
                        item = item,
                        onClick = { onOpen(item) },
                        modifier = modifier.fillMaxWidth(),
                        slotAspectRatio = geometry.itemAspect ?: JARN_GAME_TILE_ASPECT,
                        artFit = geometry.artFit,
                    )
                }
            },
            shelf = { geometry ->
                LibraryShelf(
                    items = feed.items,
                    kind = LibraryShelfKind.Games,
                    content = remember(onOpen) { collectionShelfContent(onOpen) },
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    refocusSignal = library.stageRefocus,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                    geometry = geometry,
                )
            },
            list = { geometry ->
                LibraryThemeList(
                    items = feed.items,
                    content = rememberCollectionListContent(library, onOpen),
                    geometry = geometry,
                    focusBorder = rememberGameFocusBorder(),
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    refocusSignal = library.stageRefocus,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                )
            },
            drum = { geometry ->
                LibraryCardFile(
                    items = feed.items,
                    content = rememberCollectionCardFileContent(onOpen, geometry.itemAspect),
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    refocusSignal = library.stageRefocus,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                    idleMotion = idleMotion.value,
                    behindCount = geometry.behindCount,
                    letterTabs = geometry.letterTabs,
                )
            },
        )
    }
}
