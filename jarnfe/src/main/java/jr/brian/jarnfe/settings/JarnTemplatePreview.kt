package jr.brian.jarnfe.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeView
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.JarnLibrarySystem
import jr.brian.jarnfe.library.LibraryCoverArt
import jr.brian.jarnfe.library.LibraryGameTile
import jr.brian.jarnfe.library.LibraryShelfCard
import jr.brian.jarnfe.library.LibraryShelfKind
import jr.brian.jarnfe.library.LibraryShelfSlotCard
import jr.brian.jarnfe.library.LibraryShelfPreview
import jr.brian.jarnfe.library.LibrarySystemArt
import jr.brian.jarnfe.library.LibrarySystemCard
import jr.brian.jarnfe.library.LibraryCardFilePreview
import jr.brian.jarnfe.library.drawnAs
import jr.brian.jarnfe.library.libraryDrumGeometry
import jr.brian.jarnfe.library.rememberGameCardFileContent
import jr.brian.jarnfe.library.rememberSystemCardFileContent
import jr.brian.jarnfe.library.libraryShelfGeometry
import jr.brian.jarnfe.themekit.FocusedItem
import jr.brian.jarnfe.themekit.JarnThemeDecorView
import jr.brian.jarnfe.themekit.ThemeInsets
import jr.brian.jarnfe.themes.JarnThemeEntry

/** Roughly the top bar over the browse stage, so the frame keeps the stage's proportions. */
private val StageTopBar = 80.dp
private const val PREVIEW_GRID_MAX_ROWS = 3

/**
 * What a template preview draws: the first games with their systems, and the systems starting from
 * the first game's one, so the systems view focuses the same system the games view shows.
 */
internal class JarnTemplatePreviewItems(systems: List<JarnLibrarySystem>, val games: List<JarnLibraryGame>) {
    val systems: List<JarnLibrarySystem> = systems.startingAt(systems.indexOfFirst { it.id == games.firstOrNull()?.systemId })

    fun focused(view: ThemeView): FocusedItem = when (view) {
        ThemeView.Systems -> systems.firstOrNull()?.let(FocusedItem::System) ?: FocusedItem.None
        ThemeView.Games -> games.firstOrNull()
            ?.let { game -> FocusedItem.Game(game, systems.firstOrNull { it.id == game.systemId }) }
            ?: FocusedItem.None
    }
}

private fun <T> List<T>.startingAt(index: Int): List<T> = if (index <= 0) this else drop(index) + take(index)

/**
 * [entry]'s [view] drawn as the browse stage would, scaled down into a frame at most
 * [maxFrameHeight] tall. Its decor layers follow the first item, and nothing in it takes focus.
 */
@Composable
internal fun JarnTemplatePreview(
    entry: JarnThemeEntry,
    view: ThemeView,
    items: JarnTemplatePreviewItems,
    maxFrameHeight: Dp,
) {
    val spec = entry.viewSpec(view) ?: return
    val configuration = LocalConfiguration.current
    val stageWidth = configuration.screenWidthDp.dp
    val stageHeight = configuration.screenHeightDp.dp - StageTopBar - JarnTheme.space.hintBarHeight
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth / stageWidth, maxFrameHeight / stageHeight)
        Box(
            Modifier
                .size(stageWidth * scale, stageHeight * scale)
                .clip(JarnTheme.radius.smShape)
                .background(JarnTheme.colors.bg)
                .focusProperties { canFocus = false },
        ) {
            Box(
                Modifier
                    .requiredSize(stageWidth, stageHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                JarnThemeDecorView(
                    view = spec,
                    focused = items.focused(view),
                    primary = { PreviewPrimary(spec.primary, entry, view, items) },
                    themeDir = entry.themeDir,
                    insets = ThemeInsets(),
                )
            }
        }
    }
}

@Composable
private fun PreviewPrimary(primary: ThemePrimary, entry: JarnThemeEntry, view: ThemeView, items: JarnTemplatePreviewItems) {
    when (primary) {
        is ThemePrimary.Shelf -> PreviewTemplateShelf(primary, entry, view, items)
        is ThemePrimary.Grid -> PreviewTemplateGrid(primary, view, items)
        is ThemePrimary.List -> PreviewTemplateList(primary, view, items)
        is ThemePrimary.Drum -> PreviewTemplateDrum(primary, entry, view, items)
        is ThemePrimary.Lanes -> PreviewPrimary(primary.drawnAs(), entry, view, items)
    }
}

/** The real card file, still, when there are items to show; the stand-in until then. */
@Composable
private fun PreviewTemplateDrum(primary: ThemePrimary.Drum, entry: JarnThemeEntry, view: ThemeView, items: JarnTemplatePreviewItems) {
    val geometry = libraryDrumGeometry(primary)
    when {
        view == ThemeView.Games && items.games.isNotEmpty() ->
            LibraryCardFilePreview(items.games, rememberGameCardFileContent(NoOpen, geometry.itemAspect), geometry)
        view == ThemeView.Systems && items.systems.isNotEmpty() ->
            LibraryCardFilePreview(items.systems, rememberSystemCardFileContent(NoOpen, geometry.itemAspect), geometry)
        else -> PreviewPrimary(primary.drawnAs(), entry, view, items)
    }
}

