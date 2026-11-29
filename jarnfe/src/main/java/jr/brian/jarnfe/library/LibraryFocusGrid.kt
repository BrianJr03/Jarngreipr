package jr.brian.jarnfe.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.ui.focus.JarnFocusGlide
import jr.brian.core.ui.focus.JarnTabsFocus
import jr.brian.core.ui.focus.jarnFocusGlideHost
import jr.brian.core.ui.focus.LocalJarnTabsFocus
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.splash.jarnSplashTile
import kotlinx.coroutines.flow.first

private const val HEADER_KEY = "library_header"
private const val ITEM_KEY_PREFIX = "item:"
private const val SKELETON_TILE_COUNT = 12
private const val FIRST_ROW_BELOW_HEADER = 1

/** Wider than a focused cover's border can reach sideways. */
internal val LibraryGridColumnSpacing = 12.dp

/**
 * How a grid sizes and spaces its cells. Columns fit as many [cellMinSize] cells as there is room
 * for, unless [columns] fixes the count. An unspecified [rowSpacing] takes the theme's medium space.
 * [itemAspect] (width over height) replaces the tiles' own slot shape when set, and [showTitle]
 * off hides the name on tiles that carry one. [artFit] fills each tile with its art that way,
 * [artKind] is the system picture a theme's tiles show, and [wholeRows] hides rows that only part
 * fit, at either edge.
 */
internal data class LibraryGridGeometry(
    val cellMinSize: Dp,
    val rowSpacing: Dp = Dp.Unspecified,
    val columnSpacing: Dp = LibraryGridColumnSpacing,
    val columns: Int? = null,
    val itemAspect: Float? = null,
    val showTitle: Boolean = true,
    val artFit: ThemeFit? = null,
    val artKind: SystemArtKind? = null,
    val wholeRows: Boolean = false,
) {
    val cells: GridCells get() = columns?.let { GridCells.Fixed(it) } ?: GridCells.Adaptive(cellMinSize)

    /** Each tile is drawn this far in from its cell's sides, so a focused tile clears its neighbors on a tight grid. */
    val tileInset: Dp get() = ((LibraryGridColumnSpacing - columnSpacing) / 2).coerceAtLeast(0.dp)
}

