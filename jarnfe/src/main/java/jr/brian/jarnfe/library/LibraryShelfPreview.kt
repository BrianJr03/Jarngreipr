package jr.brian.jarnfe.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PREVIEW_SHELF_ITEMS = SHELF_NEIGHBORS * 2 + 1

/**
 * A still shelf at the real sizes and dimming, for the Settings preview. It never takes focus or
 * input. [items] may be empty, in which case [art] draws placeholders for null. The centered card
 * shrinks to stay within [maxCardHeight] when one is given, and a theme passes its own [geometry],
 * whose item box is sized against [maxCardHeight] as the shelf height. [card] draws one item; without
 * it [art] sits on a card. With [focusFirst] the first item is the centered one and the rest wrap
 * round it, as the shelf shows a list focused on its first item.
 */
@Composable
internal fun <T : Any> LibraryShelfPreview(
    items: List<T>,
    kind: LibraryShelfKind,
    description: (T?) -> String,
    maxCardHeight: Dp = Dp.Unspecified,
    geometry: LibraryShelfGeometry = kind.geometry,
    focusFirst: Boolean = false,
    card: (@Composable (T?, LibraryShelfSlotCard) -> Unit)? = null,
    art: @Composable BoxScope.(T?) -> Unit,
) {
    val window = if (focusFirst) previewShelfAroundFirst(items) else items.take(PREVIEW_SHELF_ITEMS)
    val shown: List<T?> = window.ifEmpty { List(PREVIEW_SHELF_ITEMS) { null } }
    val center = (shown.size - 1) / 2
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fullWidth = maxWidth * geometry.widthFraction
        val aspect = if (maxCardHeight.isSpecified) {
            geometry.cardAspect(maxWidth.value, maxCardHeight.value, narrow = false)
        } else {
            geometry.aspectRatio
        }
        val cardWidth = if (maxCardHeight.isSpecified) minOf(fullWidth, maxCardHeight * aspect) else fullWidth
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val cardPx = with(LocalDensity.current) { cardWidth.toPx() }
        Box(Modifier.fillMaxWidth().height(cardWidth / aspect)) {
            shown.forEachIndexed { index, item ->
                val distance = index - center
                val x = shelfSlotX(distance, widthPx, geometry, cardPx).roundToInt()
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .offset { IntOffset(x, 0) }
                        .zIndex((SHELF_COMPOSED_REACH - abs(distance)).toFloat())
                        .graphicsLayer {
                            scaleX = shelfSlotScale(distance, geometry)
                            scaleY = scaleX
                            alpha = shelfSlotVisibility(shelfSlotAlpha(distance))
                        }
                        .width(cardWidth),
                ) {
                    val slot = LibraryShelfSlotCard(
                        aspectRatio = aspect,
                        modifier = Modifier.focusProperties { canFocus = false },
                        onClick = {},
                        description = description(item),
                        artAlpha = { shelfArtAlpha(shelfSlotAlpha(distance)) },
                    )
                    if (card != null) card(item, slot) else LibraryShelfCard(slot) { art(item) }
                }
            }
        }
    }
}

/** Up to [PREVIEW_SHELF_ITEMS] of [items], the first one in the middle and the rest wrapping round it. */
internal fun <T> previewShelfAroundFirst(items: List<T>): List<T> {
    val count = minOf(items.size, PREVIEW_SHELF_ITEMS)
    val before = (count - 1) / 2
    return (0 until count).map { items[Math.floorMod(it - before, items.size)] }
}
