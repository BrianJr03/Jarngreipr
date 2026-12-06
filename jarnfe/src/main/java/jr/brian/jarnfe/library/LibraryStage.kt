package jr.brian.jarnfe.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.components.JarnKey
import jr.brian.core.ui.components.JarnKeyCap
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.library.JARN_GAME_TILE_ASPECT
import jr.brian.core.ui.library.JARN_SYSTEM_TILE_ASPECT
import jr.brian.core.ui.library.JarnGameTile
import jr.brian.core.ui.library.JarnHeroPanel
import jr.brian.core.ui.library.JarnSystemTile
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.jarnfe.R
import jr.brian.jarnfe.wallpaper.rememberJarnIdleMotionAllowed
import jr.brian.jarnfe.input.LocalJarnScreen
import jr.brian.jarnfe.launch.JarnGameFileStatus
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.session.LibrarySection
import jr.brian.jarnfe.themes.rememberJarnActiveTheme
import jr.brian.jarnfe.transition.JarnSystemSlide

internal val SystemCellMinSize = 148.dp
internal val GameCellMinSize = 112.dp

/** Taller than a focused tile's border can reach upward, so it never touches the row above. */
internal val LibraryGridRowSpacing = 24.dp
private val HeroHeight = 160.dp
private const val SYSTEM_SKELETON_RATIO = 16f / 10f
internal const val GAME_SKELETON_RATIO = 3f / 4f

@Composable
internal fun LibraryHome(
    section: LibrarySection,
    library: JarnLibraryStore,
    onOpenSystem: (String) -> Unit,
    emptyActions: @Composable () -> Unit,
    onOpenCollection: (Long) -> Unit = {},
) {
    ResumeMissingDialog()
    LibraryTabReveal(section) {
        when (section) {
            LibrarySection.Systems -> LibrarySystems(library, onOpenSystem, onOpenCollection, emptyActions)
            LibrarySection.AllGames -> LibraryAllGames(library, emptyActions)
            LibrarySection.Favorites -> LibraryGames(
                feed = library.state.favorites,
                focusedKey = library.state.focusedFavorite?.id,
                onFocused = { id -> library.update { focusFavorite(id) } },
                library = library,
                empty = {
                    LibraryEmptyMessage(
                        LibraryEmptyCopy(R.string.jarnfe_empty_favorites_title, R.string.jarnfe_library_no_favorites_message),
                        emptyActions,
                    )
                },
            )
            LibrarySection.Recent -> LibraryGames(
                feed = library.state.recent,
                focusedKey = library.state.focusedRecent?.id,
                onFocused = { id -> library.update { focusRecent(id) } },
                library = library,
                empty = {
                    LibraryEmptyMessage(
                        LibraryEmptyCopy(R.string.jarnfe_empty_recent_title, R.string.jarnfe_library_no_recent_message),
                        emptyActions,
                    )
                },
            )
            LibrarySection.Collections -> LibraryCollections(library, onOpenCollection, emptyActions)
        }
    }
}

/**
 * The Systems tab. With "Show collections in Systems" on, the player's collections follow the
 * systems in every view but Lanes; Select on one manages it as on the Collections tab.
 */
