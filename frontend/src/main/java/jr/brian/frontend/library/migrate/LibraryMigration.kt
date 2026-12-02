package jr.brian.frontend.library.migrate

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import jr.brian.frontend.library.LibraryRepository
import jr.brian.frontend.library.mappedSystemId
import jr.brian.frontend.library.db.GameDao
import jr.brian.frontend.library.db.SourceDao
import jr.brian.frontend.library.db.SourceEntity
import jr.brian.frontend.library.db.SystemDao
import jr.brian.frontend.library.db.SystemEntity
import jr.brian.frontend.library.setup.EsdeRomsFolderFinder
import jr.brian.frontend.library.systems.SystemCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-shot migration from the pre-Phase-2 engine (esde_prefs +
 * rom_index/[sys].json caches) into the Room-backed engine.
 *
 * ### Lifecycle
 *
 * `runOnce()` is idempotent. It records a per-step completion
 * version in its own small prefs file (`library_migration_prefs`);
 * subsequent calls see the version is current and return quickly.
 * `:app` calls `runOnce()` early on startup; nothing in the UI
 * depends on its completion so a slow first-boot migration doesn't
 * block the launcher.
 *
 * ### Phase 2d scope
 *
 * This commit lands the SourceEntity + SystemEntity migration. The
 * rom_index game import and the gamelist.xml decoration come in the
 * next two commits as [runOnce] gains additional steps.
 */
