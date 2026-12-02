package jr.brian.frontend.library.collections

import android.app.Application
import androidx.room.Room
import jr.brian.frontend.library.art.LibraryVisibility
import jr.brian.frontend.library.art.gameKey
import jr.brian.frontend.library.db.GameEntity
import jr.brian.frontend.library.db.LibraryDatabase
import jr.brian.frontend.library.db.SourceEntity
import jr.brian.frontend.library.db.SystemEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val GTA = "com.rockstargames.gtasa"
private const val BALATRO = "com.playstack.balatro.android"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CollectionAppMembersTest {
    private lateinit var db: LibraryDatabase
    private lateinit var repository: CollectionsRepository
    private lateinit var collections: JarnCollectionsData
    private lateinit var backup: CollectionsBackup

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CollectionsRepository(db.collectionDao(), CollectionArtStore(RuntimeEnvironment.getApplication()))
        collections = JarnCollectionsData(repository) { MutableStateFlow(LibraryVisibility()) }
        backup = CollectionsBackup(repository)
        db.systemDao().upsert(SystemEntity(id = "snes", displayName = "SNES"))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `an added app is a member by package name`() = runBlocking {
        val id = create("Ports")
        assertTrue(collections.addApp(id, GTA))
        assertTrue(collections.addApp(id, GTA))

        assertEquals(listOf(CollectionAppMember(id, GTA)), collections.appMembers.first())
        assertEquals(setOf(id), collections.collectionsOfApp(GTA).first())
    }

    @Test
    fun `a removed app is no longer a member`() = runBlocking {
        val id = create("Ports")
        collections.addApp(id, GTA)

        assertTrue(collections.removeApp(id, GTA))
        assertFalse(collections.removeApp(id, GTA))
        assertTrue(collections.appMembers.first().isEmpty())
        assertTrue(collections.collectionsOfApp(GTA).first().isEmpty())
    }

    @Test
    fun `a blank package or a deleted collection adds nothing`() = runBlocking {
        val id = create("Ports")
        assertFalse(collections.addApp(id, " "))
        collections.delete(id)
        assertFalse(collections.addApp(id, GTA))
        assertTrue(collections.appMembers.first().isEmpty())
    }

    @Test
    fun `app members leave games and game counts alone`() = runBlocking {
        val id = create("Mix")
        val source = db.sourceDao().insert(SourceEntity(treeUri = "/roms", displayPath = "/roms"))
        val game = GameEntity(sourceId = source, systemId = "snes", relativePath = "Chrono.sfc", displayName = "Chrono")
        db.gameDao().insert(game)
        collections.add(id, gameKey(source, "snes", "Chrono.sfc"))
        collections.addApp(id, GTA)

        assertEquals(listOf("Chrono"), collections.games(id).first().items.map { it.title })
        assertEquals(1, collections.collections.first().single().gameCount)
        assertEquals(setOf(id), collections.collectionsOf(gameKey(source, "snes", "Chrono.sfc")).first())
    }

    @Test
    fun `a deleted collection takes its app members with it`() = runBlocking {
        val id = create("Ports")
        collections.addApp(id, GTA)
        collections.delete(id)
        assertTrue(collections.appMembers.first().isEmpty())
    }

    @Test
    fun `app members round trip through a backup onto a device without the apps`() = runBlocking {
        val id = create("Ports")
        collections.addApp(id, GTA)
        collections.addApp(id, BALATRO)
        val exported = backup.export()!!
        assertEquals(
            setOf(BackedUpCollectionMember(COLLECTION_APP_SYSTEM_ID, GTA), BackedUpCollectionMember(COLLECTION_APP_SYSTEM_ID, BALATRO)),
            exported.single().members.toSet(),
        )

        collections.delete(id)
        backup.restore(exported)

        val restored = collections.collections.first().single().id
        assertEquals(
            setOf(CollectionAppMember(restored, GTA), CollectionAppMember(restored, BALATRO)),
            collections.appMembers.first().toSet(),
        )
    }

    private suspend fun create(name: String): Long =
        (collections.create(name) as CollectionNameResult.Saved).collectionId
}
