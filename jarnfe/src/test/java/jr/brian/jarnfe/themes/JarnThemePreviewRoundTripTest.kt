package jr.brian.jarnfe.themes

import jr.brian.frontend.look.JarnBrowseView
import jr.brian.frontend.look.JarnDisplayPrefs
import jr.brian.jarnfe.session.JarnSessionStore
import jr.brian.jarnfe.session.StageRoute
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

private val FollowsLayout = JarnDisplayPrefs(systemView = JarnBrowseView.SameAsLayout, gameView = JarnBrowseView.SameAsLayout)

private val ImportedShelf = TemplateCarousel.copy(id = "iisu-interpreted", kind = JarnThemeKind.Imported)

class JarnThemePreviewRoundTripTest {
    private val session = JarnSessionStore()
    private val owner = Any()
    private val installed = JarnThemeRegistry.builtIns + ImportedShelf

    @After
    fun tearDown() = JarnThemePreview.clear(owner)

    private fun drawnLayoutId(): String {
        val saved = resolveJarnThemeChoice(ImportedShelf.id, FollowsLayout, installed)
        return (JarnThemePreview.choice ?: saved).activeTheme().systems.id
    }

    @Test
    fun `a focused Grid card in Settings previews Grid while Settings is open`() {
        session.update { openSettings() }
        JarnThemePreview.show(owner, JarnThemeChoice(JarnThemeRegistry.Grid)) { session.state.stageRoute == StageRoute.Settings }
        assertEquals(JarnThemeRegistry.Grid.id, drawnLayoutId())
    }

    @Test
    fun `closing Settings draws the active imported layout before the Settings preview is cleared`() {
        session.update { openSettings() }
        JarnThemePreview.show(owner, JarnThemeChoice(JarnThemeRegistry.Grid)) { session.state.stageRoute == StageRoute.Settings }
        session.update { openRoute(StageRoute.Library) }
        assertNull(JarnThemePreview.choice)
        assertEquals(ImportedShelf.id, drawnLayoutId())
    }

    @Test
    fun `a preview tied to no screen still shows`() {
        val choice = JarnThemeChoice(JarnThemeRegistry.Carousel)
        JarnThemePreview.show(owner, choice)
        assertSame(choice, JarnThemePreview.choice)
    }
}
