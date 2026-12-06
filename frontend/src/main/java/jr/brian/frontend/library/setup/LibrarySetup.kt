package jr.brian.frontend.library.setup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.provider.DocumentsContract
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.core.model.ApplicationScope
import jr.brian.frontend.library.LibraryRepository
import jr.brian.frontend.library.LibraryState
import jr.brian.frontend.library.SourceScanTarget
import jr.brian.frontend.library.isRenamedSystemFolder
import jr.brian.frontend.library.onlyFolderExclusions
import jr.brian.frontend.library.sourcesAt
import jr.brian.frontend.library.db.GameDao
import jr.brian.frontend.library.db.SourceDao
import jr.brian.frontend.library.db.SourceEntity
import jr.brian.frontend.library.db.SourceGameCount
import jr.brian.frontend.library.migrate.EsdeImportProgress
import jr.brian.frontend.library.migrate.EsdeAltEmulatorImport
import jr.brian.frontend.library.migrate.EsdeAltEmulatorResult
import jr.brian.frontend.library.migrate.EsdeCollectionImport
import jr.brian.frontend.library.migrate.EsdeCollectionImportResult
import jr.brian.frontend.library.migrate.EsdeImportSummary
import jr.brian.frontend.library.migrate.LibraryMigration
import jr.brian.frontend.library.systems.SystemCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LibrarySetup"

/** A setup scan can start between the wait and the refresh's own scan, so it waits again. */
private const val REFRESH_ATTEMPTS = 3

/** Readies `:app`'s media roots, so a scan never clears art it could not see. */
fun interface LibraryScanPreparer {
    fun prepare()
}

sealed interface FolderSaveResult {
    data class Found(val systemCount: Int) : FolderSaveResult
    data object NoSystemsFound : FolderSaveResult
    data object AlreadyConnected : FolderSaveResult
    data object Failed : FolderSaveResult
}

/**
 * Clears a removed folder from `:app`'s shared ES-DE settings, so Classic
 * forgets it too and its sync never adds it back. Matches [treeUris] and
 * any entry at [location], the folder's storage path.
 */
fun interface LibraryFolderForgetter {
    fun forget(treeUris: Set<String>, location: String?)
}

sealed interface OnlyFolderResult {
    data object Saved : OnlyFolderResult

    /** The folder already holds other systems' games, so it can't be one system's folder. */
    data object HoldsOtherSystems : OnlyFolderResult
    data object Failed : OnlyFolderResult
}

sealed interface FolderRemoveResult {
    data object Removed : FolderRemoveResult
    data object ScanRunning : FolderRemoveResult
    data object NotFound : FolderRemoveResult
}

/**
 * Connects game folders and scans the ones that have no games yet on its own.
 * Every connected folder is rescanned only on [refresh], which the user asks
 * for. Reads folders only. The
 * stored grant flag changes only when the user grants a folder here.
 */