@Composable
private fun LibrarySystems(
    library: JarnLibraryStore,
    onOpenSystem: (String) -> Unit,
    onOpenCollection: (Long) -> Unit,
    emptyActions: @Composable () -> Unit,
) {
    val state = library.state
    val display = rememberJarnDisplay()
    val theme = rememberJarnActiveTheme().systems
    val cellMinSize = SystemCellMinSize * display.systemTileScale
    val entries = rememberSystemsTabEntries(library, theme)
    val onFocused: (String) -> Unit = { key -> library.update { focusSystemsEntry(key) } }
    val open = rememberSystemsTabOpen(onOpenSystem, onOpenCollection)
    val idleMotion = rememberJarnIdleMotionAllowed()
    val stripHero = state.heroFor(display.continuePlaying.forLayouts()) as? LibraryHero.ContinuePlaying
    LibraryHeroFocusDrop(display.continuePlaying)
    Box(Modifier.fillMaxSize()) {
        LibraryFeedContent(
            feed = state.systemsTabFeed(entries),
            cellMinSize = cellMinSize,
            tileRatio = SYSTEM_SKELETON_RATIO,
            onRetry = library::retry,
            empty = { LibraryEmptyMessage(systemsEmptyCopy(state.systems.hiddenCount), emptyActions) },
        ) {
            LibraryThemedBrowse(
                theme = theme,
                kind = LibraryShelfKind.Systems,
                cellMinSize = cellMinSize,
                focused = { library.state.focusedSystemItem() },
                grid = { geometry -> LibrarySystemGrid(library, entries, geometry, onFocused, open) },
                shelf = { geometry -> LibrarySystemShelf(library, onFocused, onOpenSystem, geometry, onOpenCollection, entries) },
                list = { geometry -> LibrarySystemRows(library, entries, geometry, onFocused, open) },
                header = stripHero?.let { hero -> { LibraryContinueStrip(library, hero.game) } },
                drum = { geometry ->
                    LibraryCardFile(
                        items = entries,
                        content = rememberSystemsTabCardFileContent(open, geometry.itemAspect, library.source.collections),
                        focusedKey = library.state.focusedSystemsKey,
                        onFocused = onFocused,
                        takeFocusSignal = library.collectionFocusTake,
                        letterJumpEnabled = false,
                        idleMotion = idleMotion.value,
                        panelHeader = { entry -> LibrarySystemsTabPanel(entry, library.state) },
                        behindCount = geometry.behindCount,
                        letterTabs = geometry.letterTabs,
                    )
                },
                lanes = { primary -> LibraryLanes(library, primary) },
            )
        }
        LibraryCollectionManageHost(library)
    }
}

/**
 * The Continue Playing card stays above the shelf, as it does above the grid. Up from the shelf
 * reaches it and Down returns to the centered system. There is no card until something is played,
 * or when the player turned it off.
 */
@Composable
internal fun LibrarySystemShelf(
    library: JarnLibraryStore,
    onFocused: (String) -> Unit,
    onOpenSystem: (String) -> Unit,
    geometry: LibraryShelfGeometry = LibraryShelfKind.Systems.geometry,
    onOpenCollection: (Long) -> Unit = {},
    entries: List<LibrarySystemsEntry> = library.state.systemsTabEntries(),
) {
    val state = library.state
    val size = rememberJarnDisplay().continuePlaying
    val open = rememberSystemsTabOpen(onOpenSystem, onOpenCollection)
    Column(Modifier.fillMaxSize()) {
        (state.heroFor(size) as? LibraryHero.ContinuePlaying)?.takeIf { LocalLibraryHeaderInPrimary.current }?.let { hero ->
            Box(
                Modifier.padding(
                    start = JarnTheme.space.stageMargin,
                    end = JarnTheme.space.stageMargin,
                    top = JarnTheme.space.focusEdge,
                ),
            ) { LibraryBuiltInHeader(library, hero, size) }
        }
        LibraryShelf(
            items = entries,
            kind = LibraryShelfKind.Systems,
            content = systemsTabShelfContent(open, rememberJarnDisplay().systemNamesVisible, library.source.collections),
            focusedKey = state.focusedSystemsKey,
            onFocused = onFocused,
            modifier = Modifier.weight(1f),
            refocusSignal = library.collectionFocusTake,
            letterJumpEnabled = false,
            geometry = geometry,
        )
    }
}

