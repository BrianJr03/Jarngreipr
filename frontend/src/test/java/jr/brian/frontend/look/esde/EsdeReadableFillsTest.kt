package jr.brian.frontend.look.esde

import android.app.Application
import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColorRole
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeSize
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.model.theme.ThemeTintColors
import jr.brian.core.ui.theme.JarnLooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private val GOLD = ThemeColor(0xFFD4AF37.toInt())
private val NEAR_BLACK = ThemeColor(0xFF111111.toInt())
private val WHITE = ThemeColor(0xFFFFFFFF.toInt())

/**
 * Pass 2 of the #604 review, written from scratch (no theme XML is copied): near-black logos on a
 * gold band, the same logos once the band can't stay, an SVG shape the safety check refuses, and
 * a logo tint that doesn't read on a plain background.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeReadableFillsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val nes = EsdeSystemRef(name = "nes", fullName = "Nintendo Entertainment System")
    private val snes = EsdeSystemRef(name = "snes", fullName = "Super Nintendo")
    private val look = JarnLooks.Default
    private val options = EsdeTranslateOptions(look.colors.toThemeColors(), "Fixture", 0.2f)

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
        fixture.capabilities()
    }

    private fun translate(body: String, check: EsdePlainImageCheck = EsdePlainImageCheck.Unknown): EsdeTranslation {
        fixture.theme(body = body)
        val model = EsdeThemeParser().parse(fixture.root, listOf(nes, snes))
        return EsdeThemeTranslator.translate(model, options, plainCheck = check)
    }

    private fun image(name: String, vararg props: Pair<String, String>) =
        "<image name=\"$name\">" + props.joinToString("") { (k, v) -> "<$k>$v</$k>" } + "</image>"

    private val bandedTheme = """
        <view name="system">
          <carousel name="systems"><pos>0.5 0.6</pos><origin>0.5 0.5</origin><size>1 0.6</size></carousel>
          ${image("background", "pos" to "0 0", "size" to "1 1", "path" to "./img/fill.png", "color" to "000000", "zIndex" to "0")}
          ${image("fadeIn", "pos" to "0 0.15", "size" to "1 0.3", "path" to "./img/fill.png", "color" to "d4af3700", "colorEnd" to "d4af37", "gradientType" to "vertical", "zIndex" to "15")}
          ${image("band", "pos" to "0 0.45", "size" to "1 0.1", "path" to "./img/fill.png", "color" to "d4af37", "zIndex" to "15")}
          ${image("fadeOut", "pos" to "0 0.55", "size" to "1 0.3", "path" to "./img/fill.png", "color" to "d4af37", "colorEnd" to "d4af3700", "gradientType" to "vertical", "zIndex" to "15")}
        </view>
    """

    /** Elegance's systems view: bare logos tinted [tint] on gold bands, with or without titles. */
    private fun logoShelf(
        tint: ThemeTint?,
        showTitle: Boolean = false,
        accent: ThemeColor = GOLD,
        art: SystemArtKind = SystemArtKind.Logo,
        focusedTint: ThemeTint? = null,
    ): JarnThemeSpec {
        val spec = translate(bandedTheme).spec
        val view = spec.views.systems!!
        val shelf = (view.primary as ThemePrimary.Shelf).copy(
            art = ThemePicture.SystemArt(art),
            artTint = tint,
            focusedArtTint = focusedTint,
            showTitle = showTitle,
            itemSize = ThemeSize(0.26f, 0.39f),
            itemPlate = false,
        )
        return spec.copy(
            tokens = spec.tokens.copy(colors = look.colors.toThemeColors().copy(accent = accent)),
            views = spec.views.copy(systems = view.copy(primary = shelf)),
        )
    }

    private fun JarnThemeSpec.band(id: String) = views.systems!!.layers.first { it.id == id } as ThemeLayer.Panel

    private fun JarnThemeSpec.shelfTint() = (views.systems!!.primary as ThemePrimary.Shelf).artTint

    @Test
    fun `dark logos keep the gold band they read on`() {
        val (readable, _) = logoShelf(ThemeTint(NEAR_BLACK)).withReadableFills()

        listOf("image-fadeIn", "image-band", "image-fadeOut").forEach { assertEquals(it, ThemeColorRole.Accent, readable.band(it).color) }
        assertEquals(ThemeTint(NEAR_BLACK), readable.shelfTint())
    }

    @Test
    fun `a white focused tint keeps the dark logos on the gold band`() {
        val (readable, _) = logoShelf(ThemeTint(NEAR_BLACK), focusedTint = ThemeTint(ThemeColor(0xFFFFFFFF.toInt()))).withReadableFills()
        val shelf = readable.views.systems!!.primary as ThemePrimary.Shelf

        assertEquals(ThemeTint(NEAR_BLACK), shelf.artTint)
        assertEquals(ThemeTint(ThemeColor(0xFFFFFFFF.toInt())), shelf.focusedArtTint)
    }

    @Test
    fun `a focused tint that vanishes on the band drops both tints`() {
        val (readable, _) = logoShelf(ThemeTint(NEAR_BLACK), focusedTint = ThemeTint(GOLD)).withReadableFills()
        val shelf = readable.views.systems!!.primary as ThemePrimary.Shelf

        assertNull(shelf.artTint)
        assertNull(shelf.focusedArtTint)
    }

    @Test
    fun `when titles push the band to the surface the dark tint goes too`() {
        val (readable, changed) = logoShelf(ThemeTint(NEAR_BLACK), showTitle = true).withReadableFills()

        assertTrue(changed)
        assertEquals(ThemeColorRole.Surface, readable.band("image-band").color)
        assertNull(readable.shelfTint())
    }

    @Test
    fun `a light logo tint that reads on the surface stays when the band goes`() {
        val light = ThemeTint(ThemeColor(0xFFF0E0A0.toInt()))
        val (readable, _) = logoShelf(light, showTitle = true).withReadableFills()

        assertEquals(ThemeColorRole.Surface, readable.band("image-band").color)
        assertEquals(light, readable.shelfTint())
    }

    @Test
    fun `a dark tint on a dark band that text reads on is dropped`() {
        val (readable, changed) = logoShelf(ThemeTint(NEAR_BLACK), accent = ThemeColor(0xFF202A60.toInt())).withReadableFills()

        assertTrue(changed)
        assertEquals(ThemeColorRole.Accent, readable.band("image-band").color)
        assertNull(readable.shelfTint())
    }

    @Test
    fun `one system's tint that doesn't read drops the tint for all`() {
        val tint = ThemeTint(NEAR_BLACK, systems = mapOf("snes" to ThemeTintColors(ThemeColor(0xFFB09030.toInt()))))
        val (readable, _) = logoShelf(tint).withReadableFills()

        assertNull(readable.shelfTint())
    }

    @Test
    fun `systems left white never count against the tint`() {
        val tint = ThemeTint(NEAR_BLACK, systems = mapOf("snes" to ThemeTintColors(WHITE)))
        val (readable, _) = logoShelf(tint).withReadableFills()

        assertEquals(tint, readable.shelfTint())
    }

    @Test
    fun `a dark tint on artwork shades it on purpose and stays`() {
        val (readable, _) = logoShelf(ThemeTint(NEAR_BLACK), showTitle = true, art = SystemArtKind.Art).withReadableFills()

        assertEquals(ThemeTint(NEAR_BLACK), readable.shelfTint())
        assertEquals(ThemeColorRole.Surface, readable.band("image-band").color)
    }

    @Test
    fun `a tinted logo reads only with enough contrast against its backdrop`() {
        val gold = Color(GOLD.argb)
        assertTrue(tintReads(NEAR_BLACK, gold))
        assertFalse(tintReads(NEAR_BLACK, Color(0xFF1A2118)))
        assertFalse(tintReads(ThemeColor(0x00111111), gold))
    }

    @Test
    fun `an svg shape tinted per system that Jarn can't draw becomes a panel`() {
        fixture.file("nes/theme.xml", "<theme><include>../theme.xml</include><variables><band>19B65F</band></variables></theme>")
        fixture.file("snes/theme.xml", "<theme><include>../theme.xml</include><variables><band>2E69BE</band></variables></theme>")
        val body = """
            <view name="gamelist">
              <textlist name="games"><pos>0.05 0.15</pos><size>0.55 0.6</size></textlist>
              ${image("diagonal", "pos" to "0.625 0", "size" to "0.4 1", "path" to "./img/diagonal.svg", "color" to "${'$'}{band}")}
            </view>
        """
        val refused = translate(body, check = drawable(false)).spec.views.games!!.layers.first { it.id == "image-diagonal" }
        val drawn = translate(body, check = drawable(true)).spec.views.games!!.layers.first { it.id == "image-diagonal" }

        assertEquals(ThemeColorRole.Accent, (refused as ThemeLayer.Panel).color)
        assertTrue(drawn is ThemeLayer.Picture)
    }

    @Test
    fun `the sampled check tells drawable files from refused svgs`() {
        File(fixture.root, "img").mkdirs()
        File(fixture.root, "img/fill.png").writeText("x")
        File(fixture.root, "img/safe.svg").writeText("<svg viewBox=\"0 0 1 1\"><path d=\"M0 0H1V1Z\"/></svg>")
        File(fixture.root, "img/dtd.svg").writeText("<!DOCTYPE svg PUBLIC \"-//W3C//DTD SVG 1.1//EN\" \"x.dtd\"><svg/>")
        val check = EsdePlainImageCheck.sampled(fixture.root) { IntArray(1) }

        assertEquals(true, check.isDrawable("img/fill.png"))
        assertEquals(true, check.isDrawable("img/safe.svg"))
        assertEquals(false, check.isDrawable("img/dtd.svg"))
        assertNull(check.isDrawable("img/gone.svg"))
        assertNull(check.isDrawable("../outside.svg"))
    }

    private fun drawable(value: Boolean) = object : EsdePlainImageCheck {
        override fun isPlain(path: String): Boolean? = null
        override fun isDrawable(path: String): Boolean? = value
    }
}
