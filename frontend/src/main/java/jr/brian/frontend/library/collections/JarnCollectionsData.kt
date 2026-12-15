package jr.brian.frontend.library.collections

import jr.brian.frontend.library.art.LibraryGame
import jr.brian.frontend.library.art.LibraryVisibilitySource
import jr.brian.frontend.library.art.VisibleList
import jr.brian.frontend.library.art.gameKey
import jr.brian.frontend.library.art.hides
import jr.brian.frontend.library.art.parseGameKey
import jr.brian.frontend.library.art.toLibraryGame
import jr.brian.frontend.library.db.GameEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [gameCount] counts only games that are in the library and not hidden (or shown here while hidden),
 * never apps. [imagePath] is the card's own image.
 */
data class LibraryCollection(val id: Long, val name: String, val gameCount: Int, val imagePath: String? = null)

/**
 * Collections for `:jarnfe`, with the user's hide rules applied. A member marked shown when hidden is
 * listed in its collection whatever hides it elsewhere, and its hidden state there never changes.
 * Games are named by [LibraryGame.key]. A game found under two sources is listed once.
 */
@Singleton
class JarnCollectionsData @Inject constructor(
    private val repository: CollectionsRepository,
    private val visibilitySource: LibraryVisibilitySource,
) {
    /** In the user's order. */
    val collections: Flow<List<LibraryCollection>> = combine(
        repository.collections,
        repository.presentMembers,
        visibilitySource.visibility(),
    ) { collections, members, visibility ->
        val counts = members
            .filter { it.shownWhenHidden || !visibility.hides(it.systemId, it.absolutePath, it.relativePath) }
            .distinctBy { Triple(it.collectionId, it.systemId, it.relativePath) }
            .groupingBy { it.collectionId }
            .eachCount()
        collections.map { LibraryCollection(it.id, it.name, counts[it.id] ?: 0, it.imagePath) }
    }.distinctUntilChanged()

    /** Every app member, installed or not. Which are installed and shown is up to the caller. */
    val appMembers: Flow<List<CollectionAppMember>> = repository.appMembers
        .map { rows -> rows.map { CollectionAppMember(it.collectionId, it.relativePath, it.shownWhenHidden) } }
        .distinctUntilChanged()

    /** A to Z. [VisibleList.hiddenCount] is how many the hide rules still keep out of this collection. */
    fun games(collectionId: Long): Flow<VisibleList<LibraryGame>> = sorted(collectionId).map { games ->
        VisibleList(games.shown.map { it.toLibraryGame() }, games.hidden.size)
    }.distinctUntilChanged()

    /** A to Z, the games the hide rules keep out of this collection. */
    fun hiddenGames(collectionId: Long): Flow<VisibleList<LibraryGame>> = sorted(collectionId).map { games ->
        VisibleList(games.hidden.map { it.toLibraryGame() })
    }.distinctUntilChanged()

    /** The [LibraryGame.key]s listed here only because they are marked shown when hidden. */
    fun gamesShownWhenHidden(collectionId: Long): Flow<Set<String>> = sorted(collectionId).map { games ->
        games.shownWhenHidden.mapTo(HashSet()) { gameKey(it.sourceId, it.systemId, it.relativePath) }
    }.distinctUntilChanged()

    /** False when the key can't be read or the game isn't in the collection. */
    suspend fun setGameShownWhenHidden(collectionId: Long, gameKey: String, shown: Boolean): Boolean {
        val game = parseGameKey(gameKey) ?: return false
        return repository.setShownWhenHidden(collectionId, game.systemId, game.relativePath, shown)
    }

    /** False when the app isn't in the collection. */
    suspend fun setAppShownWhenHidden(collectionId: Long, packageName: String, shown: Boolean): Boolean =
        repository.setShownWhenHidden(collectionId, COLLECTION_APP_SYSTEM_ID, packageName, shown)

    private fun sorted(collectionId: Long): Flow<SortedGames> = combine(
        repository.games(collectionId),
        visibilitySource.visibility(),
        repository.shownWhenHidden(collectionId),
    ) { games, visibility, marked ->
        val unique = games.onePerPath()
        val (shownHere, stillHidden) = unique.filter { visibility.hides(it) }
            .partition { (it.systemId to it.relativePath) in marked }
        val stillHiddenIds = stillHidden.mapTo(HashSet()) { it.id }
        SortedGames(
            shown = unique.filterNot { it.id in stillHiddenIds },
            hidden = stillHidden,
            shownWhenHidden = shownHere,
        )
    }

    private data class SortedGames(
        val shown: List<GameEntity>,
        val hidden: List<GameEntity>,
        val shownWhenHidden: List<GameEntity>,
    )

    /** The ids of the collections holding [gameKey]. Its size is the game's collection count. */
    fun collectionsOf(gameKey: String): Flow<Set<Long>> {
        val game = parseGameKey(gameKey) ?: return flowOf(emptySet())
        return repository.collectionIdsOf(game.systemId, game.relativePath)
    }

    /** The ids of the collections holding the app [packageName]. */
    fun collectionsOfApp(packageName: String): Flow<Set<Long>> = repository.collectionIdsOfApp(packageName)

    /** False when [packageName] is blank or the collection is gone. */
    suspend fun addApp(collectionId: Long, packageName: String): Boolean = repository.addApp(collectionId, packageName)

    suspend fun removeApp(collectionId: Long, packageName: String): Boolean =
        repository.removeApp(collectionId, packageName)

    suspend fun create(name: String): CollectionNameResult = repository.create(name)

    suspend fun rename(collectionId: Long, name: String): CollectionNameResult =
        repository.rename(collectionId, name)

    suspend fun delete(collectionId: Long): Boolean = repository.delete(collectionId)

    suspend fun move(collectionId: Long, delta: Int): Boolean = repository.move(collectionId, delta)

    /** [uri] is a picked image, copied in. False when it can't be read or the collection is gone. */
    suspend fun setImage(collectionId: Long, uri: String): Boolean = repository.setImage(collectionId, uri)

    suspend fun clearImage(collectionId: Long): Boolean = repository.clearImage(collectionId)

    /** False when the key can't be read or the collection is gone. */
    suspend fun add(collectionId: Long, gameKey: String): Boolean {
        val game = parseGameKey(gameKey) ?: return false
        return repository.addGame(collectionId, game.systemId, game.relativePath)
    }

    suspend fun remove(collectionId: Long, gameKey: String): Boolean {
        val game = parseGameKey(gameKey) ?: return false
        return repository.removeGame(collectionId, game.systemId, game.relativePath)
    }

    private fun List<GameEntity>.onePerPath() = distinctBy { it.systemId to it.relativePath }
}
