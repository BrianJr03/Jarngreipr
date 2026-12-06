package jr.brian.jarnfe.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.library.JarnSystemTile
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.rememberJarnAppsCommandsOrNull
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.transition.JarnSystemSlide
import jr.brian.jarnfe.transition.jarnDepthAnchor
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

internal const val COLLECTION_MOSAIC_SIZE = 4
internal const val COLLECTION_MOSAIC_TAG = "collection_mosaic"
internal const val COLLECTION_ICON_TAG = "collection_icon"
internal const val COLLECTION_IMAGE_TAG = "collection_image"
internal const val COLLECTION_COVER_TAG = "collection_cover"
private const val COLLECTION_SKELETON_RATIO = 16f / 10f
private const val MOSAIC_COLUMNS = 2
private val CollectionIconSize = 40.dp

/** A depth push into a collection grows from its tile, kept apart from system ids. */
internal fun collectionAnchorKey(collectionId: Long?): String? = collectionId?.let { "collection:$it" }

private fun JarnCollection.key(): String = id.toString()

/**
 * A collection's games and apps, A to Z, so the mosaic never reshuffles. Null until known. Each
 * tile reads its own collection, which stays cheap for the few collections a player keeps.
 */
@Composable
internal fun rememberCollectionItems(
    source: JarnCollectionSource,
    collectionId: Long,
    limit: Int = Int.MAX_VALUE,
): List<JarnCollectionItem>? {
    val items by produceState<List<JarnCollectionItem>?>(null, source, collectionId, limit) {
        source.observeCollectionItems(collectionId)
            .map { it.items.take(limit) }
            .catch { emit(emptyList()) }
            .collect { value = it }
    }
    return items
}

/** What a collection tile draws, picked by [collectionArtFor]. */
internal sealed interface CollectionArt {
    data object Image : CollectionArt
    data object Mosaic : CollectionArt
    data class Cover(val item: JarnCollectionItem) : CollectionArt
    data object Icon : CollectionArt
}

/**
 * The collection's own image, else a 2 by 2 mosaic once it holds [COLLECTION_MOSAIC_SIZE] items,
 * else the first item with art (a game with a cover, or an app), else the collection icon.
 */
internal fun collectionArtFor(collection: JarnCollection, covers: List<JarnCollectionItem>?): CollectionArt {
    if (collection.imagePath != null) return CollectionArt.Image
    if (covers == null) return CollectionArt.Icon
    if (covers.size >= COLLECTION_MOSAIC_SIZE) return CollectionArt.Mosaic
    return covers.firstOrNull { it.hasArt() }?.let { CollectionArt.Cover(it) } ?: CollectionArt.Icon
}

private fun JarnCollectionItem.hasArt(): Boolean = when (this) {
    is JarnCollectionItem.Game -> !game.artPath.isNullOrBlank()
    is JarnCollectionItem.App -> true
}

/** Draws the art [collectionArtFor] picks for [collection]. */
@Composable
internal fun BoxScope.LibraryCollectionArt(collection: JarnCollection, covers: List<JarnCollectionItem>?) {
    when (val art = collectionArtFor(collection, covers)) {
        CollectionArt.Image -> LibraryCollectionImage(collection)
        CollectionArt.Mosaic -> LibraryCollectionMosaic(covers.orEmpty())
        is CollectionArt.Cover -> LibraryCollectionCover(art.item)
        CollectionArt.Icon -> LibraryCollectionIcon()
    }
}

@Composable
private fun BoxScope.LibraryCollectionImage(collection: JarnCollection) {
    Box(Modifier.matchParentSize().testTag(COLLECTION_IMAGE_TAG)) { LibraryArt(collection.imagePath, collection.name) }
}