/**
 * A lazy grid that puts focus back on [focusedKey] whenever it enters composition, and again if
 * the focused item disappears in a refresh. After a Library tab switch it focuses that remembered
 * item once the tab has slid open, or its first item when the remembered one is gone (see
 * [rememberedOrFirst]). With [itemTitle] and [letterJumpEnabled], holding Up
 * or Down jumps by letter (see [gridLetterJumpKeys]) and shows the letter badge. Each change of
 * [takeFocusSignal] focuses [focusedKey] even when the tab strip holds focus. [geometry] sizes and
 * spaces the cells. Items that hand their ring to [focusGlide] share one ring that slides between them.
 * With [dimNeighbors] the tiles around the focused one dim as a shelf's neighbors do.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun <T : Any> LibraryFocusGrid(
    items: List<T>,
    itemKey: (T) -> String,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    geometry: LibraryGridGeometry,
    modifier: Modifier = Modifier,
    refocusSignal: Int = 0,
    takeFocusSignal: Int = 0,
    header: (@Composable () -> Unit)? = null,
    jump: LibraryJump? = null,
    onLanded: (String) -> Unit = {},
    itemTitle: ((T) -> String)? = null,
    letterJumpEnabled: Boolean = true,
    titleKey: (String) -> String = { it },
    focusGlide: JarnFocusGlide? = null,
    dimNeighbors: Boolean = false,
    itemContent: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val requester = remember { FocusRequester() }
    var lastFocused by remember { mutableStateOf<String?>(null) }
    val keys = remember(items) { items.mapTo(HashSet(), itemKey) }
    val focusLost = lastFocused?.let { it !in keys } ?: false
    val gate = LocalLibraryRevealGate.current
    val target = remember(items.isEmpty(), focusLost, refocusSignal, takeFocusSignal) {
        rememberedOrFirst(focusedKey, keys, items.firstOrNull()?.let(itemKey))
    }
    val headerCount = if (header != null) 1 else 0
    var headerHeight by remember { mutableIntStateOf(0) }
    val spacingPx = with(LocalDensity.current) { JarnTheme.space.md.roundToPx() }
    val baseSpec = LocalBringIntoViewSpec.current
    val revealSpec = remember(gridState, baseSpec, spacingPx) {
        HeaderRevealSpec(gridState, baseSpec) { if (headerHeight > 0) headerHeight + spacingPx else 0 }
    }

    val tabsFocus = LocalJarnTabsFocus.current
    LaunchedEffect(target, refocusSignal, tabsFocus.handoffs) {
        val index = items.indexOfFirst { itemKey(it) == target }
        if (index >= 0) gridState.restoreFocus(index + headerCount, requester, tabsFocus, gate)
    }
    val takeFocusAtEntry = remember { takeFocusSignal }
    LaunchedEffect(takeFocusSignal) {
        val index = items.indexOfFirst { itemKey(it) == target }
        if (takeFocusSignal != takeFocusAtEntry && index >= 0) gridState.takeFocus(index + headerCount, requester)
    }

    val landing = rememberLibraryGridJump(
        state = gridState,
        jump = jump,
        itemIndex = items.indexOfFirst { itemKey(it) == jump?.gameId },
        headerCount = headerCount,
        isSettled = { lastFocused != null },
        onLanded = onLanded,
    )

    val letterJump = remember { GridLetterJump() }
    val letterTitle = itemTitle.takeIf { letterJumpEnabled }
    GridLetterJumpLands(gridState, letterJump, items.indexOfFirst { itemKey(it) == letterJump.targetKey }, headerCount)
    GridHeaderArrives(gridState, hasHeader = header != null)

    CompositionLocalProvider(LocalBringIntoViewSpec provides if (header != null) revealSpec else baseSpec) {
        Box(modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = geometry.cells,
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .wholeGridRows(gridState, geometry.wholeRows)
                    .then(focusGlide?.let { Modifier.jarnFocusGlideHost(it) } ?: Modifier)
                    .libraryJumpStopper(landing)
                    .gridLetterJumpKeys(letterJump, enabled = letterTitle != null) { forward ->
                        val title = letterTitle ?: return@gridLetterJumpKeys null
                        val fromKey = letterJump.heldKey ?: lastFocused
                        val from = items.indexOfFirst { itemKey(it) == fromKey }
                        letterJumpTarget(items.size, from, forward) { letterJumpGroup(title(items[it]), titleKey) }
                            ?.let { itemKey(items[it]) }
                    },
                contentPadding = libraryGridPadding(),
                horizontalArrangement = Arrangement.spacedBy(geometry.columnSpacing),
                verticalArrangement = Arrangement.spacedBy(geometry.rowSpacing.takeOrElse { JarnTheme.space.md }),
            ) {
                header?.let { content ->
                    item(key = HEADER_KEY, span = { GridItemSpan(maxLineSpan) }, contentType = HEADER_KEY) {
                        Box(Modifier.jarnSplashTile(0).onSizeChanged { headerHeight = it.height }) { content() }
                    }
                }
                itemsIndexed(
                    items,
                    key = { _, item -> ITEM_KEY_PREFIX + itemKey(item) },
                    contentType = { _, _ -> ITEM_KEY_PREFIX },
                ) { index, item ->
                    val id = itemKey(item)
                    val restore = if (id == target) Modifier.focusRequester(requester) else Modifier
                    val jumpLanding = if (id == letterJump.targetKey) Modifier.focusRequester(letterJump.requester) else Modifier
                    LibraryGridTileFocus(selected = id == (lastFocused ?: focusedKey), dimNeighbors = dimNeighbors) { tile ->
                        itemContent(
                            item,
                            tile.padding(horizontal = geometry.tileInset).jarnSplashTile(index + 1).then(restore).then(jumpLanding).onFocusChanged { focus ->
                                if (focus.isFocused) {
                                    lastFocused = id
                                    onFocused(id)
                                }
                            },
                        )
                    }
                }
            }
            letterTitle?.let { title ->
                val landed = items.firstOrNull { itemKey(it) == letterJump.targetKey }
                if (landed != null) LibraryShelfBadge(titleKey(title(landed)), letterJump.tick, letterJump.jumping)
            }
        }
    }
}

/**
 * A header that arrives after the grid is up (Continue Playing once Recent loads) is inserted above
 * the first row, and the grid keeps that row at the top, hiding the header. While the grid is still
 * at its top, it scrolls back up so the header shows.
 */