@Composable
private fun LibrarySystemGrid(
    library: JarnLibraryStore,
    entries: List<LibrarySystemsEntry>,
    geometry: LibraryGridGeometry,
    onFocused: (String) -> Unit,
    onOpen: (LibrarySystemsEntry) -> Unit,
) {
    val state = library.state
    val namesVisible = rememberJarnDisplay().systemNamesVisible && geometry.showTitle
    val aspect = geometry.itemAspect ?: JARN_SYSTEM_TILE_ASPECT
    val focusBorder = rememberSystemFocusBorder()
    LibraryFocusGrid(
        items = entries,
        itemKey = LibrarySystemsEntry::key,
        focusedKey = state.focusedSystemsKey,
        onFocused = onFocused,
        geometry = geometry,
        takeFocusSignal = library.collectionFocusTake,
        header = librarySystemsHeader(library),
        dimNeighbors = !focusBorder,
    ) { entry, modifier ->
        LibrarySystemsGridTile(entry, modifier, geometry, focusBorder, library.source.collections, onOpen) { system, tileModifier ->
            if (namesVisible) {
                JarnSystemTile(
                    title = system.title,
                    subtitle = gameCountText(system.gameCount),
                    onClick = { onOpen(entry) },
                    modifier = tileModifier,
                    focusBorder = focusBorder,
                    aspectRatio = aspect,
                ) { LibrarySystemArt(system, fit = geometry.artFit, artKind = geometry.artKind) }
            } else {
                LibrarySystemCard(
                    system = system,
                    onClick = { onOpen(entry) },
                    modifier = tileModifier,
                    aspectRatio = aspect,
                    artFit = geometry.artFit,
                    artKind = geometry.artKind,
                    focusBorder = focusBorder,
                )
            }
        }
    }
}

/**
 * The card above the systems grid or list, when there is one and the list owns it (see
 * [LocalLibraryHeaderInPrimary]), at the player's Continue Playing size.
 */
@Composable
internal fun librarySystemsHeader(library: JarnLibraryStore): (@Composable () -> Unit)? {
    val size = rememberJarnDisplay().continuePlaying
    return library.state.heroFor(size)?.takeIf { LocalLibraryHeaderInPrimary.current }?.let { hero ->
        { LibraryBuiltInHeader(library, hero, size) }
    }
}

/** A built-in view's header: the slim strip when Compact, otherwise the full card. */
@Composable
private fun LibraryBuiltInHeader(library: JarnLibraryStore, hero: LibraryHero, size: JarnContinuePlaying) {
    if (size == JarnContinuePlaying.Compact && hero is LibraryHero.ContinuePlaying) {
        LibraryContinueStrip(library, hero.game)
    } else {
        LibraryHeroBanner(
            hero = hero,
            onPlay = library::play.takeIf { library.canPlay },
            onFocusChange = { library.heroFocused = it },
        )
    }
}

/** With Continue Playing off nothing can take a pending hero focus, so it is dropped, not kept for later. */
@Composable
private fun LibraryHeroFocusDrop(size: JarnContinuePlaying) {
    val pending = JarnLibrary.heroFocusPending
    LaunchedEffect(size, pending) {
        if (pending && size == JarnContinuePlaying.Off) JarnLibrary.consumeHeroFocus()
    }
}

/** Layouts only have the strip, so Large and Compact both show it there. */
private fun JarnContinuePlaying.forLayouts(): JarnContinuePlaying =
    if (this == JarnContinuePlaying.Off) this else JarnContinuePlaying.Compact

private fun gameShelfContent(library: JarnLibraryStore) = LibraryShelfContent<JarnLibraryGame>(
    itemKey = JarnLibraryGame::id,
    itemTitle = JarnLibraryGame::title,
    onOpen = library::play,
    caption = { playSummary(it.metadata) },
    art = { LibraryCoverArt(it) },
    card = { game, slot ->
        LibraryGameTile(
            game = game,
            onClick = slot.onClick,
            modifier = slot.modifier.fillMaxWidth(),
            slotAspectRatio = slot.aspectRatio,
            artAlpha = slot.artAlpha,
            artFit = slot.artFit,
        )
    },
)

private fun systemsEmptyCopy(hiddenCount: Int) = if (hiddenCount > 0) {
    LibraryEmptyCopy(R.string.jarnfe_library_hidden_systems_title, R.string.jarnfe_library_hidden_systems_message)
} else {
    LibraryEmptyCopy(R.string.jarnfe_library_no_systems_title, R.string.jarnfe_library_no_systems_message)
}

