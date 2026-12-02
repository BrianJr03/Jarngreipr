package jr.brian.jarnfe.library

import androidx.compose.runtime.Immutable
import jr.brian.frontend.library.collections.CollectionNameResult
import kotlinx.coroutines.flow.Flow

/** What the collection picker adds and removes: a game from the library or an installed app. */
@Immutable
sealed interface JarnCollectionMember {
    /** Stable per member, for remembering picker state. */
    val key: String

    @Immutable
    data class Game(val gameId: String) : JarnCollectionMember {
        override val key: String get() = gameId
    }

    @Immutable
    data class App(val packageName: String) : JarnCollectionMember {
        override val key: String get() = jarnCollectionAppKey(packageName)
    }
}

/** The item's own member, so the picker and Remove work the same from a tile. */
internal val JarnCollectionItem.member: JarnCollectionMember
    get() = when (this) {
        is JarnCollectionItem.Game -> JarnCollectionMember.Game(game.id)
        is JarnCollectionItem.App -> JarnCollectionMember.App(app.packageName)
    }

/** The ids of the collections holding [member]. */
internal fun JarnCollectionSource.observeCollectionsOf(member: JarnCollectionMember): Flow<Set<Long>> =
    when (member) {
        is JarnCollectionMember.Game -> observeGameCollections(member.gameId)
        is JarnCollectionMember.App -> observeAppCollections(member.packageName)
    }

/** True when [member] is in the collection afterwards. */
internal suspend fun JarnCollectionSource.add(collectionId: Long, member: JarnCollectionMember): Boolean =
    when (member) {
        is JarnCollectionMember.Game -> addToCollection(collectionId, member.gameId)
        is JarnCollectionMember.App -> addAppToCollection(collectionId, member.packageName)
    }

/** False when [member] wasn't in the collection. */
internal suspend fun JarnCollectionSource.remove(collectionId: Long, member: JarnCollectionMember): Boolean =
    when (member) {
        is JarnCollectionMember.Game -> removeFromCollection(collectionId, member.gameId)
        is JarnCollectionMember.App -> removeAppFromCollection(collectionId, member.packageName)
    }

/** A new collection starts with [member] in it, so one press of Done does both. */
internal suspend fun JarnCollectionSource.createWith(name: String, member: JarnCollectionMember): CollectionNameResult {
    val result = createCollection(name)
    if (result is CollectionNameResult.Saved) add(result.collectionId, member)
    return result
}

/** Adds [member] when it is missing from [collectionId], or takes it out when it is there. */
internal suspend fun JarnCollectionSource.toggle(
    collectionId: Long,
    member: JarnCollectionMember,
    isMember: Boolean,
): Boolean = if (isMember) remove(collectionId, member) else add(collectionId, member)