@Composable
private fun GridHeaderArrives(state: LazyGridState, hasHeader: Boolean) {
    var hadHeader by remember { mutableStateOf(hasHeader) }
    LaunchedEffect(hasHeader) {
        val arrived = hasHeader && !hadHeader
        hadHeader = hasHeader
        if (!arrived) return@LaunchedEffect
        withFrameNanos { }
        if (state.firstVisibleItemIndex == FIRST_ROW_BELOW_HEADER && state.firstVisibleItemScrollOffset == 0) {
            state.scrollToItem(0)
        }
    }
}

/** Scrolls a letter jump's landing item into view, then moves focus onto it. */
@Composable
private fun GridLetterJumpLands(state: LazyGridState, jump: GridLetterJump, itemIndex: Int, headerCount: Int) {
    val index by rememberUpdatedState(itemIndex + headerCount)
    LaunchedEffect(jump.tick) {
        if (jump.tick == 0 || itemIndex < 0) return@LaunchedEffect
        if (state.layoutInfo.visibleItemsInfo.none { it.index == index }) state.scrollToItem(index)
        snapshotFlow { state.layoutInfo.visibleItemsInfo.any { it.index == index } }.first { it }
        withFrameNanos { }
        jump.requester.requestFocus()
    }
}

/** The remembered [focusedKey] while it is still among [keys], otherwise [first]. */
internal fun rememberedOrFirst(focusedKey: String?, keys: Set<String>, first: String?): String? =
    focusedKey?.takeIf { it in keys } ?: first

/**
 * The header can't take focus, so a focused tile in the row below it scrolls far enough to show
 * the whole header. Every other row keeps [base]'s behavior.
 */
@OptIn(ExperimentalFoundationApi::class)
private class HeaderRevealSpec(
    private val grid: LazyGridState,
    private val base: BringIntoViewSpec,
    private val headerExtent: () -> Int,
) : BringIntoViewSpec by base {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val layout = grid.layoutInfo
        val firstRow = layout.visibleItemsInfo.firstOrNull { it.row == FIRST_ROW_BELOW_HEADER }
        val extent = headerExtent()
        if (firstRow == null || extent == 0) return base.calculateScrollDistance(offset, size, containerSize)
        val rowStart = (firstRow.offset.y - layout.viewportStartOffset).toFloat()
        val rowEnd = rowStart + firstRow.size.height
        val focusCenter = offset + size / 2
        if (focusCenter !in rowStart..rowEnd) return base.calculateScrollDistance(offset, size, containerSize)
        return (firstRow.offset.y - extent).toFloat()
    }
}

private suspend fun LazyGridState.restoreFocus(
    index: Int,
    requester: FocusRequester,
    tabsFocus: JarnTabsFocus,
    gate: LibraryRevealGate,
) {
    snapshotFlow { layoutInfo.totalItemsCount }.first { it > index }
    if (!libraryContentTakesFocus(gate.willForce, tabsFocus.hasFocus, LibraryLaunchFocus.isPending)) return
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    snapshotFlow { layoutInfo.visibleItemsInfo.any { it.index == index } }.first { it }
    withFrameNanos { }
    gate.whenOpen {
        libraryContentTakesFocus(gate.forcing, tabsFocus.hasFocus, LibraryLaunchFocus.isPending) &&
            LibraryLaunchFocus.settle { requester.requestFocus() }
    }
}

/**
 * For focus handed back from a sheet. Waits a frame so it lands after the window's own fallback
 * focus, then takes it even when the tab strip picked it up.
 */
private suspend fun LazyGridState.takeFocus(index: Int, requester: FocusRequester) {
    snapshotFlow { layoutInfo.totalItemsCount }.first { it > index }
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) scrollToItem(index)
    snapshotFlow { layoutInfo.visibleItemsInfo.any { it.index == index } }.first { it }
    withFrameNanos { }
    runCatching { requester.requestFocus() }
}

@Composable
private fun libraryGridPadding() = PaddingValues(
    horizontal = JarnTheme.space.stageMargin,
    vertical = JarnTheme.space.focusEdge,
)

@Composable
internal fun LibrarySkeletonGrid(cellMinSize: Dp, tileRatio: Float, modifier: Modifier = Modifier) {
    val shape = JarnTheme.radius.mdShape
    val color = JarnTheme.colors.surface
    LazyVerticalGrid(
        columns = GridCells.Adaptive(cellMinSize),
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = false,
        contentPadding = libraryGridPadding(),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
    ) {
        items(SKELETON_TILE_COUNT) {
            Box(Modifier.aspectRatio(tileRatio).background(color, shape))
        }
    }
}
