package jr.brian.jarnfe.canvas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import jr.brian.home.canvas.model.CanvasItem
import jr.brian.jarnfe.spotlight.DeckFocusSource
import jr.brian.jarnfe.spotlight.PublishDeckFocus
import jr.brian.jarnfe.spotlight.spotlightItemFor

/** Hands the focused tile to Spotlight. [focusedTile] is null while focus is off the board. */
@Composable
internal fun PublishCanvasSpotlight(page: JarnCanvasPage?, focusedTile: CanvasItem?) {
    val item = remember(page, focusedTile) { spotlightItemFor(focusedTile, page) }
    PublishDeckFocus(DeckFocusSource.Canvas, item)
}
