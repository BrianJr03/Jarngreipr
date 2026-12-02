package jr.brian.jarnfe.canvas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import jr.brian.home.canvas.model.CanvasItem
import jr.brian.jarnfe.spotlight.DeckFocusSource
import jr.brian.jarnfe.spotlight.PublishDeckFocus
import jr.brian.jarnfe.spotlight.SpotlightItem
import jr.brian.jarnfe.spotlight.spotlightItemFor
import jr.brian.jarnfe.spotlight.toSpotlightItem

/**
 * What an open folder has focused, so the Canvas tab stays Spotlight's only writer. Null while no
 * folder is open. Main thread only.
 */
internal object CanvasFolderSpotlight {
    var item by mutableStateOf<SpotlightItem?>(null)
        private set

    fun show(next: SpotlightItem) {
        if (item != next) item = next
    }

    fun close() {
        item = null
    }
}

/** An open folder wins over the board's tile, even with nothing focused in it. */
internal fun canvasSpotlightItem(folderItem: SpotlightItem?, page: JarnCanvasPage?, focusedTile: CanvasItem?) =
    folderItem ?: spotlightItemFor(focusedTile, page)

/** Hands the focused tile to Spotlight. [focusedTile] is null while focus is off the board. */
@Composable
internal fun PublishCanvasSpotlight(page: JarnCanvasPage?, focusedTile: CanvasItem?) {
    val folderItem = CanvasFolderSpotlight.item
    val item = remember(folderItem, page, focusedTile) { canvasSpotlightItem(folderItem, page, focusedTile) }
    PublishDeckFocus(DeckFocusSource.Canvas, item)
}

/** Hands the app focused in an open folder to the Canvas tab's Spotlight. */
@Composable
internal fun PublishFolderSpotlight(focusedApp: JarnCanvasApp?) {
    val item = focusedApp?.toSpotlightItem() ?: SpotlightItem.None
    SideEffect { CanvasFolderSpotlight.show(item) }
    DisposableEffect(Unit) { onDispose { CanvasFolderSpotlight.close() } }
}
