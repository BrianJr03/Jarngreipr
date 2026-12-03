package jr.brian.jarnfe.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import jr.brian.core.ui.theme.JarnColors
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.JarnThemeSketchKind
import jr.brian.jarnfe.themes.toReadableJarnColors

private const val GRID_COLUMNS = 4
private const val GRID_ROWS = 2
private const val COVER_GRID_COLUMNS = 3
private const val LIST_ROWS = 4
private const val RAIL_LINES = 3
private const val SHELF_NEIGHBOR_WEIGHT = 0.6f
private const val SHELF_NEIGHBOR_HEIGHT = 0.7f
private const val BIG_ART_WEIGHT = 2.2f
private const val SIDE_PANEL_WEIGHT = 0.8f
private const val LIST_WEIGHT = 1.2f
private const val RAIL_LINE_WIDTH = 0.7f
private const val STACK_SPINES_EACH_SIDE = 3
private const val STACK_SPINE_WEIGHT = 0.22f
private const val STACK_SPINE_HEIGHT = 0.85f
private const val LANES_CLOSED_ABOVE = 1
private const val LANES_CLOSED_BELOW = 2
private const val LANE_OPEN_WEIGHT = 2.6f
private const val LANE_ITEMS = 5
private const val CARD_FILE_BEHIND = 3
private const val CARD_FILE_FRONT_WEIGHT = 3f
private const val CARD_FILE_INSET_STEP = 0.06f

/** The colors a layout's sketch uses: its own when it has them, else the player's. */
@Composable
internal fun JarnThemeEntry.sketchColors(): JarnColors =
    theme.spec.tokens.colors.takeIf { ownColors }?.toReadableJarnColors() ?: JarnTheme.colors

/**
 * A small picture of [entry]'s own layout, ignoring any per-view override. It uses the colors the
 * layout would show, so one that follows the Look recolors with it.
 */
@Composable
internal fun JarnThemeSketch(entry: JarnThemeEntry, modifier: Modifier = Modifier) {
    val colors = entry.sketchColors()
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(JarnTheme.radius.smShape)
            .background(colors.bg)
            .padding(JarnTheme.space.sm),
    ) {
        when (entry.sketchKind) {
            JarnThemeSketchKind.Grid -> GridSketch(colors, GRID_COLUMNS, Modifier.fillMaxSize())
            JarnThemeSketchKind.Carousel -> ShelfSketch(colors, Modifier.fillMaxSize())
            JarnThemeSketchKind.List -> ListSketch(colors, Modifier.fillMaxSize())
            JarnThemeSketchKind.BigShelf -> BigShelfSketch(colors)
            JarnThemeSketchKind.CoverGrid -> CoverGridSketch(colors)
            JarnThemeSketchKind.ListWithArt -> ListWithArtSketch(colors)
            JarnThemeSketchKind.Stacks -> StacksSketch(colors)
            JarnThemeSketchKind.Lanes -> LanesSketch(colors)
            JarnThemeSketchKind.CardFile -> CardFileSketch(colors)
        }
    }
}

