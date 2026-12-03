package jr.brian.frontend.library.collections

import android.database.sqlite.SQLiteConstraintException
import jr.brian.frontend.library.db.CollectionDao
import jr.brian.frontend.library.db.CollectionEntity
import jr.brian.frontend.library.db.CollectionGameEntity
import jr.brian.frontend.library.db.CollectionMemberRow
import jr.brian.frontend.library.db.GameEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** A collection with every member, present or not. */
data class CollectionSnapshot(val collection: CollectionEntity, val members: List<CollectionGameEntity>)

/**
 * The user's collections. Games are named by `(systemId, relativePath)`, the
 * key that survives rescans and restores. Reads skip missing and hidden games;
 * the user's hide rules are applied by the caller. Installed apps are members
 * too, under [COLLECTION_APP_SYSTEM_ID] with the package name as the path, and
 * the caller decides which of them are installed.
 */
@Singleton
class CollectionsRepository @Inject constructor(
    private val dao: CollectionDao,
    private val art: CollectionArtStore,
) {
    private val writes = Mutex()

    /** In the user's order. */
    val collections: Flow<List<CollectionEntity>> = dao.observeAll()

    /** One row per member whose game is in the library and not hidden. */
    val presentMembers: Flow<List<CollectionMemberRow>> = dao.observePresentMembers()

    /** A to Z, the same order as Favorites. */
    fun games(collectionId: Long): Flow<List<GameEntity>> = dao.observeGames(collectionId)

    /** The `(systemId, relativePath)` of each member shown in [collectionId] while hidden elsewhere. */
    fun shownWhenHidden(collectionId: Long): Flow<Set<Pair<String, String>>> =
        dao.observeShownWhenHidden(collectionId)
            .map { rows -> rows.mapTo(HashSet()) { it.systemId to it.relativePath } }
            .distinctUntilChanged()

    /** False when the member isn't in the collection. Hidden state elsewhere is never touched. */
    suspend fun setShownWhenHidden(collectionId: Long, systemId: String, relativePath: String, shown: Boolean): Boolean =
        writes.withLock { dao.setShownWhenHidden(collectionId, systemId, relativePath, shown) > 0 }

    /** Every installed app member, installed or not. The package name is the member's path. */
    val appMembers: Flow<List<CollectionGameEntity>> = dao.observeMembersIn(COLLECTION_APP_SYSTEM_ID)

    /** The collections holding this game. Its size is the game's collection count. */
    fun collectionIdsOf(systemId: String, relativePath: String): Flow<Set<Long>> =
        dao.observeCollectionIdsOf(systemId, relativePath).map { it.toSet() }.distinctUntilChanged()

    suspend fun create(name: String): CollectionNameResult = writes.withLock {
        val trimmed = name.trim()
        collectionNameProblem(trimmed, dao.getAll())?.let { return it }
        val row = CollectionEntity(name = trimmed, createdAt = now(), position = dao.nextPosition())
        savedOrDuplicate { dao.insert(row) }
    }

    suspend fun rename(collectionId: Long, name: String): CollectionNameResult = writes.withLock {
        val trimmed = name.trim()
        val existing = dao.getAll()
        if (existing.none { it.id == collectionId }) return CollectionNameResult.NotFound
        collectionNameProblem(trimmed, existing, selfId = collectionId)?.let { return it }
        savedOrDuplicate { dao.rename(collectionId, trimmed).let { collectionId } }
    }

    /** Its members and image go with it. False when it was already gone. */
    suspend fun delete(collectionId: Long): Boolean = writes.withLock {
        val image = dao.getAll().firstOrNull { it.id == collectionId }?.imagePath
        (dao.delete(collectionId) > 0).also { deleted -> if (deleted) art.delete(image) }
    }

    /** Copies [uri] in as the card's image, replacing any before. False when it can't be read. */
    suspend fun setImage(collectionId: Long, uri: String): Boolean {
        val copy = art.import(collectionId, uri) ?: return false
        return replaceImage(collectionId, copy).also { saved -> if (!saved) art.delete(copy) }
    }

    /** Back to the cover mosaic. */
    suspend fun clearImage(collectionId: Long): Boolean = replaceImage(collectionId, null)

    /**
     * A backup's image, kept only when this device still has that file and the collection has no
     * image of its own. Image files are never exported, so this only matters on the same device.
     */
    suspend fun restoreImage(collectionId: Long, path: String?) {
        if (!art.holds(path)) return
        writes.withLock {
            if (dao.getAll().firstOrNull { it.id == collectionId }?.imagePath == null) dao.setImagePath(collectionId, path)
        }
    }

    private suspend fun replaceImage(collectionId: Long, path: String?): Boolean = writes.withLock {
        val previous = dao.getAll().firstOrNull { it.id == collectionId } ?: return false
        dao.setImagePath(collectionId, path)
        if (previous.imagePath != path) art.delete(previous.imagePath)
        true
    }

    /** Moves it [delta] places in the user's order. False when it is gone or already at that end. */
    suspend fun move(collectionId: Long, delta: Int): Boolean = writes.withLock {
        val order = collectionOrderMoved(dao.getAll().map { it.id }, collectionId, delta) ?: return false
        dao.setOrder(order)
        true
    }

    /** True when the game is in the collection afterwards. False when the collection is gone. */
    suspend fun addGame(collectionId: Long, systemId: String, relativePath: String): Boolean =
        writes.withLock {
            try {
                dao.addGame(CollectionGameEntity(collectionId, systemId, relativePath, addedAt = now()))
                true
            } catch (_: SQLiteConstraintException) {
                false
            }
        }

    /** False when the game wasn't in the collection. */
    suspend fun removeGame(collectionId: Long, systemId: String, relativePath: String): Boolean =
        writes.withLock { dao.removeGame(collectionId, systemId, relativePath) > 0 }

    /** True when the app is in the collection afterwards. False when the collection is gone. */
    suspend fun addApp(collectionId: Long, packageName: String): Boolean =
        packageName.isNotBlank() && addGame(collectionId, COLLECTION_APP_SYSTEM_ID, packageName)

    /** False when the app wasn't in the collection. */
    suspend fun removeApp(collectionId: Long, packageName: String): Boolean =
        removeGame(collectionId, COLLECTION_APP_SYSTEM_ID, packageName)

    fun collectionIdsOfApp(packageName: String): Flow<Set<Long>> =
        collectionIdsOf(COLLECTION_APP_SYSTEM_ID, packageName)

    /** Every collection and member, missing ROMs and uninstalled apps included, in the user's order. */
    suspend fun snapshot(): List<CollectionSnapshot> {
        val members = dao.getAllMembers().groupBy { it.collectionId }
        return dao.getAll().map { CollectionSnapshot(it, members[it.id].orEmpty()) }
    }

    /** The NOCASE index backs up the check above, for a write from outside this repository. */
    private inline fun savedOrDuplicate(write: () -> Long): CollectionNameResult = try {
        CollectionNameResult.Saved(write())
    } catch (_: SQLiteConstraintException) {
        CollectionNameResult.Duplicate
    }

    private fun now() = System.currentTimeMillis()
}
