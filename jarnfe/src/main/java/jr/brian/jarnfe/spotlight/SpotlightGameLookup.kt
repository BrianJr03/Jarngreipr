package jr.brian.jarnfe.spotlight

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import jr.brian.frontend.library.art.JarnLibraryData
import jr.brian.frontend.library.art.LibraryGame
import jr.brian.frontend.library.art.VisibleList
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.jarnLibraryDataOrNull
import jr.brian.jarnfe.library.toJarnGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File

private const val LOOKUP_CACHE_SIZE = 64
private const val DOT_SLASH = "./"

/**
 * The library game a Canvas pin points at. Pins keep a system and a path, absolute or relative,
 * while the library keys games by source, so the match is by system and path, then file name.
 */
internal fun spotlightLibraryMatch(game: SpotlightItem.Game, games: List<LibraryGame>): LibraryGame? {
    val inSystem = games.filter { it.systemId.equals(game.systemId, ignoreCase = true) }
    val path = game.path.removePrefix(DOT_SLASH)
    inSystem.firstOrNull { it.absolutePath == game.path || it.relativePath.removePrefix(DOT_SLASH) == path }
        ?.let { return it }
    val name = File(path).name
    return inSystem.firstOrNull { File(it.relativePath).name == name }
}

/** A game the library doesn't know still previews, with its pin's own title and art. */
internal fun SpotlightItem.Game.standIn() = JarnLibraryGame(id = key, systemId = systemId, title = title, artPath = artPath)

private object SpotlightGameCache {
    val games = LruCache<String, JarnLibraryGame>(LOOKUP_CACHE_SIZE)
}

/** The library's game for [game], with its play stats, or a stand in. Null while it is looked up. */
@Composable
internal fun rememberSpotlightGame(game: SpotlightItem.Game): JarnLibraryGame? {
    val context = LocalContext.current
    val library = remember(context) { context.jarnLibraryDataOrNull() }
    val resolved by produceState(SpotlightGameCache.games.get(game.key)?.let { game.key to it }, game, library) {
        val found = SpotlightGameCache.games.get(game.key) ?: withContext(Dispatchers.IO) {
            val match = library?.let { runCatching { it.gameFor(game) }.getOrNull() } ?: game.standIn()
            match.also { SpotlightGameCache.games.put(game.key, it) }
        }
        value = game.key to found
    }
    return resolved?.takeIf { it.first == game.key }?.second
}

private suspend fun JarnLibraryData.gameFor(game: SpotlightItem.Game): JarnLibraryGame? {
    val match = spotlightLibraryMatch(game, allGames.first().items) ?: return null
    return withArt(flowOf(VisibleList(listOf(match)))).first().items.firstOrNull()?.toJarnGame()
}
