package jr.brian.jarnfe.library

import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.frontend.library.collections.collectionNameProblem
import jr.brian.frontend.library.collections.collectionOrderMoved
import jr.brian.frontend.library.db.CollectionEntity
import jr.brian.jarnfe.dock.JarnDockApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * In-memory collections with the real name rules. [games] is the library the members are looked up
 * in, and [apps] the installed apps the user hasn't hidden.
 */
class FakeJarnCollectionSource(
    private val games: List<JarnLibraryGame> = emptyList(),
    private val apps: List<JarnDockApp> = emptyList(),
) : JarnCollectionSource {
    private val names = MutableStateFlow<List<CollectionEntity>>(emptyList())
    private val members = MutableStateFlow<Map<Long, Set<String>>>(emptyMap())
    private val appMembers = MutableStateFlow<Map<Long, Set<String>>>(emptyMap())
    private val images = MutableStateFlow<Map<Long, String>>(emptyMap())
    private var nextId = 1L

    override fun observeCollections(): Flow<JarnLibraryFeed<JarnCollection>> =
        combine(names, members, appMembers, images) { list, byId, appsById, imageById ->
            val present = games.mapTo(HashSet()) { it.id }
            val installed = apps.mapTo(HashSet()) { it.packageName }
            JarnLibraryFeed.ready(
                list.map {
                    val count = byId[it.id].orEmpty().count(present::contains) +
                        appsById[it.id].orEmpty().count(installed::contains)
                    JarnCollection(it.id, it.name, count, imageById[it.id])
                },
            )
        }

    override fun observeCollectionItems(collectionId: Long): Flow<JarnLibraryFeed<JarnCollectionItem>> =
        combine(members, appMembers) { byId, appsById ->
            val ids = byId[collectionId].orEmpty()
            val packages = appsById[collectionId].orEmpty()
            JarnLibraryFeed.ready(
                jarnCollectionItems(
                    games.filter { it.id in ids }.sortedBy { it.title.lowercase() },
                    apps.filter { it.packageName in packages },
                ),
            )
        }

    override fun observeAppCollections(packageName: String): Flow<Set<Long>> =
        appMembers.map { byId -> byId.filterValues { packageName in it }.keys }

    override suspend fun addAppToCollection(collectionId: Long, packageName: String): Boolean {
        if (names.value.none { it.id == collectionId }) return false
        appMembers.value += collectionId to (appMembers.value[collectionId].orEmpty() + packageName)
        return true
    }

    override suspend fun removeAppFromCollection(collectionId: Long, packageName: String): Boolean {
        val current = appMembers.value[collectionId].orEmpty()
        if (packageName !in current) return false
        appMembers.value += collectionId to (current - packageName)
        return true
    }

    override fun observeCollectionGames(collectionId: Long): Flow<JarnLibraryFeed<JarnLibraryGame>> =
        members.map { byId ->
            val ids = byId[collectionId].orEmpty()
            JarnLibraryFeed.ready(games.filter { it.id in ids }.sortedBy { it.title.lowercase() })
        }

    override fun observeGameCollections(gameId: String): Flow<Set<Long>> =
        members.map { byId -> byId.filterValues { gameId in it }.keys }

    override suspend fun createCollection(name: String): CollectionNameResult {
        val trimmed = name.trim()
        collectionNameProblem(trimmed, names.value)?.let { return it }
        val id = nextId++
        names.value += CollectionEntity(id = id, name = trimmed, createdAt = 0L, position = id.toInt())
        return CollectionNameResult.Saved(id)
    }

    override suspend fun renameCollection(collectionId: Long, name: String): CollectionNameResult {
        val trimmed = name.trim()
        if (names.value.none { it.id == collectionId }) return CollectionNameResult.NotFound
        collectionNameProblem(trimmed, names.value, collectionId)?.let { return it }
        names.value = names.value.map { if (it.id == collectionId) it.copy(name = trimmed) else it }
        return CollectionNameResult.Saved(collectionId)
    }

    override suspend fun deleteCollection(collectionId: Long): Boolean {
        if (names.value.none { it.id == collectionId }) return false
        names.value = names.value.filterNot { it.id == collectionId }
        members.value -= collectionId
        appMembers.value -= collectionId
        images.value -= collectionId
        return true
    }

    override suspend fun moveCollection(collectionId: Long, delta: Int): Boolean {
        val order = collectionOrderMoved(names.value.map { it.id }, collectionId, delta) ?: return false
        names.value = order.map { id -> names.value.first { it.id == id } }
        return true
    }

    override suspend fun setCollectionImage(collectionId: Long, uri: String): Boolean {
        if (names.value.none { it.id == collectionId }) return false
        images.value += collectionId to uri
        return true
    }

    override suspend fun clearCollectionImage(collectionId: Long): Boolean {
        if (names.value.none { it.id == collectionId }) return false
        images.value -= collectionId
        return true
    }

    override suspend fun addToCollection(collectionId: Long, gameId: String): Boolean {
        if (names.value.none { it.id == collectionId }) return false
        members.value += collectionId to (members.value[collectionId].orEmpty() + gameId)
        return true
    }

    override suspend fun removeFromCollection(collectionId: Long, gameId: String): Boolean {
        val current = members.value[collectionId].orEmpty()
        if (gameId !in current) return false
        members.value += collectionId to (current - gameId)
        return true
    }
}