private val NoOpen: (Any) -> Unit = {}

@Composable
private fun PreviewTemplateShelf(primary: ThemePrimary.Shelf, entry: JarnThemeEntry, view: ThemeView, items: JarnTemplatePreviewItems) {
    val kind = if (view == ThemeView.Systems) LibraryShelfKind.Systems else LibraryShelfKind.Games
    val geometry = libraryShelfGeometry(primary, kind, entry.theme.pinsFor(view).shelf)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (view == ThemeView.Systems) {
            val placeholder = stringResource(R.string.jarnfe_settings_preview_system)
            LibraryShelfPreview(items.systems, kind, { it?.title ?: placeholder }, maxHeight, geometry, focusFirst = true) { system ->
                system?.let { LibrarySystemArt(it) }
            }
        } else {
            val placeholder = stringResource(R.string.jarnfe_settings_preview_game)
            LibraryShelfPreview(
                items = items.games,
                kind = kind,
                description = { it?.title ?: placeholder },
                maxCardHeight = maxHeight,
                geometry = geometry,
                focusFirst = true,
                art ={ game -> game?.let { LibraryCoverArt(it) } },
                card = { game, slot -> PreviewShelfGame(game, slot) },
            )
        }
    }
}

/** A game takes its cover's own shape in the slot, as on the real shelf; a placeholder keeps the card. */
@Composable
private fun PreviewShelfGame(game: JarnLibraryGame?, slot: LibraryShelfSlotCard) {
    if (game == null) {
        LibraryShelfCard(slot) {}
    } else {
        LibraryGameTile(game, slot.onClick, slot.modifier.fillMaxWidth(), slot.aspectRatio, slot.artAlpha)
    }
}

@Composable
private fun PreviewTemplateGrid(primary: ThemePrimary.Grid, view: ThemeView, items: JarnTemplatePreviewItems) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = maxWidth * primary.spacing
        val columns = primary.columns.coerceAtLeast(1)
        val cellHeight = previewGridCellHeight(maxWidth.value, columns, primary.itemAspect, gap.value).dp
        val rows = previewGridRows(maxHeight.value, cellHeight.value, gap.value)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(rows) { row ->
                Row(Modifier.height(cellHeight), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(columns) { column ->
                        PreviewGridCell(view, items, row * columns + column, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewGridCell(view: ThemeView, items: JarnTemplatePreviewItems, index: Int, modifier: Modifier) {
    val noFocus = modifier.focusProperties { canFocus = false }
    when (view) {
        ThemeView.Systems -> items.systems.getOrNull(index)
            ?.let { LibrarySystemCard(it, onClick = {}, modifier = noFocus) }
            ?: Box(noFocus.background(JarnTheme.colors.surface, JarnTheme.tileShape))
        ThemeView.Games -> items.games.getOrNull(index)
            ?.let { LibraryGameTile(it, onClick = {}, modifier = noFocus) }
            ?: Box(noFocus.background(JarnTheme.colors.surface, JarnTheme.tileShape))
    }
}

@Composable
private fun PreviewTemplateList(primary: ThemePrimary.List, view: ThemeView, items: JarnTemplatePreviewItems) {
    val titles = when (view) {
        ThemeView.Systems -> items.systems.map { it.title }
        ThemeView.Games -> items.games.map { it.title }
    }.take(primary.rows)
    Column(Modifier.fillMaxSize()) {
        titles.forEachIndexed { index, title ->
            val focused = index == 0
            val rowModifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .then(if (focused) Modifier.background(JarnTheme.colors.raised, JarnTheme.radius.smShape) else Modifier)
                .padding(horizontal = JarnTheme.space.md)
            Box(rowModifier, contentAlignment = Alignment.CenterStart) {
                JarnText(title, JarnTheme.type.label, if (focused) JarnTheme.colors.textHigh else JarnTheme.colors.textMid, maxLines = 1)
            }
        }
        repeat(primary.rows - titles.size) { Box(Modifier.weight(1f)) }
    }
}

/** A preview cell's height: the width a cell gets across [columns], over its [aspect]. */
internal fun previewGridCellHeight(width: Float, columns: Int, aspect: Float, gap: Float): Float =
    ((width - gap * (columns - 1)) / columns).coerceAtLeast(0f) / aspect.coerceAtLeast(0.1f)

/**
 * The whole rows a preview grid draws, at most [PREVIEW_GRID_MAX_ROWS] and at least one. Only rows
 * that fit are drawn, so a row never squeezes into the one above it.
 */
internal fun previewGridRows(height: Float, cellHeight: Float, gap: Float): Int {
    if (cellHeight <= 0f) return 1
    val fit = ((height + gap) / (cellHeight + gap)).toInt()
    return fit.coerceIn(1, PREVIEW_GRID_MAX_ROWS)
}
