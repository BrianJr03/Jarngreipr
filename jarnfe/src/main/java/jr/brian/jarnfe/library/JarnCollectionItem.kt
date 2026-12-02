package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import jr.brian.jarnfe.dock.JarnDockApp

/** One entry in a collection: a game from the library or an installed app. */
@Immutable
sealed interface JarnCollectionItem {
    /** Unique across both kinds, for list keys and focus. */
    val key: String
    val title: String

    @Immutable
    data class Game(val game: JarnLibraryGame) : JarnCollectionItem {
        override val key: String get() = game.id
        override val title: String get() = game.title
    }

    /** [app]'s label is its custom name when the user set one. */
    @Immutable
    data class App(val app: JarnDockApp) : JarnCollectionItem {
        override val key: String get() = jarnCollectionAppKey(app.packageName)
        override val title: String get() = app.label
    }
}

private const val APP_KEY_PREFIX = "app:"

internal fun jarnCollectionAppKey(packageName: String): String = APP_KEY_PREFIX + packageName

private val ItemOrder = compareBy<JarnCollectionItem, String>(String.CASE_INSENSITIVE_ORDER) { it.title }

/** Games and apps together A to Z by title. Games keep their own order on a tie. */
internal fun jarnCollectionItems(games: List<JarnLibraryGame>, apps: List<JarnDockApp>): List<JarnCollectionItem> =
    (games.map { JarnCollectionItem.Game(it) } + apps.map { JarnCollectionItem.App(it) }).sortedWith(ItemOrder)
