package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import jr.brian.frontend.library.collections.CollectionNameResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * [gameCount] counts the games in the library and the installed apps, after the user's hide rules.
 * [imagePath] replaces the mosaic.
 */
@Immutable
data class JarnCollection(val id: Long, val name: String, val gameCount: Int, val imagePath: String? = null)

/**
 * The user's collections. Games are named by [JarnLibraryGame.id]. Names are
 * trimmed and checked here, so the UI only shows the result. A game whose ROM
 * is missing stays a member but is not listed until it is back. Installed apps are
 * members too, named by package name; an uninstalled app comes back on reinstall.
 */
interface JarnCollectionSource {
    /** In the user's order. */
    fun observeCollections(): Flow<JarnLibraryFeed<JarnCollection>>

    /** A to Z, after the user's hide rules. */
    fun observeCollectionGames(collectionId: Long): Flow<JarnLibraryFeed<JarnLibraryGame>>

    /** Games and installed apps together, A to Z by title (an app's custom name if set), after hide rules. */
    fun observeCollectionItems(collectionId: Long): Flow<JarnLibraryFeed<JarnCollectionItem>>

    /** The ids of the collections holding [gameId], for the picker. Its size is the count. */
    fun observeGameCollections(gameId: String): Flow<Set<Long>>

    suspend fun createCollection(name: String): CollectionNameResult
    suspend fun renameCollection(collectionId: Long, name: String): CollectionNameResult

    /** False when it was already gone. */
    suspend fun deleteCollection(collectionId: Long): Boolean

    /** Moves it [delta] places in the user's order. False when nothing moved. */
    suspend fun moveCollection(collectionId: Long, delta: Int): Boolean

    /** [uri] is a picked image. False when it can't be read or the collection is gone. */
    suspend fun setCollectionImage(collectionId: Long, uri: String): Boolean

    /** Back to the cover mosaic. */
    suspend fun clearCollectionImage(collectionId: Long): Boolean

    /** True when the game is in the collection afterwards. */
    suspend fun addToCollection(collectionId: Long, gameId: String): Boolean

    /** False when the game wasn't in the collection. */
    suspend fun removeFromCollection(collectionId: Long, gameId: String): Boolean

    /** The ids of the collections holding the app [packageName], for the picker. */
    fun observeAppCollections(packageName: String): Flow<Set<Long>>

    /** True when the app is in the collection afterwards. */
    suspend fun addAppToCollection(collectionId: Long, packageName: String): Boolean

    /** False when the app wasn't in the collection. */
    suspend fun removeAppFromCollection(collectionId: Long, packageName: String): Boolean

    /** A to Z, the members the user's hide rules keep out of this collection. */
    fun observeHiddenItems(collectionId: Long): Flow<List<JarnCollectionItem>> = flowOf(emptyList())

    /** The [JarnCollectionItem.key]s listed here only because they are marked shown when hidden. */
    fun observeShownWhenHidden(collectionId: Long): Flow<Set<String>> = flowOf(emptySet())

    /**
     * Lists [member] in this collection while it is hidden elsewhere, or stops that. Its hidden
     * state everywhere else never changes. False when it isn't in the collection.
     */
    suspend fun setShownWhenHidden(collectionId: Long, member: JarnCollectionMember, shown: Boolean): Boolean = false
}

/** Until a real library is connected: no collections, and nothing can be saved. */
object EmptyJarnCollectionSource : JarnCollectionSource {
    override fun observeCollections() = flowOf(JarnLibraryFeed.ready(emptyList<JarnCollection>()))
    override fun observeCollectionGames(collectionId: Long) =
        flowOf(JarnLibraryFeed.ready(emptyList<JarnLibraryGame>()))
    override fun observeCollectionItems(collectionId: Long) =
        flowOf(JarnLibraryFeed.ready(emptyList<JarnCollectionItem>()))
    override fun observeGameCollections(gameId: String) = flowOf(emptySet<Long>())
    override suspend fun createCollection(name: String) = CollectionNameResult.NotFound
    override suspend fun renameCollection(collectionId: Long, name: String) = CollectionNameResult.NotFound
    override suspend fun deleteCollection(collectionId: Long) = false
    override suspend fun moveCollection(collectionId: Long, delta: Int) = false
    override suspend fun setCollectionImage(collectionId: Long, uri: String) = false
    override suspend fun clearCollectionImage(collectionId: Long) = false
    override suspend fun addToCollection(collectionId: Long, gameId: String) = false
    override suspend fun removeFromCollection(collectionId: Long, gameId: String) = false
    override fun observeAppCollections(packageName: String) = flowOf(emptySet<Long>())
    override suspend fun addAppToCollection(collectionId: Long, packageName: String) = false
    override suspend fun removeAppFromCollection(collectionId: Long, packageName: String) = false
}
