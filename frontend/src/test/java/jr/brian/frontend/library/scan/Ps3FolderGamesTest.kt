package jr.brian.frontend.library.scan

import android.app.Application
import jr.brian.frontend.library.systems.AssetSystemCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** PS3 games kept as folders, scanned with the shipped `ps3.json`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Ps3FolderGamesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val catalog = AssetSystemCatalog(RuntimeEnvironment.getApplication())

    @Test
    fun `a disc folder with PS3_GAME is one game and its data files are not`() = runBlocking {
        val root = tempFolder.newFolder("ROMs")
        write(root, "ps3/Pain/PS3_GAME/USRDIR/EBOOT.BIN")
        write(root, "ps3/Pain/PS3_GAME/USRDIR/data/level1.bin")
        write(root, "ps3/Pain/PS3_DISC.SFB")

        val results = FastWalkScanner(catalog).scan(root.absolutePath)

        assertEquals(listOf("Pain"), results.map { it.relativePath })
        assertTrue(results.single().isDirectoryAsFile)
    }

    @Test
    fun `an installed game folder with USRDIR is one game`() = runBlocking {
        val root = tempFolder.newFolder("ROMs")
        write(root, "ps3/NPUB30000/USRDIR/EBOOT.BIN")

        assertEquals(
            listOf("NPUB30000"),
            FastWalkScanner(catalog).scan(root.absolutePath).map { it.relativePath },
        )
    }

    @Test
    fun `a folder named with the ps3 extension and an iso both show`() = runBlocking {
        val root = tempFolder.newFolder("ROMs")
        File(root, "ps3/Demon's Souls.ps3").mkdirs()
        write(root, "ps3/Pain.iso")

        val results = FastWalkScanner(catalog).scan(root.absolutePath)

        assertEquals(setOf("Demon's Souls.ps3", "Pain.iso"), results.map { it.relativePath }.toSet())
        assertTrue(results.single { it.relativePath == "Demon's Souls.ps3" }.isDirectoryAsFile)
        assertFalse(results.single { it.relativePath == "Pain.iso" }.isDirectoryAsFile)
    }

    private fun write(root: File, relative: String) {
        File(root, relative).apply { parentFile?.mkdirs() }.writeBytes(byteArrayOf(1))
    }
}
