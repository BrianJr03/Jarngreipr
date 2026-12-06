package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeListColors
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.focus.JarnFocusStyle
import jr.brian.core.ui.focus.jarnFocusGlideItem
import jr.brian.core.ui.focus.jarnInteractive
import jr.brian.core.ui.focus.rememberJarnFocusGlide
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themekit.FocusedItem
import jr.brian.jarnfe.themekit.asString
import jr.brian.jarnfe.themekit.resolveThemeText
import jr.brian.jarnfe.themekit.style
import jr.brian.jarnfe.themekit.textAlign

/** A row never gets shorter than its lines need, so a theme asking for many rows on a short box shows fewer. */
internal val LibraryListOneLineMin = 32.dp
internal val LibraryListTwoLineMin = 44.dp

/**
 * How a theme's list lays out: [rows] rows fill the box, their text sits at [align],
 * [secondary] adds a second line read from each row's own item, and [colors] are the theme's own
 * (see [libraryListRowColors]).
 */
internal data class LibraryListGeometry(
    val rows: Int,
    val align: ThemeAlign = ThemeAlign.Start,
    val secondary: ThemeText? = null,
    val colors: ThemeListColors? = null,
    val rowStyle: ThemeTextRole = ThemeTextRole.LabelStrong,
)

internal fun libraryListGeometry(primary: ThemePrimary.List) = LibraryListGeometry(
    rows = primary.rows.coerceAtLeast(1),
    align = primary.align,
    secondary = primary.secondary,
    colors = primary.colors,
    rowStyle = primary.rowStyle ?: ThemeTextRole.LabelStrong,
)

/** [boxHeight] split into the theme's rows, after the list's own top and bottom padding. */
internal fun libraryListRowHeight(boxHeight: Dp, padding: Dp, spacing: Dp, geometry: LibraryListGeometry): Dp {
    val min = if (geometry.secondary != null) LibraryListTwoLineMin else LibraryListOneLineMin
    val usable = boxHeight - padding * 2 - spacing * (geometry.rows - 1)
    return maxOf(usable / geometry.rows, min)
}

/**
 * What a theme list shows for one item. [itemFocus] is the item as a theme binding sees it, so the
 * secondary line reads the same fields the decor layers do. [itemLeading] is an optional mark
 * before the title, drawn in the title's color.
 */
internal class LibraryListContent<T>(
    val itemKey: (T) -> String,
    val itemTitle: (T) -> String,
    val itemFocus: (T) -> FocusedItem,
    val onOpen: (T) -> Unit,
    val itemModifier: (T) -> Modifier = { Modifier },
    val itemLeading: (T) -> (@Composable (Color) -> Unit)? = { null },
)

/**
 * A theme's text list: one item per row, on [LibraryFocusGrid] with a single column, so D-pad
 * movement, focus restore, jumps and the letter jump work exactly as they do in the grid. With
 * [focusBorder] off no ring glides between rows and the focused row fills with the theme's bar, or
 * Jarn's accent when the theme has none.
 */
@Composable
internal fun <T : Any> LibraryThemeList(
    items: List<T>,
    content: LibraryListContent<T>,
    geometry: LibraryListGeometry,
    focusedKey: String?,
    onFocused: (String) -> Unit,
    modifier: Modifier = Modifier,
    refocusSignal: Int = 0,
    header: (@Composable () -> Unit)? = null,
    jump: LibraryJump? = null,
    onLanded: (String) -> Unit = {},
    letterJumpEnabled: Boolean = true,
    titleKey: (String) -> String = { it },
    focusBorder: Boolean = true,
) {
    val spacing = JarnTheme.space.xs
    val glide = rememberJarnFocusGlide(JarnTheme.radius.smShape).takeIf { focusBorder }
    val jarnColors = JarnTheme.colors
    val rowColors = remember(geometry.colors, jarnColors, focusBorder) {
        libraryListRowColors(geometry.colors, jarnColors).let { if (focusBorder) it else it.withFocusFill(jarnColors) }
    }
    BoxWithConstraints(modifier) {
        val rowHeight = libraryListRowHeight(maxHeight, JarnTheme.space.focusEdge, spacing, geometry)
        LibraryFocusGrid(
            items = items,
            itemKey = content.itemKey,
            focusedKey = focusedKey,
            onFocused = onFocused,
            geometry = LibraryGridGeometry(cellMinSize = maxWidth, rowSpacing = spacing, columns = 1),
            refocusSignal = refocusSignal,
            header = header,
            jump = jump,
            onLanded = onLanded,
            itemTitle = content.itemTitle,
            letterJumpEnabled = letterJumpEnabled,
            titleKey = titleKey,
            focusGlide = glide,
        ) { item, itemModifier ->
            LibraryThemeListRow(
                title = content.itemTitle(item),
                secondary = geometry.secondary?.let { resolveThemeText(it, content.itemFocus(item)) }?.asString(),
                align = geometry.align,
                titleStyle = geometry.rowStyle.style(),
                onClick = { content.onOpen(item) },
                modifier = itemModifier.then(content.itemModifier(item)).jarnFocusGlideItem(glide).height(rowHeight),
                focusStyle = JarnFocusStyle.Glide,
                colors = rowColors,
                leading = content.itemLeading(item),
            )
        }
    }
}

/**
 * One list row: the item's name and an optional second line, aligned as the theme asks. In a theme
 * list its ring glides from row to row (see [rememberJarnFocusGlide]); a theme with a selector bar
 * also fills the focused row with it.
 */
@Composable
internal fun LibraryThemeListRow(
    title: String,
    secondary: String?,
    align: ThemeAlign,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = JarnTheme.type.labelStrong,
    focusStyle: JarnFocusStyle = JarnFocusStyle.Ring,
    colors: LibraryListRowColors = LibraryListRowColors(JarnTheme.colors.textHigh, JarnTheme.colors.textMid),
    leading: (@Composable (Color) -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val filled = colors.focusFill != null && source.collectIsFocusedAsState().value
    val shape = JarnTheme.radius.smShape
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(colors.focusFill?.takeIf { filled }?.let { Modifier.background(it, shape) } ?: Modifier)
            .jarnInteractive(JarnTheme.radius.smShape, source, focusStyle = focusStyle, onClick = onClick)
            .padding(horizontal = JarnTheme.space.md),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = align.horizontal,
    ) {
        val titleColor = if (filled) colors.focusTitle else colors.title
        val secondaryColor = if (filled) colors.focusSecondary else colors.secondary
        LibraryThemeListTitle(title, titleStyle, titleColor, align, leading)
        secondary?.let { JarnText(it, JarnTheme.type.caption, secondaryColor, maxLines = 1, textAlign = align.textAlign) }
    }
}

@Composable
private fun LibraryThemeListTitle(
    title: String,
    style: TextStyle,
    color: Color,
    align: ThemeAlign,
    leading: (@Composable (Color) -> Unit)?,
) {
    if (leading == null) {
        JarnText(title, style, color, maxLines = 1, textAlign = align.textAlign)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(JarnTheme.space.xs), verticalAlignment = Alignment.CenterVertically) {
        leading(color)
        JarnText(title, style, color, maxLines = 1, textAlign = align.textAlign)
    }
}

private val ThemeAlign.horizontal: Alignment.Horizontal
    get() = when (this) {
        ThemeAlign.Start -> Alignment.Start
        ThemeAlign.Center -> Alignment.CenterHorizontally
        ThemeAlign.End -> Alignment.End
    }
