package jr.brian.frontend.library.migrate

import android.app.Application
import androidx.room.Room
import jr.brian.frontend.library.collections.CollectionArtStore
import jr.brian.frontend.library.collections.CollectionNameResult
import jr.brian.frontend.library.collections.CollectionsRepository
import jr.brian.frontend.library.db.GameEntity
import jr.brian.frontend.library.db.LibraryDatabase
import jr.brian.frontend.library.db.SourceEntity
import jr.brian.frontend.library.db.SystemEntity
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.setup.EsdeRomsFolderFinder
import jr.brian.frontend.library.systems.SystemDef
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

private const val ROM_DIR = "/storage/emulated/0/ROMs"
private const val SD_SNES = "/storage/ABCD-1234/SuperNintendo"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeCollectionImportTest {
    @get:Rule val temp = TemporaryFolder()

    private lateinit var db: LibraryDatabase
    private lateinit var collections: CollectionsRepository
    private lateinit var import: EsdeCollectionImport

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        collections = CollectionsRepository(db.collectionDao(), CollectionArtStore(RuntimeEnvironment.getApplication()))
        val catalog = StubSystemCatalog(
            SystemDef(id = "snes", displayName = "SNES", folderAliases = listOf("sfc")),
            SystemDef(id = "gba", displayName = "GBA"),
        )
        val finder = EsdeRomsFolderFinder({ null }, { emptyList() }, { null }, { false })
        import = EsdeCollectionImport(finder, db.sourceDao(), db.gameDao(), catalog, collections)

        db.systemDao().upsert(SystemEntity(id = "snes", displayName = "SNES"))
        db.systemDao().upsert(SystemEntity(id = "gba", displayName = "GBA"))
        val roms = db.sourceDao().insert(SourceEntity(treeUri = ROM_DIR, displayPath = "ROMs"))
        val sd = db.sourceDao().insert(SourceEntity(treeUri = SD_SNES, displayPath = "SD", systemId = "snes"))
        game(roms, "snes", "Chrono.sfc", "$ROM_DIR/snes/Chrono.sfc")
        game(roms, "gba", "sub/Golden Sun.gba", "$ROM_DIR/gba/sub/Golden Sun.gba")
        game(sd, "snes", "Mario.sfc", "$SD_SNES/Mario.sfc")
        game(roms, "snes", "NoPath.sfc", null)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `a new collection is made with the games found, and missing ones are counted`() = runBlocking {
        val result = import.importFrom(
            listOf(source("RPGs", "%ROMPATH%/snes/Chrono.sfc\r\n%ROMPATH%/gba/sub/Golden Sun.gba\r\n%ROMPATH%/snes/Gone.sfc\r\n")),
            ROM_DIR,
        )

        assertEquals(EsdeCollectionImportResult(collectionsFound = 1, collectionsCreated = 1, gamesMatched = 2, gamesAdded = 2, gamesNotFound = 1), result)
        assertEquals(setOf("snes" to "Chrono.sfc", "gba" to "sub/Golden Sun.gba"), members("RPGs"))
    }

    @Test
    fun `absolute paths match by full path and by library folder`() = runBlocking {
        val result = import.importFrom(
            listOf(source("Mixed", "$SD_SNES/Mario.sfc\n/sdcard/ROMs/snes/NoPath.sfc\n/elsewhere/x.sfc\n")),
            romDir = null,
        )

        assertEquals(2, result.gamesMatched)
        assertEquals(1, result.gamesNotFound)
        assertEquals(setOf("snes" to "Mario.sfc", "snes" to "NoPath.sfc"), members("Mixed"))
    }

    @Test
    fun `a folder alias and an unknown system`() = runBlocking {
        val result = import.importFrom(listOf(source("Alias", "%ROMPATH%/sfc/Chrono.sfc\n%ROMPATH%/mystery/X.bin\n")), romDir = null)

        assertEquals(1, result.gamesMatched)
        assertEquals(1, result.gamesNotFound)
        assertEquals(setOf("snes" to "Chrono.sfc"), members("Alias"))
    }

    @Test
    fun `a collection with the same name ignoring case gains only what it is missing`() = runBlocking {
        val id = (collections.create("rpgs") as CollectionNameResult.Saved).collectionId
        collections.addGame(id, "snes", "Chrono.sfc")
        collections.addGame(id, "snes", "Mine.sfc")

        val result = import.importFrom(listOf(source("RPGs", "%ROMPATH%/snes/Chrono.sfc\n%ROMPATH%/snes/Mario.sfc\n")), ROM_DIR)

        assertEquals(EsdeCollectionImportResult(collectionsFound = 1, collectionsCreated = 0, gamesMatched = 2, gamesAdded = 1), result)
        assertEquals(listOf("rpgs"), collections.snapshot().map { it.collection.name })
        assertEquals(setOf("snes" to "Chrono.sfc", "snes" to "Mine.sfc", "snes" to "Mario.sfc"), members("rpgs"))
    }

    @Test
    fun `running it twice adds nothing the second time`() = runBlocking {
        val sources = listOf(source("RPGs", "%ROMPATH%/snes/Chrono.sfc\n"), source("Party", "%ROMPATH%/snes/Mario.sfc\n"))
        import.importFrom(sources, ROM_DIR)
        val before = collections.snapshot().map { it.collection.name to it.members.size }

        val again = import.importFrom(sources, ROM_DIR)

        assertEquals(EsdeCollectionImportResult(collectionsFound = 2, collectionsCreated = 0, gamesMatched = 2, gamesAdded = 0), again)
        assertEquals(before, collections.snapshot().map { it.collection.name to it.members.size })
    }

    @Test
    fun `two lines naming the same game add it once`() = runBlocking {
        val result = import.importFrom(listOf(source("Dupes", "%ROMPATH%/snes/Chrono.sfc\n$ROM_DIR/snes/Chrono.sfc\n")), ROM_DIR)

        assertEquals(1, result.gamesMatched)
        assertEquals(1, result.gamesAdded)
    }

    @Test
    fun `collection files are found in each ES-DE folder, the first one winning`() {
        val first = temp.newFolder("first")
        val second = temp.newFolder("second")
        write(first, "custom-RPGs.cfg")
        write(second, "custom-rpgs.cfg")
        write(second, "custom-Party.cfg")
        write(second, "es_systems.cfg")

        val found = esdeCollectionSources(listOf(first, second))

        assertEquals(listOf("Party", "RPGs"), found.map { it.name })
        assertEquals(first, found.last().file.parentFile?.parentFile)
    }

    private suspend fun game(sourceId: Long, systemId: String, relativePath: String, absolutePath: String?) {
        db.gameDao().insert(
            GameEntity(sourceId = sourceId, systemId = systemId, relativePath = relativePath, absolutePath = absolutePath, displayName = relativePath),
        )
    }

    private fun source(name: String, text: String): EsdeCollectionSource =
        EsdeCollectionSource(name, temp.newFile("custom-$name-${System.nanoTime()}.cfg").apply { writeText(text) })

    private fun write(esdeDir: File, fileName: String) {
        File(esdeDir, "collections").apply { mkdirs() }.resolve(fileName).writeText("%ROMPATH%/snes/Chrono.sfc\n")
    }

    private suspend fun members(name: String): Set<Pair<String, String>> =
        collections.snapshot().first { it.collection.name == name }.members.mapTo(HashSet()) { it.systemId to it.relativePath }
}
