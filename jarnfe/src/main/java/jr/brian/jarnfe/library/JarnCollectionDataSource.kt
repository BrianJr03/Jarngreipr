package jr.brian.jarnfe.library

import jr.brian.frontend.library.art.JarnLibraryData
import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.jarnfe.apps.JarnAppsSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Bridges the shared library's collections to the Library screens. */
internal class JarnCollectionDataSource(
    private val data: JarnLibraryData,
    installedApps: Flow<JarnAppsSnapshot>? = null,
) : JarnCollectionSource {
    private val collections = data.collections
    private val apps = JarnCollectionApps(collections.appMembers, installedApps)

    override fun observeCollections(): Flow<JarnLibraryFeed<JarnCollection>> =
        combine(collections.collections, apps.counts) { list, appCounts ->
            JarnLibraryFeed.ready(
                list.map { JarnCollection(it.id, it.name, it.gameCount + (appCounts[it.id] ?: 0), it.imagePath) },
            )
        }

    override fun observeCollectionGames(collectionId: Long): Flow<JarnLibraryFeed<JarnLibraryGame>> =
        data.withArt(collections.games(collectionId)).map { list ->
            JarnLibraryFeed.ready(list.items.map { it.toJarnGame() }, list.hiddenCount)
        }

    override fun observeCollectionItems(collectionId: Long): Flow<JarnLibraryFeed<JarnCollectionItem>> =
        combine(observeCollectionGames(collectionId), apps.shown(collectionId)) { games, shown ->
            JarnLibraryFeed.ready(jarnCollectionItems(games.items, shown.apps), games.hiddenCount + shown.hiddenCount)
        }

    override fun observeHiddenItems(collectionId: Long): Flow<List<JarnCollectionItem>> =
        combine(data.withArt(collections.hiddenGames(collectionId)), apps.shown(collectionId)) { games, shown ->
            jarnCollectionItems(games.items.map { it.toJarnGame() }, shown.hidden)
        }

    override fun observeShownWhenHidden(collectionId: Long): Flow<Set<String>> =
        combine(collections.gamesShownWhenHidden(collectionId), apps.shown(collectionId)) { gameIds, shown ->
            gameIds + shown.shownWhenHidden.map(::jarnCollectionAppKey)
        }

    override suspend fun setShownWhenHidden(collectionId: Long, member: JarnCollectionMember, shown: Boolean): Boolean =
        when (member) {
            is JarnCollectionMember.Game -> collections.setGameShownWhenHidden(collectionId, member.gameId, shown)
            is JarnCollectionMember.App -> collections.setAppShownWhenHidden(collectionId, member.packageName, shown)
        }

    override fun observeGameCollections(gameId: String): Flow<Set<Long>> = collections.collectionsOf(gameId)

    override suspend fun createCollection(name: String): CollectionNameResult = collections.create(name)

    override suspend fun renameCollection(collectionId: Long, name: String): CollectionNameResult =
        collections.rename(collectionId, name)

    override suspend fun deleteCollection(collectionId: Long): Boolean = collections.delete(collectionId)

    override suspend fun moveCollection(collectionId: Long, delta: Int): Boolean =
        collections.move(collectionId, delta)

    override suspend fun setCollectionImage(collectionId: Long, uri: String): Boolean =
        collections.setImage(collectionId, uri)

    override suspend fun clearCollectionImage(collectionId: Long): Boolean = collections.clearImage(collectionId)

    override suspend fun addToCollection(collectionId: Long, gameId: String): Boolean =
        collections.add(collectionId, gameId)

    override suspend fun removeFromCollection(collectionId: Long, gameId: String): Boolean =
        collections.remove(collectionId, gameId)

    override fun observeAppCollections(packageName: String): Flow<Set<Long>> =
        collections.collectionsOfApp(packageName)

    override suspend fun addAppToCollection(collectionId: Long, packageName: String): Boolean =
        collections.addApp(collectionId, packageName)

    override suspend fun removeAppFromCollection(collectionId: Long, packageName: String): Boolean =
        collections.removeApp(collectionId, packageName)
}
