package jr.brian.frontend.library.collections

import android.app.Application
import android.net.Uri
import androidx.room.Room
import jr.brian.frontend.library.db.LibraryDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CollectionImagesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var db: LibraryDatabase
    private lateinit var art: CollectionArtStore
    private lateinit var repository: CollectionsRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, LibraryDatabase::class.java).allowMainThreadQueries().build()
        art = CollectionArtStore(app)
        repository = CollectionsRepository(db.collectionDao(), art)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `a picked image is copied in and named on the collection`() = runBlocking {
        val id = create("RPGs")

        assertTrue(repository.setImage(id, picked("cover")))

        val path = imageOf(id)!!
        assertTrue(art.holds(path))
        assertEquals("cover", File(path).readText())
    }

    @Test
    fun `changing the image deletes the old copy`() = runBlocking {
        val id = create("RPGs")
        repository.setImage(id, picked("first"))
        val first = imageOf(id)!!

        repository.setImage(id, picked("second"))

        assertNotEquals(first, imageOf(id))
        assertFalse(File(first).exists())
    }

    @Test
    fun `removing the image goes back to the mosaic and deletes the copy`() = runBlocking {
        val id = create("RPGs")
        repository.setImage(id, picked("cover"))
        val path = imageOf(id)!!

        assertTrue(repository.clearImage(id))

        assertNull(imageOf(id))
        assertFalse(File(path).exists())
    }

    @Test
    fun `deleting the collection deletes its image`() = runBlocking {
        val id = create("RPGs")
        repository.setImage(id, picked("cover"))
        val path = imageOf(id)!!

        repository.delete(id)

        assertFalse(File(path).exists())
    }

    @Test
    fun `an unreadable image changes nothing`() = runBlocking {
        val id = create("RPGs")

        assertFalse(repository.setImage(id, Uri.fromFile(File(app.cacheDir, "missing.png")).toString()))

        assertNull(imageOf(id))
    }

    @Test
    fun `a same-device backup brings the image back, a missing file does not`() = runBlocking {
        val id = create("RPGs")
        repository.setImage(id, picked("cover"))
        val exported = CollectionsBackup(repository).export()!!
        db.collectionDao().setImagePath(id, null)

        CollectionsBackup(repository).restore(exported + BackedUpCollection("Party", 1, emptyList(), "/nowhere.png"))

        assertEquals(exported.first().imagePath, imageOf(id))
        assertNull(repository.snapshot().first { it.collection.name == "Party" }.collection.imagePath)
    }

    @Test
    fun `restore never replaces an image the collection already has`() = runBlocking {
        val id = create("RPGs")
        repository.setImage(id, picked("old"))
        val old = imageOf(id)!!
        repository.setImage(id, picked("new"))
        val current = imageOf(id)

        repository.restoreImage(id, old)

        assertEquals(current, imageOf(id))
    }

    private suspend fun create(name: String): Long =
        (repository.create(name) as CollectionNameResult.Saved).collectionId

    private suspend fun imageOf(id: Long): String? =
        repository.snapshot().first { it.collection.id == id }.collection.imagePath

    private fun picked(contents: String): String {
        val file = File.createTempFile("picked", ".png", app.cacheDir).apply { writeText(contents) }
        return Uri.fromFile(file).toString()
    }
}
