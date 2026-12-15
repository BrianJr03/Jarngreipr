package jr.brian.frontend.library.migrate

import android.util.Log
import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.frontend.library.collections.CollectionsRepository
import jr.brian.frontend.library.db.GameDao
import jr.brian.frontend.library.db.SourceDao
import jr.brian.frontend.library.setup.EsdeRomsFolderFinder
import jr.brian.frontend.library.setup.sourceLocation
import jr.brian.frontend.library.systems.SystemCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "EsdeCollectionImport"
private const val COLLECTIONS_DIR = "collections"

/**
 * What a collections import did, for the ES-DE import summary.
 *
 * @property collectionsFound ES-DE custom collections read, each now a Jarn collection.
 * @property collectionsCreated of those, the ones Jarn didn't have by that name yet.
 * @property gamesMatched collection lines that matched a game in the library.
 * @property gamesAdded of those, the ones not already in the Jarn collection.
 * @property gamesNotFound collection lines with no game in the library, or no known system.
 */
data class EsdeCollectionImportResult(
    val collectionsFound: Int = 0,
    val collectionsCreated: Int = 0,
    val gamesMatched: Int = 0,
    val gamesAdded: Int = 0,
    val gamesNotFound: Int = 0,
) {
    fun logLine(): String =
        "ES-DE collection import: $collectionsFound collections, $collectionsCreated created, " +
            "$gamesMatched matched, $gamesAdded added, $gamesNotFound not found"
}

/** One `custom-<name>.cfg` to bring over. */
internal data class EsdeCollectionSource(val name: String, val file: File)

/** The custom collections in [esdeDirs], A to Z. The first ES-DE folder with a name wins. */
internal fun esdeCollectionSources(esdeDirs: List<File>): List<EsdeCollectionSource> {
    val byName = LinkedHashMap<String, EsdeCollectionSource>()
    for (dir in esdeDirs) {
        val files = runCatching { File(dir, COLLECTIONS_DIR).listFiles() }.getOrNull().orEmpty()
        for (file in files.filter { it.isFile }.sortedBy { it.name }) {
            val name = esdeCollectionName(file.name) ?: continue
            byName.putIfAbsent(name.lowercase(), EsdeCollectionSource(name, file))
        }
    }
    return byName.values.sortedBy { it.name.lowercase() }
}

/**
 * Brings ES-DE's custom collections over as Jarn collections. Only adds: a collection Jarn already
 * has by that name, ignoring case, gains the games it is missing, and nothing is renamed or removed.
 * Running it again adds nothing new. Lines whose game isn't in the library are counted, not kept, so
 * a re-import after a scan picks them up. ES-DE's files are only read.
 */
@Singleton
class EsdeCollectionImport @Inject constructor(
    private val esdeFolders: EsdeRomsFolderFinder,
    private val sourceDao: SourceDao,
    private val gameDao: GameDao,
    private val catalog: SystemCatalog,
    private val collections: CollectionsRepository,
) {
    /** Run it only from an ES-DE import the user starts, never from app start or a scan. */
    suspend fun run(): EsdeCollectionImportResult = withContext(Dispatchers.IO) {
        val sources = esdeCollectionSources(runCatching { esdeFolders.esdeFolders() }.getOrDefault(emptyList()))
        if (sources.isEmpty()) return@withContext EsdeCollectionImportResult()
        val romDir = runCatching { esdeFolders.find()?.path }.getOrNull()
        importFrom(sources, romDir)
    }

    internal suspend fun importFrom(
        sources: List<EsdeCollectionSource>,
        romDir: String?,
    ): EsdeCollectionImportResult = withContext(Dispatchers.IO) {
        val roots = romRoots(romDir)
        var result = EsdeCollectionImportResult()
        for (source in sources) {
            val entries = readOrNull(source.file) ?: continue
            val games = LinkedHashSet<EsdeCollectionKey>()
            var notFound = 0
            for (entry in entries) {
                val key = findGame(entry, romDir, roots)
                if (key == null) notFound++ else games += key
            }
            result = result.merged(bringOver(source.name, games) ?: continue, notFound)
        }
        Log.i(TAG, result.logLine())
        result
    }

    /** ES-DE's ROMs folder, then each library folder, for matching full paths. */
    private suspend fun romRoots(romDir: String?): List<EsdeRomRoot> =
        listOfNotNull(romDir?.let { EsdeRomRoot(it) }) + sourceDao.getAll().mapNotNull { source ->
            sourceLocation(source.treeUri)?.let { EsdeRomRoot(it, source.systemId) }
        }

    /** The library's own game, by its full path first, then by system and path. */
    private suspend fun findGame(entry: EsdeCollectionEntry, romDir: String?, roots: List<EsdeRomRoot>): EsdeCollectionKey? {
        esdeEntryPath(entry, romDir)?.let { path ->
            gameDao.findByAbsolutePath(path)?.let { return EsdeCollectionKey(it.systemId, it.relativePath) }
        }
        for (candidate in esdeCollectionCandidates(entry, roots, ::systemFor)) {
            gameDao.findByKey(candidate.systemId, candidate.relativePath)
                ?.let { return EsdeCollectionKey(it.systemId, it.relativePath) }
        }
        return null
    }

    private fun systemFor(folder: String): String? = catalog.findByFolderAlias(folder)?.id

    /** Null when the collection couldn't be made, such as a name Jarn can't save. */
    private suspend fun bringOver(name: String, games: Set<EsdeCollectionKey>): EsdeCollectionImportResult? {
        val snapshot = collections.snapshot().firstOrNull { it.collection.name.equals(name, ignoreCase = true) }
        val collectionId = snapshot?.collection?.id ?: created(name) ?: return null
        val present = snapshot?.members.orEmpty().mapTo(HashSet()) { EsdeCollectionKey(it.systemId, it.relativePath) }
        var added = 0
        for (game in games) {
            if (game in present) continue
            if (collections.addGame(collectionId, game.systemId, game.relativePath)) added++
        }
        return EsdeCollectionImportResult(
            collectionsFound = 1,
            collectionsCreated = if (snapshot == null) 1 else 0,
            gamesMatched = games.size,
            gamesAdded = added,
        )
    }

    private suspend fun created(name: String): Long? = when (val result = collections.create(name)) {
        is CollectionNameResult.Saved -> result.collectionId
        else -> {
            Log.w(TAG, "Skipped ES-DE collection $name: $result")
            null
        }
    }

    private fun EsdeCollectionImportResult.merged(other: EsdeCollectionImportResult, notFound: Int) = copy(
        collectionsFound = collectionsFound + other.collectionsFound,
        collectionsCreated = collectionsCreated + other.collectionsCreated,
        gamesMatched = gamesMatched + other.gamesMatched,
        gamesAdded = gamesAdded + other.gamesAdded,
        gamesNotFound = gamesNotFound + notFound,
    )

    private fun readOrNull(file: File): List<EsdeCollectionEntry>? = try {
        parseEsdeCollection(file.readBytes().decodeToString())
    } catch (e: Exception) {
        Log.w(TAG, "Could not read ES-DE collection ${file.path}", e)
        null
    }
}
