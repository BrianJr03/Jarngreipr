package jr.brian.home.data

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import jr.brian.home.data.preview.JarnInstallKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WhatsNewManagerTest {
    private lateinit var context: Context
    private val storage = mutableMapOf<String, String?>()

    @Before
    fun setup() {
        storage.clear()
        context = mockk(relaxed = true)
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { context.getSharedPreferences(any(), any()) } returns prefs
        every { prefs.edit() } returns editor
        every { prefs.getString(any(), any()) } answers { storage[firstArg()] ?: secondArg() }
        every { editor.putString(any(), any()) } answers {
            storage[firstArg()] = secondArg()
            editor
        }
    }

    private fun manager() = WhatsNewManager(context)

    @Test
    fun `a new version is due in Jarn after an update`() {
        storage[LAST_SEEN] = "4.4.0"

        assertTrue(manager().isDueInJarn("4.5.0", JarnInstallKind.Update))
    }

    @Test
    fun `the same version is not due`() {
        storage[LAST_SEEN] = "4.5.0"

        assertFalse(manager().isDueInJarn("4.5.0", JarnInstallKind.Update))
    }

    @Test
    fun `hidden RC names compare exactly`() {
        assertEquals(JarnWhatsNewStart.Show, jarnWhatsNewStart("4.4.0h", "4.5.0h-rc", JarnInstallKind.Update))
        assertEquals(JarnWhatsNewStart.Skip, jarnWhatsNewStart("4.5.0h-rc", "4.5.0h-rc", JarnInstallKind.Update))
        assertEquals(JarnWhatsNewStart.Show, jarnWhatsNewStart("4.5.0h-rc", "4.5.0h", JarnInstallKind.Update))
    }

    @Test
    fun `a fresh install is not shown and records the version quietly`() {
        val manager = manager()

        assertFalse(manager.isDueInJarn("4.5.0h-rc", JarnInstallKind.FreshInstall))
        assertEquals("4.5.0h-rc", storage[LAST_SEEN])
        assertFalse(manager.isDueInJarn("4.5.0h-rc", JarnInstallKind.FreshInstall))
    }

    @Test
    fun `an update with nothing seen yet is still shown`() {
        assertTrue(manager().isDueInJarn("4.5.0", JarnInstallKind.Update))
        assertNull(storage[LAST_SEEN])
    }

    @Test
    fun `a missing version name is never due`() {
        assertEquals(JarnWhatsNewStart.Skip, jarnWhatsNewStart("4.4.0", "", JarnInstallKind.Update))
    }

    @Test
    fun `notes seen in Jarn are not shown again in Classic`() {
        storage[LAST_SEEN] = "4.4.0"
        val manager = manager()
        assertTrue(manager.isDueInJarn("4.5.0", JarnInstallKind.Update))

        manager.markWhatsNewAsSeen("4.5.0")
        manager.checkAndShowWhatsNew("4.5.0")

        assertFalse(manager.shouldShowWhatsNew.value)
        assertFalse(manager().isDueInJarn("4.5.0", JarnInstallKind.Update))
    }

    @Test
    fun `notes seen in Classic are not shown again in Jarn`() {
        storage[LAST_SEEN] = "4.4.0"
        val manager = manager()
        manager.checkAndShowWhatsNew("4.5.0")
        assertTrue(manager.shouldShowWhatsNew.value)

        manager.markWhatsNewAsSeen("4.5.0")

        assertFalse(manager.isDueInJarn("4.5.0", JarnInstallKind.Update))
    }

    @Test
    fun `Classic still shows on a fresh install`() {
        val manager = manager()

        manager.checkAndShowWhatsNew("4.5.0")

        assertTrue(manager.shouldShowWhatsNew.value)
    }

    private companion object {
        const val LAST_SEEN = "last_seen_version"
    }
}