@Composable
private fun BoxScope.LibraryCollectionMosaic(covers: List<JarnCollectionItem>) {
    Column(Modifier.matchParentSize().testTag(COLLECTION_MOSAIC_TAG)) {
        covers.take(COLLECTION_MOSAIC_SIZE).chunked(MOSAIC_COLUMNS).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                row.forEach { item ->
                    Box(Modifier.weight(1f).fillMaxSize()) { LibraryCollectionMosaicCell(item) }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.LibraryCollectionCover(item: JarnCollectionItem) {
    Box(Modifier.matchParentSize().testTag(COLLECTION_COVER_TAG)) { LibraryCollectionMosaicCell(item) }
}

@Composable
private fun BoxScope.LibraryCollectionMosaicCell(item: JarnCollectionItem) {
    when (item) {
        is JarnCollectionItem.Game -> LibraryArt(item.game.artPath, item.game.title)
        is JarnCollectionItem.App -> CollectionAppArt(item.app)
    }
}

@Composable
private fun BoxScope.LibraryCollectionIcon() {
    val colors = JarnTheme.colors
    Box(
        modifier = Modifier.matchParentSize().background(colors.raised).testTag(COLLECTION_ICON_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_jarn_collection),
            contentDescription = null,
            modifier = Modifier.size(CollectionIconSize),
            colorFilter = ColorFilter.tint(colors.accent),
        )
    }
}

/** The Collections tab: a tile per collection, in the user's order. Select on a tile manages it. */
@Composable
internal fun LibraryCollections(
    library: JarnLibraryStore,
    onOpenCollection: (Long) -> Unit,
    emptyActions: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        LibraryCollectionGrid(library, onOpenCollection, emptyActions)
        LibraryCollectionManageHost(library)
    }
}

@Composable
private fun LibraryCollectionGrid(
    library: JarnLibraryStore,
    onOpenCollection: (Long) -> Unit,
    emptyActions: @Composable () -> Unit,
) {
    val state = library.state
    val cellMinSize = SystemCellMinSize * rememberJarnDisplay().systemTileScale
    LibraryFeedContent(
        feed = state.collections,
        cellMinSize = cellMinSize,
        tileRatio = COLLECTION_SKELETON_RATIO,
        onRetry = library::retry,
        empty = {
            LibraryEmptyMessage(
                LibraryEmptyCopy(R.string.jarnfe_collections_empty_title, R.string.jarnfe_collections_empty_message),
                emptyActions,
            )
        },
    ) {
        LibraryFocusGrid(
            items = state.collections.items,
            itemKey = { it.key() },
            focusedKey = state.focusedCollection?.key(),
            onFocused = { key -> key.toLongOrNull()?.let { id -> library.update { focusCollection(id) } } },
            geometry = LibraryGridGeometry(cellMinSize, rowSpacing = LibraryGridRowSpacing),
            refocusSignal = library.stageRefocus,
            takeFocusSignal = library.collectionFocusTake,
            letterJumpEnabled = false,
        ) { collection, modifier ->
            LibraryCollectionTile(
                collection = collection,
                source = library.source.collections,
                onClick = { onOpenCollection(collection.id) },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LibraryCollectionTile(
    collection: JarnCollection,
    source: JarnCollectionSource,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val covers = rememberCollectionItems(source, collection.id, COLLECTION_MOSAIC_SIZE)
    JarnSystemTile(
        title = collection.name,
        subtitle = gameCountText(collection.gameCount),
        onClick = onClick,
        modifier = modifier.jarnDepthAnchor(collectionAnchorKey(collection.id).orEmpty()).fillMaxWidth(),
        focusBorder = true,
    ) { LibraryCollectionArt(collection, covers) }
}

/** One collection's games and apps, laid out like a system's. L1 and R1 step to the next collection. */
@Composable
internal fun LibraryCollectionList(library: JarnLibraryStore) {
    val commands = rememberJarnAppsCommandsOrNull()
    val launcher = remember(commands) { CollectionAppLauncher(commands) }
    Box(Modifier.fillMaxSize()) {
        JarnSystemSlide(
            systemId = library.state.openCollectionId?.toString(),
            orderOf = { key -> library.state.collections.items.indexOfFirst { it.key() == key } },
        ) { key -> LibraryCollectionContents(library, key?.toLongOrNull(), launcher::open) }
        LibraryCollectionAppHost(library, launcher, commands)
    }
}

@Composable
private fun LibraryCollectionContents(library: JarnLibraryStore, collectionId: Long?, onOpenApp: (String) -> Unit) {
    val state = library.state
    val feed = collectionId?.let(state.itemsByCollection::get) ?: JarnLibraryFeed()
    val focusedKey = collectionId?.let(state.focusedItemByCollection::get)
    LibraryCollectionItems(
        feed = feed,
        focusedKey = feed.items.firstOrNull { it.key == focusedKey }?.key ?: feed.items.firstOrNull()?.key,
        onFocused = { key -> if (library.state.openCollectionId == collectionId) library.update { focusCollectionItem(key) } },
        library = library,
        onOpenApp = onOpenApp,
        empty = {
            LibraryEmptyMessage(LibraryEmptyCopy(R.string.jarnfe_collection_empty_title, R.string.jarnfe_collection_empty_message))
        },
    )
}

@Composable
internal fun LibraryCollectionListTitle(state: JarnLibraryState) {
    LibraryListTitle(
        title = state.openCollection?.name.orEmpty(),
        keys = state.openCollectionItems.items.map { it.key },
        focusedKey = state.focusedCollectionItem?.key,
        positionRes = R.string.jarnfe_library_item_position,
    )
}
