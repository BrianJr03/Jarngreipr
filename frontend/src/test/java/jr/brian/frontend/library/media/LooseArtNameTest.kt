package jr.brian.frontend.library.media

import android.app.Application
import jr.brian.frontend.library.art.ArtFolderIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Covers [looseArtKey] and the loose fallback in [MediaIndex] and
 * [ArtFolderIndex]: a ROM renamed by a converter (NSP to Peanuts Native's
 * `.nup`) keeps art scraped under its old name, and an exact name still wins.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LooseArtNameTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `renamed switch games share a key with their old art names`() {
        assertSameKey("Super Mario 3D World + Bowser's Fury", "Super Mario 3D World Plus Bowsers Fury")
        assertSameKey("Super Smash Bros. Ultimate", "Super Smash Bros Ultimate")
        assertSameKey(
            "The Legend of Zelda Skyward Sword HD",
            "The Legend of Zelda Skyward Sword HD [01002DA013484000][v0]",
        )
    }

    @Test
    fun `tags accents ampersands and trailing articles are ignored`() {
        assertSameKey("Legend of Zelda, The - Ocarina of Time 3D (USA)", "The Legend of Zelda Ocarina of Time 3D")
        assertSameKey("Pokémon Snap", "Pokemon Snap")
        assertSameKey("Banjo & Kazooie", "Banjo and Kazooie")
        assertNotEquals(looseArtKey("Super Mario Galaxy"), looseArtKey("Super Mario Galaxy 2"))
    }

    @Test
    fun `a name with nothing left has no key`() {
        assertNull(looseArtKey("[0100A250097F0000]"))
        assertNull(looseArtKey("!!!"))
    }

    @Test
    fun `MediaIndex falls back to the loose name and prefers an exact one`() {
        val root = tempFolder.newFolder("ES-DE")
        writeMedia(root, "downloaded_media/switch/covers/Super Smash Bros Ultimate.png")
        writeMedia(root, "downloaded_media/switch/covers/Super Mario Bros Wonder.png")
        writeMedia(root, "downloaded_media/switch/covers/Super Mario Bros. Wonder.png")

        val index = MediaIndex.build(listOf(root), listOf(EsdeLayout()), setOf("switch"))

        val smash = index.resolve("switch", "Super Smash Bros. Ultimate")
        assertTrue(smash.cover?.endsWith("covers/Super Smash Bros Ultimate.png") == true)
        val wonder = index.resolve("switch", "Super Mario Bros. Wonder")
        assertTrue(wonder.cover?.endsWith("covers/Super Mario Bros. Wonder.png") == true)
        assertNull(index.resolve("switch", "Super Mario Odyssey").cover)
    }

    @Test
    fun `ArtFolderIndex falls back to the loose name and prefers an exact one`() {
        val root = tempFolder.newFolder("ES-DE")
        writeMedia(root, "downloaded_media/switch/covers/The Legend of Zelda Skyward Sword HD [01002DA013484000][v0].png")
        writeMedia(root, "downloaded_media/switch/covers/Super Mario Bros Wonder.png")
        writeMedia(root, "downloaded_media/switch/covers/Super Mario Bros. Wonder.png")

        val index = ArtFolderIndex.build(listOf(root), listOf(EsdeLayout()), setOf("switch"))

        val zelda = index.find(
            listOf("switch"),
            listOf("The Legend of Zelda Skyward Sword HD", "The Legend of Zelda Skyward Sword HD.nup"),
            MediaKind.Cover,
        )
        assertTrue(zelda?.endsWith("[01002DA013484000][v0].png") == true)
        val wonder = index.find(listOf("switch"), listOf("Super Mario Bros. Wonder"), MediaKind.Cover)
        assertTrue(wonder?.endsWith("covers/Super Mario Bros. Wonder.png") == true)
        assertNull(index.find(listOf("switch"), listOf("Super Mario Odyssey"), MediaKind.Cover))
    }

    private fun assertSameKey(a: String, b: String) {
        val key = looseArtKey(a)
        assertTrue("no key for $a", key != null)
        assertEquals(key, looseArtKey(b))
    }

    private fun writeMedia(root: File, relative: String): File {
        val file = File(root, relative)
        file.parentFile?.mkdirs()
        file.writeText("stub")
        return file
    }
}
