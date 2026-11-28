package jr.brian.frontend.look.esde

import android.app.Application
import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.core.ui.theme.JarnPaletteMatch
import jr.brian.core.ui.theme.resolvedColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #611: text shadows drawn as copies, light themes that ship a dark color scheme, and a grey
 * accent that would turn the Play button grey. Written from scratch (no theme XML is copied).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeLightThemeTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val nes = EsdeSystemRef(name = "nes", fullName = "Nintendo Entertainment System")
    private val options = EsdeTranslateOptions(JarnLooks.Default.colors.toThemeColors(), "Fixture", 0.2f)

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
    }

    @Test
    fun `a see-through or darker copy of text laid just off it is a shadow and is left out`() {
        fixture.capabilities()
        fixture.theme(
            body = """
            <view name="gamelist">
              <textlist name="games"><pos>0.55 0.1</pos><size>0.4 0.7</size></textlist>
              <text name="title-shadow"><pos>0.053 0.203</pos><size>0.4 0.05</size><metadata>name</metadata><color>00000033</color></text>
              <text name="title"><pos>0.05 0.2</pos><size>0.4 0.05</size><metadata>name</metadata><color>f0f0f0</color></text>
              <text name="dev-shade"><pos>0.052 0.402</pos><size>0.3 0.05</size><metadata>developer</metadata><color>202020</color></text>
              <text name="dev"><pos>0.05 0.4</pos><size>0.3 0.05</size><metadata>developer</metadata><color>e0e0e0</color></text>
              <text name="genre"><pos>0.05 0.6</pos><size>0.3 0.05</size><metadata>genre</metadata><color>ffffff</color></text>
              <text name="genre-again"><pos>0.05 0.7</pos><size>0.3 0.05</size><metadata>genre</metadata><color>00000033</color></text>
            </view>
            """,
        )
        val result = EsdeThemeTranslator.translate(EsdeThemeParser().parse(fixture.root, listOf(nes)), options)
        val ids = result.spec.views.games!!.layers.map { it.id }
        assertTrue(ids.containsAll(listOf("text-title", "text-dev", "text-genre", "text-genre-again")))
        assertTrue(ids.none { it == "text-title-shadow" || it == "text-dev-shade" })
        assertEquals(
            setOf("title-shadow", "dev-shade"),
            result.report.notUsed.filter { it.note == EsdeTranslationNote.ShadowCopy }.mapNotNull { it.element?.name }.toSet(),
        )
    }

    @Test
    fun `a light theme with a dark color scheme imports that scheme's art`() {
        fixture.capabilities(colorSchemes = listOf("light", "dark"))
        fixture.theme(
            body = """
            <colorScheme name="light"><variables><bg>f4f4f4</bg><ink>303030</ink><tone>light</tone></variables></colorScheme>
            <colorScheme name="dark"><variables><bg>202020</bg><ink>303030</ink><tone>dark</tone></variables></colorScheme>
            <view name="gamelist">
              <image name="background"><pos>0 0</pos><size>1 1</size><path>./plain.png</path><color>${'$'}{bg}</color></image>
              <textlist name="games"><pos>0.55 0.1</pos><size>0.4 0.7</size><primaryColor>${'$'}{ink}</primaryColor></textlist>
              <image name="frame"><pos>0.05 0.6</pos><size>0.3 0.1</size><path>./art/${'$'}{tone}/frame.png</path></image>
            </view>
            """,
        )
        fixture.file("art/light/frame.png", "light")
        fixture.file("art/dark/frame.png", "dark")
        val read = EsdeThemeImport(temp.newFolder("themes")).translate(fixture.root, listOf(nes), EsdeThemeSelection(), options)
        read as EsdeReadOutcome.Read
        assertEquals("dark", read.model.selection.colorScheme)
        val frame = read.translation.spec.views.games!!.layers.filterIsInstance<ThemeLayer.Picture>().first { it.id == "image-frame" }
        assertEquals(ThemePicture.File("art/dark/frame.png"), frame.source)
        assertTrue(EsdeTranslationNote.DarkSchemeArt in read.translation.report.adjusted.map { it.note })
    }

    @Test
    fun `a grey accent leaves Jarn's accent in place, a colored one comes over`() {
        val look = JarnLooks.Default
        val grey = EsdeColorExtractor.pick(EsdeRawPalette(bg = Color(0xFFF4F4F4), textHigh = Color(0xFF303030), accent = Color(0xFFBBBBBB)), look)
        assertEquals(JarnPaletteMatch.SavedLook, grey.tier)
        assertEquals(look.resolvedColors.accent, grey.colors.accent)
        val red = EsdeColorExtractor.pick(EsdeRawPalette(bg = Color(0xFFF4F4F4), textHigh = Color(0xFF303030), accent = Color(0xFFE04040)), look)
        assertEquals(JarnPaletteMatch.AccentOnSavedLook, red.tier)
    }
}
