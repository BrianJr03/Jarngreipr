package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnButton
import jr.brian.core.ui.components.JarnButtonVariant
import jr.brian.core.ui.components.JarnNavigateRow
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.JarnRevealScrollTop
import jr.brian.core.ui.focus.LocalJarnTabsFocus
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.JarnAppIcon
import jr.brian.jarnfe.canvas.CanvasModalSheet
import jr.brian.jarnfe.canvas.CanvasSheetListMaxHeight
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

private val HiddenItemThumbSize = 40.dp

internal fun collectionEmptyCopy(hiddenCount: Int) = if (hiddenCount > 0) {
    LibraryEmptyCopy(R.string.jarnfe_collection_hidden_title, R.string.jarnfe_collection_hidden_message)
} else {
    LibraryEmptyCopy(R.string.jarnfe_collection_empty_title, R.string.jarnfe_collection_empty_message)
}

/** An open collection with nothing listed, and its way to Hidden items when the hide rules are why. */
@Composable
internal fun LibraryCollectionEmpty(library: JarnLibraryStore, collectionId: Long?, hiddenCount: Int) {
    LibraryEmptyMessage(collectionEmptyCopy(hiddenCount)) {
        if (hiddenCount > 0 && collectionId != null) {
            HiddenItemsButton(hiddenCount, library.stageRefocus) {
                library.collectionSheet = CollectionSheet.HiddenItems(collectionId, backToMenu = false)
            }
        }
    }
}

/** Takes focus on entry, and again on [refocusSignal], as when Hidden items closes over it. */
@Composable
private fun HiddenItemsButton(count: Int, refocusSignal: Int, onClick: () -> Unit) {
    val requester = remember { FocusRequester() }
    val tabsFocus = LocalJarnTabsFocus.current
    LaunchedEffect(tabsFocus.handoffs, refocusSignal) { if (!tabsFocus.hasFocus) requester.requestFocus() }
    JarnButton(
        label = pluralStringResource(R.plurals.jarnfe_collection_hidden_items, count, count),
        onClick = onClick,
        modifier = Modifier.focusRequester(requester),
        variant = JarnButtonVariant.Secondary,
    )
}

/** Hidden items opened from an open collection. Closing puts focus back on the collection. */
@Composable
internal fun LibraryCollectionHiddenHost(library: JarnLibraryStore) {
    DisposableEffect(library) { onDispose { library.collectionSheet = null } }
    val sheet = library.collectionSheet as? CollectionSheet.HiddenItems ?: return
    CollectionHiddenItemsSheet(library.source.collections, sheet.collectionId) {
        library.collectionSheet = null
        library.requestStageRefocus()
    }
}

@Composable
internal fun rememberHiddenItems(source: JarnCollectionSource, collectionId: Long): List<JarnCollectionItem>? {
    val flow: Flow<List<JarnCollectionItem>?> = remember(source, collectionId) { source.observeHiddenItems(collectionId) }
    val items by flow.collectAsState(null)
    return items
}

/** The [JarnCollectionItem.key]s listed in [collectionId] only because they are marked shown when hidden. */
@Composable
internal fun rememberShownWhenHidden(source: JarnCollectionSource, collectionId: Long): Set<String> {
    val flow = remember(source, collectionId) { source.observeShownWhenHidden(collectionId) }
    val keys by flow.collectAsState(emptySet())
    return keys
}

/**
 * A collection's hidden members. A on one lists it in this collection only, and focus moves to the
 * row that takes its place. The sheet closes once nothing is left.
 */
@Composable
internal fun CollectionHiddenItemsSheet(source: JarnCollectionSource, collectionId: Long, onClose: () -> Unit) {
    val items = rememberHiddenItems(source, collectionId)
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val requesters = remember { HashMap<String, FocusRequester>() }
    var shownIndex by remember { mutableStateOf<Int?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(items) {
        val list = items ?: return@LaunchedEffect
        if (list.isEmpty()) return@LaunchedEffect onClose()
        val index = shownIndex ?: return@LaunchedEffect
        shownIndex = null
        requesters[list[index.coerceAtMost(list.lastIndex)].key]?.requestFocus()
    }
    CanvasModalSheet(stringResource(R.string.jarnfe_collection_hidden_items_title), first, onClose) {
        HiddenItemsSupporting()
        JarnRevealScrollTop(scroll) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = CanvasSheetListMaxHeight)
                    .verticalScroll(scroll)
                    .padding(vertical = JarnTheme.space.focusEdge),
                verticalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
            ) {
                items.orEmpty().forEachIndexed { index, item ->
                    val requester = requesters.getOrPut(item.key) { if (index == 0) first else FocusRequester() }
                    HiddenItemRow(item, Modifier.focusRequester(requester)) {
                        shownIndex = index
                        scope.launch { source.setShownWhenHidden(collectionId, item.member, shown = true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HiddenItemsSupporting() {
    JarnText(
        text = stringResource(R.string.jarnfe_collection_hidden_items_supporting),
        style = JarnTheme.type.body,
        color = JarnTheme.colors.textMid,
        maxLines = 3,
    )
}

@Composable
private fun HiddenItemRow(item: JarnCollectionItem, modifier: Modifier, onShow: () -> Unit) {
    JarnNavigateRow(
        label = item.title,
        supporting = stringResource(R.string.jarnfe_collection_show_here),
        onClick = onShow,
        modifier = modifier.fillMaxWidth(),
        leading = { HiddenItemThumb(item) },
    )
}

@Composable
private fun HiddenItemThumb(item: JarnCollectionItem) {
    Box(
        modifier = Modifier
            .size(HiddenItemThumbSize)
            .clip(JarnTheme.radius.smShape)
            .background(JarnTheme.colors.raised),
        contentAlignment = Alignment.Center,
    ) {
        when (item) {
            is JarnCollectionItem.Game -> LibraryCoverArt(item.game)
            is JarnCollectionItem.App -> JarnAppIcon(item.app.icon, item.app.iconPath, item.app.iconVersion, Modifier.fillMaxSize())
        }
    }
}
