package jr.brian.jarnfe.settings

import android.app.Activity
import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.session.JarnSessionStore
import jr.brian.jarnfe.session.StageRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnWhatsNewLaunchTest {
    private class FakeSettings(var due: Boolean) : JarnLauncherSettings {
        var seenCount = 0
        override val prefs: Flow<JarnLauncherPrefs> = emptyFlow()
        override fun readPrefs() = JarnLauncherPrefs()
        override fun setAppLabelSize(size: Int) = Unit
        override fun setDockVisible(visible: Boolean) = Unit
        override fun setDockApp(packageName: String, inDock: Boolean) = true
        override suspend fun whatsNew() = ""
        override fun whatsNewDue() = due
        override fun markWhatsNewSeen() {
            seenCount++
            due = false
        }
        override fun openSupportLink(host: Activity, link: JarnSupportLink) = false
    }

    private val session = JarnSessionStore()
    private val launch = JarnWhatsNewLaunch(session)

    @After
    fun clearJump() {
        JarnSettingsJump.take()
    }

    @Test
    fun `a due version opens the reader through Settings`() {
        launch.openIfDue(FakeSettings(due = true))

        assertTrue(launch.isOpen)
        assertEquals(StageRoute.Settings, session.state.stageRoute)
        assertEquals(JarnSettingsPanel.WhatsNew, JarnSettingsJump.take())
    }

    @Test
    fun `nothing opens when not due`() {
        launch.openIfDue(FakeSettings(due = false))

        assertFalse(launch.isOpen)
        assertNull(JarnSettingsJump.take())
    }

    @Test
    fun `closing the reader any way marks it seen once`() {
        val settings = FakeSettings(due = true)
        launch.openIfDue(settings)

        launch.onReaderGone()
        launch.onReaderGone()

        assertFalse(launch.isOpen)
        assertEquals(1, settings.seenCount)
    }

    @Test
    fun `a reader opened from Settings by hand is left to its own close`() {
        val settings = FakeSettings(due = false)
        launch.openIfDue(settings)

        launch.onReaderGone()

        assertEquals(0, settings.seenCount)
    }

    @Test
    fun `it checks once per launch`() {
        val settings = FakeSettings(due = true)
        launch.openIfDue(settings)
        launch.onReaderGone()
        settings.due = true
        JarnSettingsJump.take()

        launch.openIfDue(settings)

        assertFalse(launch.isOpen)
        assertNull(JarnSettingsJump.take())
    }

    @Test
    fun `the reader takes input to its screen`() {
        session.update { withDeckDisplay(true) }
        launch.openIfDue(FakeSettings(due = true))
        session.update { activate(JarnScreen.Stage) }

        launch.onReaderShown(JarnScreen.Deck)

        assertEquals(JarnScreen.Deck, session.state.activeScreen)
    }
}