@Singleton
class LibraryMigration @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val legacyPrefs: EsdeLegacyPrefs,
    private val repository: LibraryRepository,
    private val sourceDao: SourceDao,
    private val systemDao: SystemDao,
    private val catalog: SystemCatalog,
    private val romIndexImporter: RomIndexImporter,
    private val gamelistImporter: GamelistImporter,
    private val gameDao: GameDao,
    private val esdeFolders: EsdeRomsFolderFinder,
) {
    private val migrationPrefs by lazy {
        context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
    }

    // In-process guard against a double runOnce from two startup paths
    // racing before the SharedPreferences flush has landed.
    private val lock = Mutex()

    // Startup, Jarn's folder setup and Classic's rescan can all import at
    // once. One at a time keeps the seen-favorites prefs consistent.
    private val gamelistLock = Mutex()

    private val _gamelistProgress = MutableStateFlow<EsdeImportProgress?>(null)

    /** The run in progress, or null between runs. */
    val gamelistProgress: StateFlow<EsdeImportProgress?> = _gamelistProgress.asStateFlow()

    /**
     * Idempotent: safe to call on every launch. Does nothing when
     * [MIGRATION_VERSION_KEY] already matches [CURRENT_VERSION].
     */
    suspend fun runOnce() {
        lock.withLock {
            val stored = migrationPrefs.getInt(MIGRATION_VERSION_KEY, 0)
            if (stored >= CURRENT_VERSION) {
                return
            }
            runMigration()
            migrationPrefs.edit().putInt(MIGRATION_VERSION_KEY, CURRENT_VERSION).apply()
        }
    }

    /**
     * Reset the migration marker. Test-only: lets a developer
     * reproduce the first-run codepath without reinstalling. Not
     * exposed to end users.
     */
    @androidx.annotation.VisibleForTesting
    internal fun resetForTesting() {
        migrationPrefs.edit().remove(MIGRATION_VERSION_KEY).apply()
    }

    /**
     * Re-run just the game import step. The legacy scanner writes to
     * `rom_index/<system>.json` on each refresh; this syncs those
     * updates into Room so the UI (which now reads Room) sees them.
     * Idempotent — [RomIndexImporter] upserts by (sourceId, systemId,
     * relativePath).
     */
    suspend fun reimportGames() = withContext(Dispatchers.IO) {
        romIndexImporter.run()
    }

    /**
     * Decorate scanned games with ES-DE gamelist.xml metadata.
     * Called after a Phase 2 scanner run — the scanner itself only
     * writes raw file metadata (name, path, size), so this is what
     * fills in developer / publisher / rating / per-game favorites
     * from the ES-DE XML.
     *
     * @param force read every gamelist. Without it, a gamelist whose
     *   size and modified time match the last successful import is
     *   skipped. Force after a scan, since new games can match an
     *   unchanged file.
     * @return what the run did, for Jarn's "Import from ES-DE" summary.
     */
    suspend fun reimportGamelists(force: Boolean = true): EsdeImportSummary = withContext(Dispatchers.IO) {
        importGamelists(force)
    }

    private suspend fun runMigration() = withContext(Dispatchers.IO) {
        Log.i(TAG, "Running library migration v$CURRENT_VERSION")
        upsertCatalogSystems()
        importSources()
        romIndexImporter.run()
        importGamelists(force = true)
        Log.i(TAG, "Library migration complete")
    }

    /**
     * Decorate matching GameEntity rows with ES-DE's gamelist.xml data,
     * read from ES-DE's own folder and from a `gamelists` folder inside
     * each file-path source. See [planGamelistImports] for which file
     * applies where. Missing all-files access just means nothing is found.
     */
    private suspend fun importGamelists(force: Boolean): EsdeImportSummary = gamelistLock.withLock {
        val plan = planGamelistImports(
            esdeDirs = runCatching { esdeFolders.esdeFolders() }.getOrDefault(emptyList()),
            sources = sourceDao.getAll(),
            counts = gameDao.getSourceCounts(),
            systemFor = { name -> catalog.findByFolderAlias(name)?.id },
        )
        var counts = GamelistFileCounts()
        var skipped = 0
        var unreadable = 0
        try {
            plan.jobs.forEachIndexed { index, job ->
                _gamelistProgress.value = EsdeImportProgress(index, plan.jobs.size, systemLabel(job.systemId))
                val stamp = gamelistStamp(job.file)
                val stampKey = "$GAMELIST_STAMP_KEY_PREFIX${job.sourceId}_${job.systemId}"
                if (!force && migrationPrefs.getString(stampKey, null) == stamp) {
                    skipped++
                    return@forEachIndexed
                }
                val fileCounts = importGamelist(job.file, job.sourceId, job.systemId)
                if (fileCounts == null) {
                    unreadable++
                    return@forEachIndexed
                }
                counts += fileCounts
                migrationPrefs.edit().putString(stampKey, stamp).apply()
            }
        } finally {
            _gamelistProgress.value = null
        }
        val summary = EsdeImportSummary(
            gamelistsFound = plan.jobs.size,
            systemsMatched = plan.jobs.mapTo(HashSet()) { it.systemId }.size,
            unrecognisedSystems = plan.notRecognised,
            gamesUpdated = counts.gamesUpdated,
            favoritesAdded = counts.favoritesAdded,
            playStatsUpdated = counts.playStatsUpdated,
            unreadable = unreadable,
            skippedUnchanged = skipped,
        )
        Log.i(TAG, summary.logLine())
        summary
    }

    private fun systemLabel(systemId: String): String = catalog.findById(systemId)?.displayName ?: systemId

    /** Null when the file can't be read or parsed, so it is tried again next time. */
    private suspend fun importGamelist(file: java.io.File, sourceId: Long, systemId: String): GamelistFileCounts? {
        val key = "$SEEN_FAVORITES_KEY_PREFIX${sourceId}_$systemId"
        val before = migrationPrefs.getStringSet(key, null).orEmpty().toSet()
        val seenFavorites = before.toMutableSet()
        val updated = gamelistImporter.importFile(file, sourceId, systemId, seenFavorites)
        if (seenFavorites != before) {
            migrationPrefs.edit().putStringSet(key, seenFavorites).apply()
        }
        return updated
    }

    /** Which file was read, and its size and modified time when it was. */
    private fun gamelistStamp(file: java.io.File): String =
        "${file.path}|${file.lastModified()}|${file.length()}"

    /**
     * Make every catalog system a row in [SystemEntity] so later
     * steps writing [jr.brian.frontend.library.db.GameEntity] rows
     * (which have an FK to systems) always have a parent to reference.
     * Same work the scanner does on its first pass; running it eagerly
     * here means the first UI render after migration has catalog
     * systems available even before any scan.
     */
    private suspend fun upsertCatalogSystems() {
        val rows = catalog.all().map { def ->
            SystemEntity(
                id = def.id,
                displayName = def.displayName,
                folderAliases = def.folderAliases,
                extensions = def.extensions,
                screenScraperSystemId = def.screenScraperSystemId,
                retroArchSystemId = def.retroArchSystemId,
            )
        }
        systemDao.upsertAll(rows)
    }

    /**
     * One SourceEntity per legacy source. The three legacy sources —
     * `roms_paths` file paths, per-system `saf_tree_uris`, and
     * user-declared `system_folder_mappings` — collapse to a single
     * SourceEntity model (plan problem #10). The scanner's
     * ScannerDispatcher picks the right scanner (fast-walk vs SAF)
     * at scan time based on the URI shape.
     *
     * Dedup rule: addSource short-circuits on an existing treeUri,
     * so running this twice (or against partially-migrated state)
     * is safe.
     */
    private suspend fun importSources() {
        for (path in legacyPrefs.romsPaths()) {
            if (path.isBlank()) continue
            repository.addSource(
                treeUri = path,
                displayPath = path,
                volumeId = volumeIdForPath(path),
            )
        }

        for ((systemName, treeUri) in legacyPrefs.safTreeUris()) {
            if (treeUri.isBlank()) continue
            repository.addSource(
                treeUri = treeUri,
                displayPath = displayPathForTree(systemName, treeUri),
                volumeId = null,
            )
        }

        for (mapping in legacyPrefs.systemFolderMappings()) {
            if (mapping.treeUri.isBlank()) continue
            val id = repository.addSource(
                treeUri = mapping.treeUri,
                displayPath = mapping.displayPath,
                volumeId = null,
            )
            keepMappedSystem(id, mapping.systemName)
        }
    }

    /** A folder mapped to a system scans as that system, whatever its name. Never overrides a set system. */
    private suspend fun keepMappedSystem(sourceId: Long, systemName: String) {
        val systemId = mappedSystemId(systemName, catalog) ?: return
        if (sourceDao.findById(sourceId)?.systemId != null) return
        sourceDao.setSystem(listOf(sourceId), systemId, exclusive = false)
    }

    /**
     * `primary` for internal storage, otherwise the first `/storage/`
     * child segment. The scanner uses this later to pick a backend;
     * for now it's just metadata.
     */
    private fun volumeIdForPath(path: String): String? {
        if (path.startsWith("/storage/emulated/0")) return "primary"
        if (path.startsWith("/storage/")) {
            val after = path.removePrefix("/storage/")
            val slash = after.indexOf('/')
            return if (slash < 0) after else after.substring(0, slash)
        }
        return null
    }

    private fun displayPathForTree(systemName: String, treeUri: String): String {
        // The legacy writer used the raw treeUri as the display path;
        // most UIs show it as "<systemName> (SAF)" rather than the
        // raw URI. Favor the human-readable form here.
        return "$systemName (SAF)".ifBlank { treeUri }
    }

    private companion object {
        const val TAG = "LibraryMigration"
        const val MIGRATION_PREFS = "library_migration_prefs"
        const val MIGRATION_VERSION_KEY = "migration_version"
        const val SEEN_FAVORITES_KEY_PREFIX = "gamelist_seen_favorites_"
        const val GAMELIST_STAMP_KEY_PREFIX = "gamelist_stamp_"

        /**
         * Bumped whenever a new migration step is added OR the
         * shipped `assets/systems/[id].json` catalog grows. The game
         * importer resolves a legacy `rom_index/[system].json` file
         * to a canonical system via `catalog.findByFolderAlias` —
         * folders unknown to the catalog at migration time silently
         * drop their entries. #238 (steam) and #239 (19 more systems)
         * grew the catalog; re-running the importer on next launch
         * recovers games the earlier migration couldn't attribute.
         *
         * The scan path doesn't need this bump — a user who taps
         * Refresh Library picks up the new systems directly via
         * `FastWalkScanner`. Bumping covers users who upgrade
         * without manually refreshing.
         */
        const val CURRENT_VERSION = 4
    }
}
