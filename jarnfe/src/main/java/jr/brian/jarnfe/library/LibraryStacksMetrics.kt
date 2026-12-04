package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import kotlin.math.roundToInt

/**
 * The shelf's sizes in pixels for one box. [unitPx] is one design unit, [anchorUnits] where the
 * focused item's middle sits, and [before] and [after] how many spines fit each side of it.
 */
internal class StacksMetrics(
    val unitPx: Float,
    val widthPx: Int,
    val heightPx: Int,
    val topPx: Float,
    val tabPx: Float,
    val anchorUnits: Float,
    val before: Int,
    val after: Int,
    val shape: StacksShape,
    private val density: Float,
) {
    fun dp(units: Float): Dp = (units * unitPx / density).dp
    fun px(units: Float): Float = units * unitPx

    val itemWidthPx: Int get() = px(STACKS_COVER).roundToInt()
    val itemHeightPx: Int get() = (tabPx + px(STACKS_COVER_HEIGHT)).roundToInt()
    val coverHeightPx: Int get() = px(STACKS_COVER_HEIGHT).roundToInt()
    val tabRoom: Dp get() = (tabPx / density).dp
    val coverBottomPx: Float get() = topPx + tabPx + px(STACKS_COVER_HEIGHT)
    val coverBottom: Dp get() = (coverBottomPx / density).dp
    val captionTop: Dp get() = coverBottom + dp(STACKS_CAPTION_GAP)
    val captionStart: Dp get() = ((px(anchorUnits) - px(STACKS_COVER) / 2) / density).dp
    val captionWidth: Dp get() = ((widthPx - px(anchorUnits) + px(STACKS_COVER) / 2) / density).dp

    /** A swipe steps once per spine dragged past. */
    val stepPx: Float get() = px(shape.pitch)
}

/** The room kept under the covers: the caption's lines, or just enough for the focus border. */
internal fun stacksReserveDp(showsCaption: Boolean): Float =
    if (showsCaption) SHELF_TWO_LINE_CAPTION else STACKS_NO_CAPTION_DP

@Composable
internal fun rememberStacksMetrics(
    width: Dp,
    height: Dp,
    showsCaption: Boolean,
    shape: StacksShape,
    letterTabs: Boolean,
    density: Density,
): StacksMetrics {
    val top = JarnTheme.space.focusEdge
    val margin = JarnTheme.space.stageMargin
    return remember(width, height, showsCaption, shape, letterTabs, density, top, margin) {
        with(density) {
            val widthPx = width.toPx()
            val tab = stacksTabRoomDp(letterTabs).dp.toPx()
            val fit = stacksFit(
                width = widthPx,
                height = height.toPx(),
                top = top.toPx(),
                reserve = stacksReserveDp(showsCaption).dp.toPx(),
                margin = margin.toPx(),
                minSpine = STACKS_MIN_SPINE_DP.dp.toPx(),
                shape = shape,
                tab = tab,
                withCaption = showsCaption,
            )
            StacksMetrics(
                unitPx = fit.unit,
                widthPx = widthPx.roundToInt(),
                heightPx = height.roundToPx(),
                topPx = top.toPx(),
                tabPx = tab,
                anchorUnits = fit.anchor,
                before = fit.before,
                after = fit.after,
                shape = fit.shape,
                density = this.density,
            )
        }
    }
}
