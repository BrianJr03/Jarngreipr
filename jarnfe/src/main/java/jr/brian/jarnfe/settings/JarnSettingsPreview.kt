package jr.brian.jarnfe.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeView
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.library.JarnGameTile
import jr.brian.core.ui.library.JarnSystemTile
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.JarnAppIcon
import jr.brian.jarnfe.apps.JarnAppNameLabel
import jr.brian.jarnfe.apps.jarnAppIconSize
import jr.brian.jarnfe.apps.jarnAppSections
import jr.brian.jarnfe.apps.jarnAppsDataOrNull
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.session.JarnSession
import jr.brian.jarnfe.session.SettingsSection
import jr.brian.jarnfe.session.StageRoute
import jr.brian.jarnfe.library.GameCellMinSize
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.JarnLibrarySystem
import jr.brian.jarnfe.library.LibraryBrowseSwitch
import jr.brian.jarnfe.library.LibraryCoverArt
import jr.brian.jarnfe.library.LibraryShelfKind
import jr.brian.jarnfe.library.LibraryShelfPreview
import jr.brian.jarnfe.library.LibrarySystemCard
import jr.brian.jarnfe.library.LibrarySystemArt
import jr.brian.jarnfe.library.SystemCellMinSize
import jr.brian.jarnfe.library.gameCountText
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.themes.JarnEsdePreviewFit
import jr.brian.jarnfe.themes.JarnEsdePreviewLoading
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.JarnThemeCopyScriptView
import jr.brian.jarnfe.themes.JarnThemeKind
import jr.brian.jarnfe.themes.rememberJarnActiveTheme

private const val PREVIEW_TILE_COUNT = 8

/** Two shelves, the heading and the gaps fit in what is left above the hint bar. */
private const val SHELF_CARD_HEIGHT_FRACTION = 0.3f

/** A template's scaled stage frame, two of which fit the same space as two shelves. */
private const val FRAME_HEIGHT_FRACTION = 0.36f
private val PreviewAppTileWidth = 88.dp
private val PreviewAppIconSize = 48.dp

/** True while Settings is open. Its layout previews stop showing the moment it closes. */
internal fun settingsOpen(): Boolean = JarnSession.state.stageRoute == StageRoute.Settings

/**
 * Real tiles at the saved sizes. They can't take focus, so the preview never traps the controller.
 * Each shelf's card is capped so both shelves stay above the hint bar.
 */
@Composable
internal fun JarnSettingsPreview(modifier: Modifier = Modifier.fillMaxSize()) {
    if (JarnThemeCopyScriptView.open && JarnSession.state.settingsOnDeck) {
        JarnThemeCopyScriptStage(modifier)
        return
    }
    val hintsVisible = rememberJarnDisplay().hintsVisible
    BoxWithConstraints(modifier) {
        val hintBar = if (hintsVisible) JarnTheme.space.hintBarHeight else 0.dp
        JarnSettingsPreviewContent(availableHeight = maxHeight - hintBar)
    }
}

@Composable
private fun JarnSettingsPreviewContent(availableHeight: Dp) {
    val shelfCardCap = availableHeight * SHELF_CARD_HEIGHT_FRACTION
    val frameCap = availableHeight * FRAME_HEIGHT_FRACTION
    val display = rememberJarnDisplay()
    val theme = rememberJarnActiveTheme()
    val state = JarnLibrary.state
    val games = (state.recent.items + state.favorites.items).distinctBy { it.id }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = JarnTheme.space.stageMargin, vertical = JarnTheme.space.focusEdge),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
    ) {
        JarnSettingsPreviewHeading()
        if (JarnSession.state.settingsSection == SettingsSection.Apps) {
            PreviewAppRow()
        } else {
            val templateItems = JarnTemplatePreviewItems(state.systems.items, games)
            PreviewView(theme.systems, ThemeView.Systems, templateItems, frameCap) {
                LibraryBrowseSwitch(
                    view = theme.systems.browseView(ThemeView.Systems),
                    grid = {
                        PreviewSystemRow(state.systems.items, SystemCellMinSize * display.systemTileScale, display.systemNamesVisible)
                    },
                    shelf = { PreviewSystemShelf(state.systems.items, shelfCardCap) },
                )
            }
            PreviewView(theme.games, ThemeView.Games, templateItems, frameCap) {
                LibraryBrowseSwitch(
                    view = theme.games.browseView(ThemeView.Games),
                    grid = { PreviewGameRow(games, GameCellMinSize * display.gameTileScale) },
                    shelf = { PreviewGameShelf(games, shelfCardCap) },
                )
            }
            if (JarnSession.state.settingsSection == SettingsSection.Display) {
                PreviewPageTransition(display.pageTransition)
            }
        }
    }
}

/** A template or import draws its own stage; the built-ins keep Jarn's own preview rows. */
@Composable
private fun PreviewView(
    entry: JarnThemeEntry,
    view: ThemeView,
    items: JarnTemplatePreviewItems,
    frameCap: Dp,
    builtIn: @Composable () -> Unit,
) {
    if (entry.kind == JarnThemeKind.BuiltIn) builtIn() else JarnTemplatePreview(entry, view, items, frameCap)
}

