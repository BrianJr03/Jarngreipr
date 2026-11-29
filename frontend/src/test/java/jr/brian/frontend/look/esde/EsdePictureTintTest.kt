package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemeListColors
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.model.theme.ThemeTintColors
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.systems.SystemDef
import org.junit.Assert.assertEquals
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

private const val SAMPLE = 64 * 36
private val WHITE = 0xFFFFFFFF.toInt()

/**
 * #604: ES-DE colors pictures by multiplying them, and these are the shapes the reviewed themes
 * use, written from scratch (no theme XML is copied): media fading out through a see-through
 * gradient, a 20% black shadow, per-system tints, tinted carousel logos, SVG shapes, a bare `&` in
 * a label, and text lists on light or dark theme panels.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdePictureTintTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val nes = EsdeSystemRef(name = "nes", fullName = "Nintendo Entertainment System")
    private val snes = EsdeSystemRef(name = "snes", fullName = "Super Nintendo")
    private val options = EsdeTranslateOptions(JarnLooks.Default.colors.toThemeColors(), "Fixture", 0.2f)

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

    private fun EsdeTranslation.picture(id: String, games: Boolean = false): ThemeLayer.Picture {
        val view = if (games) spec.views.games!! else spec.views.systems!!
        return view.layers.first { it.id == id } as ThemeLayer.Picture
    }

    private val carousel = "<carousel name=\"systems\"><pos>0 0.4</pos><size>1 0.4</size></carousel>"

    @Test
    fun `media fading out through a see-through end keeps its gradient`() {
        val result = translate(
            """
            <view name="system">
              $carousel
              ${image("cover", "pos" to "0.1 0.1", "size" to "0.2 0.3", "imageType" to "screenshot", "gradientType" to "vertical", "colorEnd" to "11111100")}
            </view>
            """,
        )
        val cover = result.picture("image-cover")

        assertEquals(ThemeTint(ThemeColor(WHITE), end = ThemeColor(0x00111111), axis = ThemeAxis.Vertical), cover.tint)
    }

    @Test
    fun `a soft shadow keeps its faint black tint instead of drawing white`() {
        val result = translate(
            """
            <view name="system">
              $carousel
              ${image("shadow", "pos" to "0.1 0.1", "size" to "0.3 0.3", "path" to "./img/shadow.png", "color" to "00000033")}
            </view>
            """,
            check = { false },
        )

        assertEquals(ThemeTint(ThemeColor(0x33000000)), result.picture("image-shadow").tint)
    }

    @Test
    fun `a plain fill tinted per system stays a picture with each system's color`() {
        fixture.file("nes/theme.xml", "<theme><include>../theme.xml</include><variables><band>C43D41</band></variables></theme>")
        fixture.file("snes/theme.xml", "<theme><include>../theme.xml</include><variables><band>2040A0</band></variables></theme>")
        val result = translate(
            """
            <view name="system">
              $carousel
              ${image("header", "pos" to "0 0", "size" to "1 0.1", "path" to "./img/fill.png", "color" to "${'$'}{band}")}
            </view>
            """,
            check = { true },
        )
        val header = result.picture("image-header")

        assertEquals(ThemeColor(0xFFC43D41.toInt()), header.tint?.color)
        assertEquals(ThemeTintColors(ThemeColor(0xFF2040A0.toInt())), header.tint?.forSystem("snes"))
        assertEquals(ThemeTintColors(ThemeColor(0xFFC43D41.toInt())), header.tint?.forSystem("nes"))
    }

    @Test
    fun `an svg shape keeps its tint`() {
        val result = translate(
            """
            <view name="system">
              $carousel
              ${image("circle", "pos" to "0 0.5", "size" to "0.8 0.5", "path" to "./img/circle.svg", "color" to "DDAA00")}
            </view>
            """,
        )

        assertEquals(ThemeTint(ThemeColor(0xFFDDAA00.toInt())), result.picture("image-circle").tint)
    }

    @Test
    fun `carousel and grid image colors tint their logos`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.4</size><staticImage>./logos/${'$'}{system.theme}.svg</staticImage><imageColor>DDAA00</imageColor></carousel>
            </view>
            <view name="gamelist">
              <grid name="games"><pos>0 0.1</pos><size>1 0.8</size><imageColor>FFFFFF</imageColor><imageColorEnd>00000080</imageColorEnd><imageGradientType>vertical</imageGradientType></grid>
            </view>
            """,
        )
        val shelf = result.spec.views.systems!!.primary as ThemePrimary.Shelf
        val grid = result.spec.views.games!!.primary as ThemePrimary.Grid

        assertEquals(ThemeTint(ThemeColor(0xFFDDAA00.toInt())), shelf.artTint)
        assertEquals(ThemeTint(ThemeColor(WHITE), end = ThemeColor(0x80000000.toInt()), axis = ThemeAxis.Vertical), grid.artTint)
    }

    @Test
    fun `a white selected color leaves the focused logo untinted and greys the others`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.4</size><staticImage>./logos/${'$'}{system.theme}.svg</staticImage><imageColor>303030</imageColor><imageSelectedColor>ffffff</imageSelectedColor><unfocusedItemSaturation>0</unfocusedItemSaturation><unfocusedItemDimming>0.5</unfocusedItemDimming><unfocusedItemOpacity>1</unfocusedItemOpacity></carousel>
            </view>
            <view name="gamelist">
              <grid name="games"><pos>0 0.1</pos><size>1 0.8</size><imageColor>DDAA00</imageColor><imageSelectedColor>2040A0</imageSelectedColor><unfocusedItemDimming>1</unfocusedItemDimming></grid>
            </view>
            """,
        )
        val shelf = result.spec.views.systems!!.primary as ThemePrimary.Shelf
        val grid = result.spec.views.games!!.primary as ThemePrimary.Grid

        assertEquals(ThemeTint(ThemeColor(0xFF303030.toInt())), shelf.artTint)
        assertEquals(ThemeTint(ThemeColor(WHITE)), shelf.focusedArtTint)
        assertEquals(0f, shelf.unfocusedArtSaturation)
        assertEquals(0.5f, shelf.unfocusedArtDimming)
        assertEquals(ThemeTint(ThemeColor(0xFF2040A0.toInt())), grid.focusedArtTint)
        assertNull(grid.unfocusedArtSaturation)
        assertNull(grid.unfocusedArtDimming)
    }

    @Test
    fun `no selected color, or the same one, keeps the item tint on focus`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.4</size><imageColor>303030</imageColor></carousel>
            </view>
            <view name="gamelist">
              <grid name="games"><pos>0 0.1</pos><size>1 0.8</size><imageColor>DDAA00</imageColor><imageSelectedColor>DDAA00</imageSelectedColor></grid>
            </view>
            """,
        )

        assertNull((result.spec.views.systems!!.primary as ThemePrimary.Shelf).focusedArtTint)
        assertNull((result.spec.views.games!!.primary as ThemePrimary.Grid).focusedArtTint)
    }

    @Test
    fun `a bare ampersand in a label no longer hides the color schemes`() {
        fixture.file(
            "capabilities.xml",
            "<themeCapabilities><themeName>Amp</themeName><colorScheme name=\"mono\"><label>Black & White</label></colorScheme></themeCapabilities>",
        )
        val result = translate(
            """
            <colorScheme name="mono"><variables><shade>202020</shade></variables></colorScheme>
            <view name="system">
              $carousel
              ${image("shape", "pos" to "0 0", "size" to "0.5 0.2", "path" to "./img/shape.png", "color" to "${'$'}{shade}")}
            </view>
            """,
            check = { false },
        )

        assertEquals(ThemeTint(ThemeColor(0xFF202020.toInt())), result.picture("image-shape").tint)
    }

    @Test
    fun `a list on a light theme panel keeps the theme's own text, bar and the panel behind it`() {
        val result = translate(
            """
            <view name="gamelist">
              ${image("background", "pos" to "0 0", "size" to "1 1", "path" to "./img/page.png", "color" to "FBFBFB", "zIndex" to "0")}
              ${image("listPanel", "pos" to "0.05 0.05", "size" to "0.45 0.9", "path" to "./img/panel.svg", "zIndex" to "10")}
              <textlist name="games"><pos>0.08 0.1</pos><size>0.4 0.8</size><primaryColor>A0A0A0</primaryColor><selectorColor>404040</selectorColor><selectedColor>FFFFFF</selectedColor></textlist>
            </view>
            """,
        )
        val list = result.spec.views.games!!.primary as ThemePrimary.List

        assertEquals(
            ThemeListColors(
                surface = ThemeColor(0xFFFBFBFB.toInt()),
                text = ThemeColor(0xFFA0A0A0.toInt()),
                focusFill = ThemeColor(0xFF404040.toInt()),
                focusText = ThemeColor(WHITE),
            ),
            list.colors,
        )
    }

    @Test
    fun `a list over a white mask tinted dark reads the tint as its surface`() {
        val result = translate(
            """
            <view name="gamelist">
              ${image("mask", "pos" to "0 0", "size" to "1 1", "path" to "./img/mask.png", "color" to "1D1616", "zIndex" to "5")}
              <textlist name="games"><pos>0 0.2</pos><size>1 0.7</size><selectorColor>ED5353</selectorColor></textlist>
            </view>
            """,
            check = object : EsdePlainImageCheck {
                override fun isPlain(path: String) = false
                override fun tone(path: String) = WHITE
            },
        )
        val colors = (result.spec.views.games!!.primary as ThemePrimary.List).colors

        assertEquals(ThemeColor(0xFF1D1616.toInt()), colors?.surface)
        assertEquals(ThemeColor(0xFFED5353.toInt()), colors?.focusFill)
        assertNull(colors?.text)
    }

    @Test
    fun `a list over game media or nothing keeps Jarn's text`() {
        val result = translate(
            """
            <view name="gamelist">
              ${image("art", "pos" to "0 0", "size" to "1 1", "imageType" to "fanart", "zIndex" to "5")}
              <textlist name="games"><pos>0 0.2</pos><size>1 0.7</size></textlist>
            </view>
            """,
        )

        assertNull((result.spec.views.games!!.primary as ThemePrimary.List).colors)
    }

    @Test
    fun `a plain white file is never a system background`() {
        fixture.theme(
            body = """
            <view name="system">
              $carousel
              ${image("background", "pos" to "0 0", "size" to "1 1", "path" to "./img/white.png")}
            </view>
            """,
        )
        File(fixture.root, "img").mkdirs()
        File(fixture.root, "img/white.png").writeText("x")
        val model = EsdeThemeParser().parse(fixture.root, listOf(nes))
        val out = temp.newFolder("out")
        val copier = EsdeAssetCopier(fixture.root, out, scaler = { source, target, _, _, _ -> source.copyTo(target, overwrite = true).isFile })
        val result = EsdeThemeFallback.build(
            model, fixture.root, JarnLooks.Default, StubSystemCatalog(SystemDef("nes", "NES")), out,
            copier = copier,
            sampler = { IntArray(SAMPLE) { WHITE } },
        )

        assertTrue(result.systemArt["nes"]?.background == null)
    }
}