private fun gamesEmptyCopy(hiddenCount: Int) = if (hiddenCount > 0) {
    LibraryEmptyCopy(R.string.jarnfe_library_hidden_games_title, R.string.jarnfe_library_hidden_games_message)
} else {
    LibraryEmptyCopy(R.string.jarnfe_library_no_games_title, R.string.jarnfe_library_no_games_message)
}

@Composable
private fun LibraryHeroBanner(
    hero: LibraryHero,
    onPlay: ((JarnLibraryGame) -> Unit)?,
    onFocusChange: (Boolean) -> Unit,
) {
    DisposableEffect(Unit) { onDispose { onFocusChange(false) } }
    when (hero) {
        is LibraryHero.ContinuePlaying -> ContinuePlayingBanner(hero.game, onPlay != null, onFocusChange)
        is LibraryHero.FocusedSystem -> JarnHeroPanel(
            eyebrow = null,
            title = hero.system.title,
            body = gameCountText(hero.system.gameCount),
            modifier = Modifier.fillMaxWidth().height(HeroHeight),
            titleStyle = JarnTheme.baseType.display,
            art = { LibrarySystemArt(hero.system) },
        )
    }
}

/** A missing file dims the art and says so, and A opens the notice instead of launching. */
@Composable
private fun ContinuePlayingBanner(game: JarnLibraryGame, canPlay: Boolean, onFocusChange: (Boolean) -> Unit) {
    val status = rememberGameFileStatus(game)
    val screen = LocalJarnScreen.current
    val missing = status == JarnGameFileStatus.Missing
    val focus = remember { FocusRequester() }
    var coverWidth by remember(game.artPath) { mutableStateOf(HeroHeight) }
    LaunchedEffect(JarnLibrary.heroFocusPending) {
        if (!JarnLibrary.heroFocusPending) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focus.requestFocus() }
        JarnLibrary.consumeHeroFocus()
    }
    JarnHeroPanel(
        eyebrow = stringResource(R.string.jarnfe_library_continue_playing),
        title = heroTitle(game.title),
        body = if (missing) stringResource(R.string.jarnfe_resume_file_missing) else null,
        bodyStats = if (missing) null else playStats(game.metadata),
        bodySeparator = PLAY_SUMMARY_SEPARATOR,
        modifier = Modifier
            .focusRequester(focus)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .fillMaxWidth()
            .height(HeroHeight),
        onClick = { resumeGame(game, status, screen) }.takeIf { canPlay },
        artEndWidth = coverWidth,
        bodyStyle = resumeStatsStyle(),
        art = {
            Box(Modifier.matchParentSize().alpha(missingArtAlpha(status))) {
                LibraryCoverArt(game, Alignment.CenterEnd, onAspectRatio = { coverWidth = heroCoverWidth(it) })
            }
        },
    )
}

/** How much of the card's right edge a cover of [aspectRatio] takes at the card's height. */
private fun heroCoverWidth(aspectRatio: Float?): Dp = aspectRatio?.let { HeroHeight * it } ?: 0.dp

/** ROM names carry tags like "(USA) (Rev 1)" that don't belong in a headline. */
internal fun heroTitle(title: String): String =
    title.substringBefore(" (").substringBefore(" [").trim().ifEmpty { title }

