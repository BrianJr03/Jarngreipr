package jr.brian.home.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFolderPrefsCleanupTest {

    private val tree = "content://com.android.externalstorage.documents/tree/primary%3ASwitch"
    private val path = "/storage/emulated/0/Switch"
    private val locations = mapOf(
        tree to path,
        "$path/" to path,
        "/storage/emulated/0/Switch2" to "/storage/emulated/0/Switch2",
        "$path/updates" to "$path/updates",
    )

    private fun matches(entry: String, location: String? = path) =
        isRemovedFolder(entry, setOf(tree), location) { locations[it] }

    @Test
    fun `the removed tree and the same folder as a path both match`() {
        assertTrue(matches(tree))
        assertTrue(matches("$path/"))
    }

    @Test
    fun `siblings and folders inside it are kept`() {
        assertFalse(matches("/storage/emulated/0/Switch2"))
        assertFalse(matches("$path/updates"))
    }

    @Test
    fun `without a location only the exact uri matches`() {
        assertTrue(matches(tree, location = null))
        assertFalse(matches("$path/", location = null))
    }
}
