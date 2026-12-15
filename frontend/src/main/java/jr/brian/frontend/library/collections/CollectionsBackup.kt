package jr.brian.frontend.library.collections

import android.util.Log
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CollectionsBackup"

/** [shownWhenHidden] lists the member in its collection while it is hidden elsewhere. */
data class BackedUpCollectionMember(val systemId: String, val relativePath: String, val shownWhenHidden: Boolean = false)

data class BackedUpCollection(
    val name: String,
    val position: Int,
    val members: List<BackedUpCollectionMember>,
    val imagePath: String? = null,
)

/**
 * Saves and restores collections. A restore only adds: a collection whose name matches one here,
 * ignoring case, gets the backup's members, and the rest are made in the backup's order after
 * this device's own. Nothing here is renamed, reordered or removed. Members need no pending step,
 * since they are keyed by system and path with no tie to a scanned game, and show once a scan
 * finds the ROM. An app member comes back the same way and is listed once the app is installed.
 * A card image is only named, never exported, so it comes back on the same device. A member's
 * shown-when-hidden mark is only ever turned on by a restore, never off.
 */
@Singleton
class CollectionsBackup @Inject constructor(private val repository: CollectionsRepository) {

    /** Null when collections could not be read, so a restore leaves the device's alone. */
    suspend fun export(): List<BackedUpCollection>? = guarded(fallback = null) {
        repository.snapshot().map { snapshot ->
            BackedUpCollection(
                name = snapshot.collection.name,
                position = snapshot.collection.position,
                members = snapshot.members
                    .sortedBy { it.addedAt }
                    .map { BackedUpCollectionMember(it.systemId, it.relativePath, it.shownWhenHidden) },
                imagePath = snapshot.collection.imagePath,
            )
        }
    }

    /** An empty list adds nothing. A failure never fails the wider import. */
    suspend fun restore(collections: List<BackedUpCollection>) {
        guarded(fallback = Unit) {
            val existing = repository.snapshot().map { it.collection }
            collections.sortedBy { it.position }.forEach { backup ->
                val id = existing.firstOrNull { it.name.equals(backup.name.trim(), ignoreCase = true) }?.id
                    ?: created(backup.name)
                    ?: return@forEach
                backup.members
                    .filter { it.systemId.isNotBlank() && it.relativePath.isNotBlank() }
                    .forEach { member ->
                        repository.addGame(id, member.systemId, member.relativePath)
                        if (member.shownWhenHidden) {
                            repository.setShownWhenHidden(id, member.systemId, member.relativePath, shown = true)
                        }
                    }
                repository.restoreImage(id, backup.imagePath)
            }
        }
    }

    /** Null for a name this device can't save, such as a blank one from a hand-edited backup. */
    private suspend fun created(name: String): Long? = when (val result = repository.create(name)) {
        is CollectionNameResult.Saved -> result.collectionId
        else -> {
            Log.w(TAG, "Skipped a backed up collection: $result")
            null
        }
    }

    private suspend fun <T> guarded(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Collections backup step failed", e)
        fallback
    }
}
