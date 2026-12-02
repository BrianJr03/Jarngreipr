package jr.brian.jarnfe.themekit

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.GameTextField
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeText
import jr.brian.core.model.theme.ThemeVisibleWhen
import jr.brian.core.model.theme.ViewSpec
import jr.brian.jarnfe.dock.JarnDockApp
import jr.brian.jarnfe.library.JarnGameMetadata
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.LibrarySelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeAppFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val maps = FocusedItem.App(JarnDockApp("pkg.maps", "My Maps"))
    private val game = FocusedItem.Game(
        JarnLibraryGame(id = "g", systemId = "n64", title = "Kart", metadata = JarnGameMetadata(players = "4")),
    )
    private val media = ThemeFocusMedia()

    private val logo = ThemeLayer.Picture(
        id = "logo",
        rect = ThemeRect(0.05f, 0.05f, 0.05f, 0.05f),
        z = 1,
        source = ThemePicture.SystemArt(SystemArtKind.Logo),
        perSystem = mapOf("n64" to "n64.png"),
    )
    private val title = ThemeLayer.Text(
        id = "title",
        rect = ThemeRect(0.12f, 0.05f, 0.4f, 0.05f),
        z = 1,
        content = ThemeText.Game(GameTextField.Title),
    )
    private val chip = ThemeLayer.Panel(id = "chip", rect = ThemeRect(0.03f, 0.03f, 0.55f, 0.09f))
    private val players = ThemeLayer.Text(
        id = "players",
        rect = ThemeRect(0.06f, 0.86f, 0.2f, 0.05f),
        z = 1,
        content = ThemeText.Game(GameTextField.Players),
    )
    private val pill = ThemeLayer.Panel(id = "pill", rect = ThemeRect(0.04f, 0.84f, 0.3f, 0.1f))
    private val layers = listOf(chip, logo, title, pill, players)

    @Test
    fun `an app fills a game title with its name and nothing else`() {
        assertEquals(ThemeTextValue.Plain("My Maps"), resolveThemeText(ThemeText.Game(GameTextField.Title), maps))
        assertNull(resolveThemeText(ThemeText.Game(GameTextField.Players), maps))
        assertNull(resolveThemeText(ThemeText.Game(GameTextField.SystemTitle), maps))
        assertEquals("app:pkg.maps", maps.focusKey())
        assertEquals(maps, LibrarySelection.App(maps.app).toFocusedItem())
    }

    @Test
    fun `an app's icon stands in for a system logo or art, not a background`() {
        assertTrue(appIconStandsIn(logo.sourcesFor(maps.systemId), maps))
        assertFalse(appIconStandsIn(listOf(ThemePicture.SystemArt(SystemArtKind.Background)), maps))
        assertFalse(appIconStandsIn(logo.sourcesFor(null), game))
        assertTrue(themeLayerVisible(ThemeVisibleWhen(hasSystemArt = SystemArtKind.Logo), maps, media))
        assertFalse(themeLayerVisible(ThemeVisibleWhen(hasSystemArt = SystemArtKind.Background), maps, media))
    }

    @Test
    fun `a panel with nothing on it hides for an app and every panel stays for a game`() {
        assertEquals(setOf("pill"), emptyThemePanels(layers, maps, media, null))
        assertTrue(emptyThemePanels(layers, game, media, null).isEmpty())
        assertTrue(emptyThemePanels(layers, FocusedItem.None, media, null).isEmpty())
    }

    @Test
    fun `a focused app shows its name, its icon for the logo and no empty pill`() {
        rule.setContent {
            JarnThemeDecorView(
                view = ViewSpec(primary = ThemePrimary.Shelf(ThemeRect(0.1f, 0.3f, 0.8f, 0.4f)), layers = layers),
                focused = maps,
                primary = { Box(Modifier) },
                modifier = Modifier.size(400.dp, 300.dp),
                insets = ThemeInsets(),
            )
        }
        rule.onNodeWithTag(THEME_TEXT_TAG + "title").assertTextEquals("My Maps")
        rule.onNodeWithTag(THEME_APP_ICON_TAG + "logo").assertExists()
        rule.onNodeWithTag(THEME_TEXT_TAG + "players").assertDoesNotExist()
    }
}
