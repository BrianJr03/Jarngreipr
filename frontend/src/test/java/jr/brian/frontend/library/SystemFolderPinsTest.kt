package jr.brian.frontend.library

import android.app.Application
import androidx.core.net.toUri
import androidx.room.Room
import io.mockk.mockk
import jr.brian.frontend.library.db.GameEntity
import jr.brian.frontend.library.db.LibraryDatabase
import jr.brian.frontend.library.db.SourceEntity
import jr.brian.frontend.library.db.SystemEntity
import jr.brian.frontend.library.scan.FastWalkScanner
import jr.brian.frontend.library.scan.SafTreeScanner
import jr.brian.frontend.library.scan.ScannerDispatcher
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.setup.LibrarySetup
import jr.brian.frontend.library.setup.OnlyFolderResult
import jr.brian.frontend.library.setup.classifySources
import jr.brian.frontend.library.systems.SystemDef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** #637: a folder set to one system scans as it, and "only this folder" keeps that system's games there. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SystemFolderPinsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val catalog = StubSystemCatalog(
        SystemDef(id = "switch", displayName = "Switch", folderAliases = listOf("nswitch"), extensions = setOf("nsp", "nup")),
        SystemDef(id = "nds", displayName = "DS", extensions = setOf("nds")),
    )

    private lateinit var db: LibraryDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var repo: LibraryRepository
    private lateinit var setup: LibrarySetup
    private lateinit var roms: File
    private lateinit var peanuts: File

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(app, LibraryDatabase::class.java).allowMainThreadQueries().build()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        repo = LibraryRepository(
            systemDao = db.systemDao(),
            sourceDao = db.sourceDao(),
            gameDao = db.gameDao(),
            mediaDao = db.mediaDao(),
            scrapeJobDao = db.scrapeJobDao(),
            playHistoryDao = db.playHistoryDao(),
            catalog = catalog,
            scanner = ScannerDispatcher(FastWalkScanner(catalog), SafTreeScanner(app, catalog)),
            scope = scope,
        )
        setup = LibrarySetup(
            context = app,
            sourceDao = db.sourceDao(),
            gameDao = db.gameDao(),
            repository = repo,
            catalog = catalog,
            preparer = {},
            gamelists = mockk(relaxed = true),
            esdeDetector = mockk(relaxed = true),
            esdeHistory = mockk(relaxed = true),
            esdeEmulators = mockk(relaxed = true),
            esdeCollections = mockk(relaxed = true),
            forgetter = { _, _ -> },
            scope = scope,
        )
        roms = temp.newFolder("ROMs")
        write(roms, "switch/Update.nsp")
        write(roms, "nds/Mario.nds")
        peanuts = File(roms, "Peanuts")
        write(peanuts, "Zelda.nup")
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun `a folder set to a system inside a root scans on its own`() {
        val root = source(1, roms.path)
        val pinned = source(2, peanuts.path, systemId = "switch")
        val access = classifySources(listOf(root, pinned), emptySet()) { true }
        assertEquals(listOf(root, pinned), access.scannable)
    }

    @Test
    fun `the same folder saved twice scans once, as the form set to a system`() {
        val path = source(1, "/storage/emulated/0/Peanuts")
        val tree = source(2, TREE, systemId = "switch")
        val access = classifySources(listOf(path, tree), setOf(TREE)) { true }
        assertEquals(listOf(tree), access.scannable)
        assertEquals(listOf(path), access.covered)
    }

    @Test
    fun `only folder exclusions skip every source but the owners`() {
        val root = source(1, roms.path)
        val only = source(2, peanuts.path, systemId = "switch", exclusive = true)
        val plain = source(3, "/other", systemId = "switch")
        val sources = listOf(root, only, plain)

        assertEquals(setOf("switch"), onlyFolderExclusions(root, sources))
        assertEquals(setOf("switch"), onlyFolderExclusions(plain, sources))
        assertTrue(onlyFolderExclusions(only, sources).isEmpty())
        assertTrue(only.isRenamedSystemFolder(catalog))
        assertFalse(source(4, "/x/NSwitch", systemId = "switch").isRenamedSystemFolder(catalog))
        assertFalse(root.isRenamedSystemFolder(catalog))
    }

    @Test
    fun `only this folder drops other folders' games now and on every refresh`() = runBlocking {
        val rootId = db.sourceDao().insert(source(0, roms.path))
        refreshUntil { switchPaths() == setOf("Update.nsp") }

        val pinnedId = db.sourceDao().insert(source(0, peanuts.path))
        db.sourceDao().setSystem(listOf(pinnedId), "switch", exclusive = true)
        repo.dropGamesOutsideOnlyFolders()
        assertTrue(switchPaths().isEmpty())

        refreshUntil { switchPaths() == setOf("Zelda.nup") }
        assertEquals(setOf(pinnedId), db.gameDao().getBySystem("switch").mapTo(HashSet()) { it.sourceId })
        assertEquals(rootId, db.gameDao().getBySystem("nds").single().sourceId)
    }

    @Test
    fun `clearing only this folder brings the other folders' games back on refresh`() = runBlocking {
        db.sourceDao().insert(source(0, roms.path))
        val pinnedId = db.sourceDao().insert(source(0, peanuts.path))
        db.sourceDao().setSystem(listOf(pinnedId), "switch", exclusive = true)
        refreshUntil { switchPaths() == setOf("Zelda.nup") }

        setup.clearOnlyFolder("switch")
        refreshUntil { switchPaths() == setOf("Zelda.nup", "Update.nsp") }
        assertEquals("switch", db.sourceDao().findById(pinnedId)!!.systemId)
    }

    @Test
    fun `classic's full scan honours only this folder too`() = runBlocking {
        val pinnedId = db.sourceDao().insert(source(0, peanuts.path))
        db.sourceDao().insert(source(0, roms.path))
        db.sourceDao().setSystem(listOf(pinnedId), "switch", exclusive = true)

        repo.scanAll()
        withTimeout(10_000) {
            while (repo.state.value is LibraryState.Scanning || switchPaths().isEmpty()) delay(20)
        }

        assertEquals(setOf("Zelda.nup"), switchPaths())
        assertEquals(1, db.gameDao().getBySystem("nds").size)
    }

    @Test
    fun `a folder holding other systems can't be one system's only folder`() = runBlocking {
        val rootId = db.sourceDao().insert(source(0, "/storage/emulated/0/ROMs"))
        db.systemDao().upsertAll(listOf(SystemEntity(id = "nds", displayName = "DS")))
        db.gameDao().insert(GameEntity(sourceId = rootId, systemId = "nds", relativePath = "a.nds", displayName = "A"))
        val tree = "content://com.android.externalstorage.documents/tree/primary%3AROMs".toUri()

        assertEquals(OnlyFolderResult.HoldsOtherSystems, setup.setOnlyFolder(tree, "switch"))
        assertEquals(OnlyFolderResult.Failed, setup.setOnlyFolder(TREE.toUri(), "unknown"))
        assertEquals(null, db.sourceDao().findById(rootId)!!.systemId)
    }

    private suspend fun refreshUntil(done: suspend () -> Boolean) {
        withTimeout(10_000) {
            while (repo.state.value is LibraryState.Scanning) delay(20)
            setup.refresh()
            while (!done()) delay(20)
            while (repo.state.value is LibraryState.Scanning) delay(20)
        }
    }

    private suspend fun switchPaths() = db.gameDao().getBySystem("switch").mapTo(HashSet()) { it.relativePath }

    private fun source(id: Long, uri: String, systemId: String? = null, exclusive: Boolean = false) =
        SourceEntity(id = id, treeUri = uri, displayPath = uri, systemId = systemId, exclusive = exclusive)

    private fun write(root: File, path: String) {
        File(root, path).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1))
        }
    }

    private companion object {
        const val TREE = "content://com.android.externalstorage.documents/tree/primary%3APeanuts"
    }
}