@Composable
private fun PreviewAppRow() {
    val context = LocalContext.current
    val data = remember(context) { context.jarnAppsDataOrNull() } ?: return
    val snapshot by remember(data) { data.snapshot }.collectAsState(initial = null)
    val labelSize = rememberJarnLauncherPrefs().appLabelSize
    val namesVisible = rememberJarnDisplay().appNamesVisible
    val apps = remember(snapshot) {
        snapshot?.let { jarnAppSections(it) }?.let { it.pinned + it.all }.orEmpty().take(PREVIEW_TILE_COUNT)
    }
    JarnText(
        text = stringResource(R.string.jarnfe_settings_preview_apps),
        style = JarnTheme.type.caption,
        color = JarnTheme.colors.textMid,
        maxLines = 1,
    )
    PreviewRow {
        apps.forEach { app -> PreviewAppTile(app, labelSize, namesVisible) }
    }
}

@Composable
private fun PreviewAppTile(app: JarnDockApp, labelSize: Int, nameVisible: Boolean) {
    Column(
        modifier = Modifier.width(PreviewAppTileWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
    ) {
        val iconSize = jarnAppIconSize(PreviewAppIconSize, nameVisible)
        JarnAppIcon(app.icon, app.iconPath, app.iconVersion, Modifier.size(iconSize))
        if (nameVisible) JarnAppNameLabel(app.label, labelSize)
    }
}

/** The title and hint, with the previewed ES-DE theme's fit on the right while there is one. */
@Composable
internal fun JarnSettingsPreviewHeading() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PreviewHeadingText(Modifier.weight(1f))
        JarnEsdePreviewFit.fit?.let { EsdeThemeFitSummary(it) }
    }
}

@Composable
private fun PreviewHeadingText(modifier: Modifier) {
    Column(modifier) {
        JarnText(
            text = stringResource(R.string.jarnfe_settings_preview_title),
            style = JarnTheme.type.labelStrong,
            color = JarnTheme.colors.textHigh,
            maxLines = 1,
        )
        val loading = JarnEsdePreviewLoading.name
        JarnText(
            text = loading?.let { stringResource(R.string.jarnfe_esde_preview_loading, it) }
                ?: stringResource(R.string.jarnfe_settings_preview_hint),
            style = JarnTheme.type.caption,
            color = JarnTheme.colors.textMid,
            maxLines = 1,
        )
    }
}

@Composable
private fun PreviewRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState(), enabled = false),
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.md),
    ) { content() }
}

@Composable
private fun PreviewSystemRow(systems: List<JarnLibrarySystem>, tileWidth: Dp, namesVisible: Boolean) {
    val tileModifier = Modifier.width(tileWidth).focusProperties { canFocus = false }
    PreviewRow {
        if (!namesVisible) {
            previewSystems(systems).forEach { system -> LibrarySystemCard(system, onClick = {}, modifier = tileModifier) }
        } else if (systems.isEmpty()) {
            repeat(PREVIEW_TILE_COUNT) {
                JarnSystemTile(
                    title = stringResource(R.string.jarnfe_settings_preview_system),
                    subtitle = null,
                    onClick = {},
                    modifier = tileModifier,
                    art = {},
                )
            }
        } else {
            systems.take(PREVIEW_TILE_COUNT).forEach { system ->
                JarnSystemTile(
                    title = system.title,
                    subtitle = gameCountText(system.gameCount),
                    onClick = {},
                    modifier = tileModifier,
                ) { LibrarySystemArt(system) }
            }
        }
    }
}

/** The real systems, or stand-ins named "System" when the library is still empty. */
@Composable
private fun previewSystems(systems: List<JarnLibrarySystem>): List<JarnLibrarySystem> {
    val placeholder = stringResource(R.string.jarnfe_settings_preview_system)
    return systems.take(PREVIEW_TILE_COUNT).ifEmpty {
        List(PREVIEW_TILE_COUNT) { JarnLibrarySystem(id = "preview$it", title = placeholder, gameCount = 0) }
    }
}

@Composable
private fun PreviewSystemShelf(systems: List<JarnLibrarySystem>, maxCardHeight: Dp) {
    val placeholder = stringResource(R.string.jarnfe_settings_preview_system)
    LibraryShelfPreview(
        items = systems,
        kind = LibraryShelfKind.Systems,
        description = { it?.title ?: placeholder },
        maxCardHeight = maxCardHeight,
    ) { system -> system?.let { LibrarySystemArt(it) } }
}

@Composable
private fun PreviewGameShelf(games: List<JarnLibraryGame>, maxCardHeight: Dp) {
    val placeholder = stringResource(R.string.jarnfe_settings_preview_game)
    LibraryShelfPreview(
        items = games,
        kind = LibraryShelfKind.Games,
        description = { it?.title ?: placeholder },
        maxCardHeight = maxCardHeight,
    ) { game -> game?.let { LibraryCoverArt(it) } }
}

@Composable
private fun PreviewGameRow(games: List<JarnLibraryGame>, tileWidth: Dp) {
    val tileModifier = Modifier.width(tileWidth).focusProperties { canFocus = false }
    PreviewRow {
        if (games.isEmpty()) {
            repeat(PREVIEW_TILE_COUNT) {
                JarnGameTile(
                    title = stringResource(R.string.jarnfe_settings_preview_game),
                    onClick = {},
                    modifier = tileModifier,
                    art = {},
                )
            }
        } else {
            games.take(PREVIEW_TILE_COUNT).forEach { game ->
                JarnGameTile(
                    title = game.title,
                    onClick = {},
                    modifier = tileModifier,
                ) { LibraryCoverArt(game) }
            }
        }
    }
}