@Singleton
class LibrarySetup @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sourceDao: SourceDao,
    private val gameDao: GameDao,
    private val repository: LibraryRepository,
    private val catalog: SystemCatalog,
    private val preparer: LibraryScanPreparer,
    private val gamelists: LibraryMigration,
    private val esdeDetector: EsdeDetector,
    private val esdeHistory: EsdeImportHistory,
    private val esdeEmulators: EsdeAltEmulatorImport,
    private val esdeCollections: EsdeCollectionImport,
    private val forgetter: LibraryFolderForgetter,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<LibrarySetupState>(LibrarySetupState.Checking)
    val state: StateFlow<LibrarySetupState> = _state.asStateFlow()

    private val _folders = MutableStateFlow<List<GameFolder>>(emptyList())
    val folders: StateFlow<List<GameFolder>> = _folders.asStateFlow()

    private val started = AtomicBoolean(false)
    private val grantsRevision = MutableStateFlow(0)
    private val attempted = MutableStateFlow(emptySet<String>())

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            combine(
                sourceDao.observeAll(),
                gameDao.observeSourceCounts(),
                repository.state,
                attempted,
                grantsRevision,
            ) { sources, counts, library, tried, _ ->
                SetupInputs(sources, counts, library, tried)
            }.collectLatest(::evaluate)
        }
        importGamelistsWhenIdle(force = false)
    }

    /** Grants can change while the app is away, so this runs on every return. */
    fun recheck() = grantsRevision.update { it + 1 }

    fun retry() {
        if (_state.value == LibrarySetupState.ScanFailed) attempted.value = emptySet()
        recheck()
        importGamelistsWhenIdle(force = true)
    }

    /**
     * "Refresh library": [retry], then rescans every connected folder so new
     * systems and games inside an already scanned folder show up. Rescans
     * update rows in place, so favorites and play stats stay.
     */
    fun refresh() {
        retry()
        scope.launch {
            repeat(REFRESH_ATTEMPTS) {
                repository.state.first { it !is LibraryState.Scanning }
                val plans = refreshPlans()
                if (plans.isEmpty()) return@launch
                preparer.prepare()
                if (repository.scanSources(plans)) {
                    importGamelistsWhenIdle(force = true)
                    return@launch
                }
            }
        }
    }

    private suspend fun refreshPlans(): List<SourceScanTarget> {
        val sources = sourceDao.getAll()
        val counts = gameDao.getSourceCounts()
        return withContext(Dispatchers.IO) {
            classifySources(sources, context.grantedTrees(), ::canReadFolder).scannable
                .map { planScan(it, sources, counts) }
        }
    }

    /** What ES-DE has, counted without importing. For Jarn's first-run offer. */
    suspend fun detectEsde(): EsdeDetection = esdeDetector.detect()

    /** How far a gamelist import is, or null between runs. */
    val esdeImportProgress: StateFlow<EsdeImportProgress?> get() = gamelists.gamelistProgress

    /** The last "Import from ES-DE" summary, kept across restarts. Null before the first. */
    val lastEsdeImport: StateFlow<EsdeImportSummary?> get() = esdeHistory.last

    /**
     * "Import from ES-DE": reads every gamelist now, changed or not, once
     * no scan is running. Fills gaps only, like every import. Without file
     * access nothing is read, and the summary says so. Only this user-started
     * import brings ES-DE's emulator picks and custom collections over; start,
     * scan and Refresh never do.
     */
    suspend fun importFromEsde(): EsdeImportSummary {
        val esde = esdeDetector.check()
        if (!esde.hasFileAccess) return EsdeImportSummary(esdeFound = esde.found, accessMissing = true)
        repository.state.first { it !is LibraryState.Scanning }
        val gamelistSummary = gamelists.reimportGamelists(force = true).copy(esdeFound = esde.found)
        val emulators = runCatching { esdeEmulators.run() }
            .onFailure { Log.w(TAG, "ES-DE emulator import failed", it) }
            .getOrDefault(EsdeAltEmulatorResult())
        val collections = runCatching { esdeCollections.run() }
            .onFailure { Log.w(TAG, "ES-DE collection import failed", it) }
            .getOrDefault(EsdeCollectionImportResult())
        val summary = gamelistSummary.withEmulators(emulators).withCollections(collections)
        Log.i(TAG, summary.emulatorLogLine())
        esdeHistory.save(summary)
        return summary
    }

    /** Accepts a folder of systems or one system's folder. Nothing is saved on no match. */
    suspend fun saveFolder(uri: Uri): FolderSaveResult = withContext(Dispatchers.IO) {
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            ?: return@withContext FolderSaveResult.Failed
        val treeUri = uri.toString()
        val match = detectSystems(folderName(treeUri), childFolders(treeUri), catalog)
        if (match.systemIds.isEmpty()) return@withContext FolderSaveResult.NoSystemsFound
        if (isAlreadyConnected(treeUri)) return@withContext FolderSaveResult.AlreadyConnected
        if (!takeReadGrant(uri)) return@withContext FolderSaveResult.Failed
        val sourceId = repository.addSource(treeUri, documentId, documentId.substringBefore(':'))
        sourceDao.setGranted(sourceId, true)
        attempted.update { it - treeUri }
        recheck()
        FolderSaveResult.Found(match.systemIds.size)
    }

    /**
     * Makes [uri] the only folder [systemId]'s games come from. It scans as that
     * system whatever its name, and the system's games from every other folder
     * leave the library now. A folder that was the only one before stays as a
     * plain folder. Never cancelled halfway.
     */
    suspend fun setOnlyFolder(uri: Uri, systemId: String): OnlyFolderResult =
        withContext(Dispatchers.IO + NonCancellable) {
            val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            if (documentId == null || catalog.findById(systemId) == null) return@withContext OnlyFolderResult.Failed
            val treeUri = uri.toString()
            val sameFolder = { all: List<SourceEntity> ->
                sourceLocation(treeUri)?.let { sourcesAt(it, all) } ?: all.filter { it.treeUri == treeUri }
            }
            val counts = gameDao.getSourceCounts()
            val ids = sameFolder(sourceDao.getAll()).mapTo(HashSet()) { it.id }
            if (counts.any { it.sourceId in ids && !it.systemId.equals(systemId, ignoreCase = true) }) {
                return@withContext OnlyFolderResult.HoldsOtherSystems
            }
            if (!takeReadGrant(uri)) return@withContext OnlyFolderResult.Failed
            repository.addSource(treeUri, documentId, documentId.substringBefore(':'))
            val folder = sameFolder(sourceDao.getAll())
            sourceDao.clearExclusive(systemId)
            sourceDao.setSystem(folder.map { it.id }, systemId, exclusive = true)
            folder.filter { it.treeUri == treeUri }.forEach { sourceDao.setGranted(it.id, true) }
            repository.dropGamesOutsideOnlyFolders()
            attempted.update { it - folder.mapTo(HashSet()) { source -> source.treeUri } }
            recheck()
            scanWhenIdle(folder.mapTo(HashSet()) { it.id })
            OnlyFolderResult.Saved
        }

    /** Turns "only this folder" off. The folder stays; other folders' games return on the next refresh. */
    suspend fun clearOnlyFolder(systemId: String) = withContext(Dispatchers.IO + NonCancellable) {
        sourceDao.clearExclusive(systemId)
        recheck()
    }

    private fun takeReadGrant(uri: Uri): Boolean = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }.isSuccess

    /** Scans [sourceIds] once no other scan runs, so a newly set folder lists its games. */
    private fun scanWhenIdle(sourceIds: Set<Long>) {
        scope.launch {
            repeat(REFRESH_ATTEMPTS) {
                repository.state.first { it !is LibraryState.Scanning }
                val plans = refreshPlans().filter { it.source.id in sourceIds }
                if (plans.isEmpty()) return@launch
                preparer.prepare()
                if (repository.scanSources(plans)) return@launch
            }
        }
    }

    /**
     * Removes a folder and any other source for the same location, deleting
     * their games, art and play history. Collections keep their entries.
     * Refused while a scan runs, since it would write games for a deleted source.
     * Never cancelled halfway, so the shared settings and the library stay in step.
     */
    suspend fun removeFolder(treeUri: String): FolderRemoveResult =
        withContext(Dispatchers.IO + NonCancellable) { removeSources(treeUri) }

    private suspend fun removeSources(treeUri: String): FolderRemoveResult {
        if (repository.state.value is LibraryState.Scanning) return FolderRemoveResult.ScanRunning
        val sources = sourceDao.getAll()
        if (sources.none { it.treeUri == treeUri }) return FolderRemoveResult.NotFound
        val location = sourceLocation(treeUri)
        val removed = sources.filter {
            it.treeUri == treeUri || (location != null && sourceLocation(it.treeUri) == location)
        }
        val uris = removed.mapTo(HashSet()) { it.treeUri }
        forgetter.forget(uris, location)
        removed.forEach { repository.removeSource(it.id) }
        uris.filter { it.startsWith("content://") }.forEach(::releaseGrant)
        attempted.update { it - uris }
        recheck()
        return FolderRemoveResult.Removed
    }

    private fun releaseGrant(treeUri: String) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                treeUri.toUri(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private suspend fun isAlreadyConnected(treeUri: String): Boolean {
        val location = sourceLocation(treeUri)
        val sources = sourceDao.getAll()
        val access = classifySources(sources, context.grantedTrees(), ::canReadFolder)
        return (access.scannable + access.covered).any { source ->
            source.treeUri == treeUri || (
                location != null &&
                    sourceLocation(source.treeUri)?.let { locationContains(it, location) } == true
                )
        }
    }

    private suspend fun evaluate(inputs: SetupInputs) {
        val access = withContext(Dispatchers.IO) {
            classifySources(inputs.sources, context.grantedTrees(), ::canReadFolder)
        }
        _folders.value = gameFolders(access, inputs.counts)
        val sourcesWithGames = inputs.counts.mapTo(HashSet()) { it.sourceId }
        val targets = access.scannable.filter {
            it.lastScannedAt == 0L && it.id !in sourcesWithGames && it.treeUri !in inputs.attempted
        }
        _state.value = reduceSetup(
            access = access,
            library = inputs.library,
            hasGames = inputs.counts.isNotEmpty(),
            hasPendingScan = targets.isNotEmpty(),
        )
        if (targets.isEmpty() || inputs.library is LibraryState.Scanning) return
        val plans = withContext(Dispatchers.IO) {
            targets.map { planScan(it, inputs.sources, inputs.counts) }
        }
        preparer.prepare()
        if (repository.scanSources(plans)) {
            attempted.update { tried -> tried + targets.map { it.treeUri } }
            importGamelistsWhenIdle(force = true)
        }
    }

    /**
     * Brings over ES-DE's favorites, play stats and metadata once no scan is
     * running. It never removes a favorite or lowers a play stat set here.
     * At start only changed gamelists are read; after a scan or a refresh
     * every one is, since new games can match an unchanged file.
     */
    private fun importGamelistsWhenIdle(force: Boolean) {
        scope.launch {
            repository.state.first { it !is LibraryState.Scanning }
            if (!repository.keepsImportedMetadata) return@launch
            runCatching { gamelists.reimportGamelists(force) }
                .onFailure { Log.w(TAG, "Gamelist import failed", it) }
        }
    }

    /**
     * Skips systems a folder inside this one already holds, so no game appears
     * twice, and systems whose only folder is elsewhere. A folder set to a
     * system scans as that system, whatever its name.
     */
    private fun planScan(
        source: SourceEntity,
        sources: List<SourceEntity>,
        counts: List<SourceGameCount>,
    ): SourceScanTarget {
        val systemFolder = source.systemId?.let(catalog::findById)
            ?: detectSystems(folderName(source.treeUri), childFolders(source.treeUri), catalog).singleSystem
        val location = sourceLocation(source.treeUri)
        val insideIds = sources.filter { other ->
            val otherLocation = sourceLocation(other.treeUri)
            other.id != source.id && location != null && otherLocation != null &&
                locationContains(location, otherLocation) && !other.isRenamedSystemFolder(catalog)
        }.mapTo(HashSet()) { it.id }
        val heldInside = if (source.systemId != null) {
            emptySet()
        } else {
            counts.filter { it.sourceId in insideIds }.mapTo(HashSet()) { it.systemId }
        }
        return SourceScanTarget(
            source = source,
            systemFolder = systemFolder,
            excludedSystems = heldInside + onlyFolderExclusions(source, sources),
        )
    }

    private fun gameFolders(access: SourceAccess, counts: List<SourceGameCount>): List<GameFolder> {
        val bySource = counts.groupBy { it.sourceId }.mapValues { (_, rows) ->
            rows.sumOf { it.gameCount }
        }
        fun List<SourceEntity>.toFolders(status: GameFolderStatus) = map {
            GameFolder(it.displayName(), it.treeUri, status, bySource[it.id] ?: 0)
        }
        return (
            access.unreadable.toFolders(GameFolderStatus.NeedsReconnect) +
                access.scannable.toFolders(GameFolderStatus.Connected) +
                access.covered.toFolders(GameFolderStatus.InsideAnother)
            ).sortedBy { it.name.lowercase() }
    }

    private fun childFolders(treeUri: String): List<String> =
        if (treeUri.startsWith("content://")) {
            safChildFolders(treeUri)
        } else {
            File(treeUri).listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
        }

    private fun safChildFolders(treeUri: String): List<String> = runCatching {
        val uri = treeUri.toUri()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            uri,
            DocumentsContract.getTreeDocumentId(uri),
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        context.contentResolver.query(children, projection, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0) ?: continue
                    if (cursor.getString(1) == DocumentsContract.Document.MIME_TYPE_DIR) add(name)
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    private data class SetupInputs(
        val sources: List<SourceEntity>,
        val counts: List<SourceGameCount>,
        val library: LibraryState,
        val attempted: Set<String>,
    )
}
