package jr.brian.jarnfe.spotlight

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import jr.brian.home.canvas.model.CanvasItem
import jr.brian.jarnfe.canvas.JarnCanvasApp
import jr.brian.jarnfe.canvas.JarnCanvasPage
import jr.brian.jarnfe.canvas.JarnCanvasRom
import jr.brian.jarnfe.dock.JarnDockApp

/** What Spotlight previews for the item focused on the Deck. Focus itself is never saved. */
sealed interface SpotlightItem {
    /** Nothing to preview: empty space, a widget, a feed or a photo. */
    data object None : SpotlightItem

    @Immutable
    data class App(
        val packageName: String,
        val label: String,
        val icon: Drawable? = null,
        val iconPath: String? = null,
        val iconVersion: Long = 0L,
    ) : SpotlightItem

    /** [systemId] and [path] find the game in the library. [key] is the Canvas pin key. */
    @Immutable
    data class Game(
        val key: String,
        val title: String,
        val systemId: String,
        val path: String,
        val artPath: String? = null,
    ) : SpotlightItem
}

internal fun JarnCanvasApp.toSpotlightItem() = SpotlightItem.App(packageName, label, icon, iconPath, iconVersion)

/** For the Deck's Apps tab, which lists dock apps. */
internal fun JarnDockApp.toSpotlightItem() = SpotlightItem.App(packageName, label, icon, iconPath, iconVersion)

internal fun JarnCanvasRom.toSpotlightItem() = SpotlightItem.Game(key, title, systemName, path, artPath)

/** A tile whose app or game is missing from [page] previews nothing. Widgets are out of v1. */
internal fun spotlightItemFor(item: CanvasItem?, page: JarnCanvasPage?): SpotlightItem = when (item) {
    is CanvasItem.AppItem -> page?.apps?.get(item.packageName)?.toSpotlightItem()
    is CanvasItem.RomItem -> page?.roms?.get(item.romKey)?.toSpotlightItem()
    else -> null
} ?: SpotlightItem.None

/** Hidden apps are never previewed, wherever they were focused. */
internal fun SpotlightItem.withoutHidden(isHidden: (String) -> Boolean): SpotlightItem =
    if (this is SpotlightItem.App && isHidden(packageName)) SpotlightItem.None else this
