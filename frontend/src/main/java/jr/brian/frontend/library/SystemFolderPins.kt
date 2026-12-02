package jr.brian.frontend.library

import jr.brian.frontend.library.db.SourceEntity
import jr.brian.frontend.library.setup.folderName
import jr.brian.frontend.library.setup.sourceLocation
import jr.brian.frontend.library.systems.SystemCatalog

/** Each system that has "only this folder" set, with the sources allowed to hold its games. */
internal fun exclusiveOwners(sources: List<SourceEntity>): Map<String, Set<Long>> =
    sources.filter { it.exclusive && it.systemId != null }
        .groupBy { it.systemId!!.lowercase() }
        .mapValues { (_, owners) -> owners.mapTo(HashSet()) { it.id } }

/** Systems [source] skips because their only folder is another one. */
internal fun onlyFolderExclusions(source: SourceEntity, sources: List<SourceEntity>): Set<String> =
    exclusiveOwners(sources).filterValues { source.id !in it }.keys

/**
 * A folder set to a system under a name a library root does not read as that
 * system. A root around it never finds these games, so it keeps scanning the
 * system's own folder.
 */
internal fun SourceEntity.isRenamedSystemFolder(catalog: SystemCatalog): Boolean {
    val id = systemId ?: return false
    return !catalog.findByFolderAlias(folderName(treeUri))?.id.equals(id, ignoreCase = true)
}

/** Every source at [location], the same folder whether saved as a path or a tree. */
internal fun sourcesAt(location: String, sources: List<SourceEntity>): List<SourceEntity> =
    sources.filter { sourceLocation(it.treeUri) == location }

/** The catalog id for a system saved by id or by one of its folder names. */
fun mappedSystemId(systemName: String, catalog: SystemCatalog): String? =
    (catalog.findById(systemName) ?: catalog.findByFolderAlias(systemName))?.id