@Composable
internal fun LibraryGames(
    feed: JarnLibraryFeed<JarnLibraryGame>,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    library: JarnLibraryStore,
    empty: @Composable () -> Unit,
    jump: LibraryJump? = null,
) {
    val display = rememberJarnDisplay()
    val cellMinSize = GameCellMinSize * display.gameTileScale
    val letterJumpEnabled = feed.letterJumpEnabled()
    val letterJumpKey = feed.letterJumpKey()
    val idleMotion = rememberJarnIdleMotionAllowed()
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
            focused = { library.state.focusedGameItem(feed.items, focusedKey) },
            grid = { geometry ->
                LibraryFocusGrid(
                    items = feed.items,
                    itemKey = JarnLibraryGame::id,
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    geometry = geometry,
                    refocusSignal = library.stageRefocus,
                    jump = jump,
                    onLanded = library::landJump,
                    itemTitle = JarnLibraryGame::title,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                    dimNeighbors = !rememberGameFocusBorder(),
                ) { game, modifier ->
                    LibraryGameTile(
                        game = game,
                        onClick = { library.play(game) },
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
                    content = gameShelfContent(library),
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    refocusSignal = library.stageRefocus,
                    jump = jump,
                    onLanded = library::landJump,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                    geometry = geometry,
                )
            },
            list = { geometry ->
                LibraryThemeList(
                    items = feed.items,
                    content = rememberGameListContent(library),
                    geometry = geometry,
                    focusBorder = rememberGameFocusBorder(),
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    refocusSignal = library.stageRefocus,
                    jump = jump,
                    onLanded = library::landJump,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                )
            },
            drum = { geometry ->
                LibraryCardFile(
                    items = feed.items,
                    content = rememberGameCardFileContent(library::play, geometry.itemAspect),
                    focusedKey = focusedKey,
                    onFocused = onFocused,
                    refocusSignal = library.stageRefocus,
                    jump = jump,
                    onLanded = library::landJump,
                    letterJumpEnabled = letterJumpEnabled,
                    titleKey = letterJumpKey,
                    idleMotion = idleMotion.value,
                    behindCount = geometry.behindCount,
                    letterTabs = geometry.letterTabs,
                    drawer = true,
                )
            },
        )
    }
}

@Composable
internal fun LibraryGameList(library: JarnLibraryStore) {
    JarnSystemSlide(library.state.openSystemId) { systemId ->
        LibrarySystemGames(library, systemId)
    }
}

/** Reads [systemId]'s own games, so a list sliding out during a system step keeps its contents. */
@Composable
private fun LibrarySystemGames(library: JarnLibraryStore, systemId: String?) {
    val state = library.state
    val feed = systemId?.let(state.gamesBySystem::get) ?: JarnLibraryFeed()
    val focusedId = systemId?.let(state.focusedGameBySystem::get)
    LibraryGames(
        feed = feed,
        focusedKey = feed.items.firstOrNull { it.id == focusedId }?.id ?: feed.items.firstOrNull()?.id,
        onFocused = { id -> if (library.state.openSystemId == systemId) library.update { focusOpenGame(id) } },
        library = library,
        empty = { LibraryEmptyMessage(gamesEmptyCopy(feed.hiddenCount)) },
        jump = library.jump?.takeIf { it.systemId == systemId && library.state.openSystemId == systemId },
    )
}

@Composable
internal fun LibraryGameListTitle(state: JarnLibraryState) {
    LibraryListTitle(state.openSystem?.title.orEmpty(), state.openGames.items.map { it.id }, state.focusedOpenGame?.id)
}

/** A game list's name between its L1 and R1 caps, with where focus sits in it. */
@Composable
internal fun LibraryListTitle(
    title: String,
    keys: List<String>,
    focusedKey: String?,
    @StringRes positionRes: Int = R.string.jarnfe_library_game_position,
) {
    val colors = JarnTheme.colors
    val position = keys.indexOf(focusedKey)
    Row(
        modifier = Modifier.padding(vertical = JarnTheme.space.lg),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        JarnKeyCap(JarnKey.L1)
        JarnText(title, JarnTheme.baseType.labelStrong, colors.textHigh, maxLines = 1)
        JarnKeyCap(JarnKey.R1)
        if (position >= 0) {
            JarnText(
                text = stringResource(positionRes, position + 1, keys.size),
                style = JarnTheme.type.caption,
                color = colors.textMid,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun gameCountText(count: Int): String =
    pluralStringResource(R.plurals.jarnfe_library_game_count, count, count)

/** Keeps the session and the library in step when a restored game list no longer has a system. */
@Composable
internal fun LibraryOrphanGuard(orphaned: Boolean, onOrphaned: () -> Unit) {
    LaunchedEffect(orphaned) { if (orphaned) onOrphaned() }
}