@Composable
private fun BigShelfSketch(colors: JarnColors) {
    SketchColumn(Modifier.fillMaxSize()) {
        SketchPanel(colors, Modifier.fillMaxWidth().weight(BIG_ART_WEIGHT))
        SketchRow(Modifier.fillMaxWidth().weight(1f)) {
            repeat(GRID_COLUMNS + 1) { index ->
                SketchItem(colors, focused = index == 1, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun CoverGridSketch(colors: JarnColors) {
    SketchRow(Modifier.fillMaxSize()) {
        GridSketch(colors, COVER_GRID_COLUMNS, Modifier.weight(1f).fillMaxHeight())
        RailSketch(colors, Modifier.weight(SIDE_PANEL_WEIGHT).fillMaxHeight())
    }
}

@Composable
private fun ListWithArtSketch(colors: JarnColors) {
    SketchRow(Modifier.fillMaxSize()) {
        ListSketch(colors, Modifier.weight(LIST_WEIGHT).fillMaxHeight())
        SketchPanel(colors, Modifier.weight(1f).fillMaxHeight())
    }
}

/** Narrow spines either side of one cover facing out. */
@Composable
private fun StacksSketch(colors: JarnColors) {
    SketchRow(Modifier.fillMaxSize()) {
        repeat(STACK_SPINES_EACH_SIDE) { SketchSpine(colors) }
        SketchItem(colors, focused = true, Modifier.weight(1f).fillMaxHeight())
        repeat(STACK_SPINES_EACH_SIDE) { SketchSpine(colors) }
    }
}

@Composable
private fun RowScope.SketchSpine(colors: JarnColors) {
    SketchItem(colors, focused = false, Modifier.weight(STACK_SPINE_WEIGHT).fillMaxHeight(STACK_SPINE_HEIGHT))
}

/** Closed lanes as thin bars around the open one, which shows its row of games. */
@Composable
private fun LanesSketch(colors: JarnColors) {
    SketchColumn(Modifier.fillMaxSize()) {
        repeat(LANES_CLOSED_ABOVE) { SketchItem(colors, focused = false, Modifier.fillMaxWidth().weight(1f)) }
        SketchRow(Modifier.fillMaxWidth().weight(LANE_OPEN_WEIGHT)) {
            repeat(LANE_ITEMS) { index ->
                SketchItem(colors, focused = index == 1, Modifier.weight(1f).fillMaxHeight())
            }
        }
        repeat(LANES_CLOSED_BELOW) { SketchItem(colors, focused = false, Modifier.fillMaxWidth().weight(1f)) }
    }
}

/** Card tops stacked behind the front card, each a little narrower, beside a details rail. */
@Composable
private fun CardFileSketch(colors: JarnColors) {
    SketchRow(Modifier.fillMaxSize()) {
        SketchColumn(Modifier.weight(LIST_WEIGHT).fillMaxHeight()) {
            repeat(CARD_FILE_BEHIND) { index ->
                val width = 1f - (CARD_FILE_BEHIND - index) * CARD_FILE_INSET_STEP
                SketchItem(colors, focused = false, Modifier.fillMaxWidth(width).weight(1f).align(Alignment.CenterHorizontally))
            }
            SketchItem(colors, focused = true, Modifier.fillMaxWidth().weight(CARD_FILE_FRONT_WEIGHT))
        }
        RailSketch(colors, Modifier.weight(SIDE_PANEL_WEIGHT).fillMaxHeight())
    }
}

@Composable
private fun GridSketch(colors: JarnColors, columns: Int, modifier: Modifier) {
    SketchColumn(modifier) {
        repeat(GRID_ROWS) { row ->
            SketchRow(Modifier.fillMaxWidth().weight(1f)) {
                repeat(columns) { column ->
                    SketchItem(colors, focused = row == 0 && column == 0, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun ShelfSketch(colors: JarnColors, modifier: Modifier) {
    SketchRow(modifier) {
        SketchItem(colors, focused = false, Modifier.weight(SHELF_NEIGHBOR_WEIGHT).fillMaxHeight(SHELF_NEIGHBOR_HEIGHT))
        SketchItem(colors, focused = true, Modifier.weight(1f).fillMaxHeight())
        SketchItem(colors, focused = false, Modifier.weight(SHELF_NEIGHBOR_WEIGHT).fillMaxHeight(SHELF_NEIGHBOR_HEIGHT))
    }
}

@Composable
private fun ListSketch(colors: JarnColors, modifier: Modifier) {
    SketchColumn(modifier) {
        repeat(LIST_ROWS) { index ->
            SketchItem(colors, focused = index == 0, Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** A details rail: a panel with a few text lines. */
@Composable
private fun RailSketch(colors: JarnColors, modifier: Modifier) {
    Column(
        modifier = modifier
            .background(colors.surface, JarnTheme.radius.smShape)
            .padding(JarnTheme.space.xs),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
    ) {
        repeat(RAIL_LINES) { index ->
            val width = if (index == 0) 1f else RAIL_LINE_WIDTH
            Box(Modifier.fillMaxWidth(width).weight(1f).background(colors.textLow, JarnTheme.radius.smShape))
        }
    }
}

@Composable
private fun SketchPanel(colors: JarnColors, modifier: Modifier) {
    Box(modifier.background(colors.raised, JarnTheme.radius.smShape))
}

@Composable
private fun SketchRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun SketchColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs), content = content)
}

@Composable
private fun SketchItem(colors: JarnColors, focused: Boolean, modifier: Modifier) {
    Box(modifier.background(if (focused) colors.accent else colors.surface, JarnTheme.radius.smShape))
}
