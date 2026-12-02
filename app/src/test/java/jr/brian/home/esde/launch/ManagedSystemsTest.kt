package jr.brian.home.esde.launch

import jr.brian.frontend.library.db.SourceEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #637: setting an only folder drops the system's games before the rescan, so it must stay listed. */
class ManagedSystemsTest {
    private val pinned = SourceEntity(id = 2, treeUri = "/ZZPinTest", displayPath = "/ZZPinTest", systemId = "switch", exclusive = true)
    private val plain = SourceEntity(id = 3, treeUri = "/Other", displayPath = "/Other", systemId = "switch")

    @Test
    fun `a system with an only folder stays listed with no games`() {
        assertTrue(isManagedSystem("switch", 0, listOf(pinned)))
        assertTrue(isManagedSystem("SWITCH", 0, listOf(pinned)))
    }

    @Test
    fun `a system without games or an only folder is not listed`() {
        assertFalse(isManagedSystem("switch", 0, listOf(plain)))
        assertFalse(isManagedSystem("nds", 0, listOf(pinned)))
        assertTrue(isManagedSystem("nds", 3, emptyList()))
        assertFalse(isManagedSystem("androidapps", 5, emptyList()))
    }
}
