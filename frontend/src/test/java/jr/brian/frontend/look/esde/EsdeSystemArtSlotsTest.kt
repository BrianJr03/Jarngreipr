package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColors
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.systems.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which theme files fill the logo and art slots, and which per-system pictures stay the theme's own (#609). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeSystemArtSlotsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val n64 = EsdeSystemRef(name = "n64", fullName = "Nintendo 64")
    private val snes = EsdeSystemRef(name = "snes", fullName = "Super Nintendo")
    private val catalog = StubSystemCatalog(SystemDef("n64", "N64"), SystemDef("snes", "SNES"))
    private val options = EsdeTranslateOptions(
        fallbackColors = ThemeColors(
            bg = ThemeColor(0xFF000000.toInt()), surface = ThemeColor(0xFF111111.toInt()),
            raised = ThemeColor(0xFF222222.toInt()), textHigh = ThemeColor(0xFFFFFFFF.toInt()),
            textMid = ThemeColor(0xFFDDDDDD.toInt()), textLow = ThemeColor(0xFFBBBBBB.toInt()),
            accent = ThemeColor(0xFFFF8800.toInt()), danger = ThemeColor(0xFFFF4444.toInt()),
            success = ThemeColor(0xFF44FF44.toInt()),
        ),
        fallbackName = "Slots",
        systemsTopClear = 0.2f,
    )

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
        fixture.capabilities()
    }

    private fun model(body: String): EsdeThemeModel {
        fixture.theme(body = body)
        return EsdeThemeParser().parse(fixture.root, listOf(n64, snes))
    }

    private fun art(body: String) = EsdeArtFallback.systemArt(model(body), catalog).first.associateBy { it.jarnSystemId }

    private val artworkCarousel = """
        <view name="system">
          <carousel name="systems"><pos>0 0.3</pos><size>1 0.6</size>
            <staticImage>./art/${'$'}{system.theme}.jpg</staticImage><defaultImage>./art/_default.png</defaultImage></carousel>
          <image name="system-logo"><pos>0.5 0.1</pos><maxSize>0.3 0.1</maxSize><path>./logos/${'$'}{system.theme}.svg</path></image>
          <image name="system-background"><size>1 1</size><path>./shared/spacer.png</path></image>
        </view>
    """

    @Test
    fun `a logo image beats an artwork carousel for the logo slot`() {
        val n64Art = art(artworkCarousel).getValue("n64")

        assertEquals(listOf("./logos/n64.svg"), n64Art.logo)
        assertEquals(listOf("./art/n64.jpg", "./art/_default.png", "./shared/spacer.png"), n64Art.background)
    }

    @Test
    fun `an artwork carousel shows system art and its logo image stays the logo`() {
        val systems = EsdeThemeTranslator.translate(model(artworkCarousel), options).spec.views.systems!!

        assertEquals(ThemePicture.SystemArt(SystemArtKind.Art), systems.primary.art)
        val logo = systems.layers.single { it.id == "image-system-logo" } as ThemeLayer.Picture
        assertEquals(ThemePicture.SystemArt(SystemArtKind.Logo), logo.source)
    }

    @Test
    fun `logo names are matched however the theme spells them`() {
        listOf("logo", "system-logo", "Syslogo", "sys_logo", "systemlogo2", "console-logo").forEach {
            assertTrue(it, isEsdeLogoName(it))
        }
        listOf("background", "marquee", "controller").forEach { assertFalse(it, isEsdeLogoName(it)) }
    }

    @Test
    fun `a carousel of logo files still fills the logo slot`() {
        val body = """
            <view name="system">
              <carousel name="systems"><staticImage>./logos/${'$'}{system.theme}.svg</staticImage></carousel>
              <image name="systemlogo"><path>./logos/${'$'}{system.theme}.svg</path></image>
            </view>
        """
        assertEquals(listOf("./logos/n64.svg"), art(body).getValue("n64").logo)
        assertEquals(
            ThemePicture.SystemArt(SystemArtKind.Logo),
            EsdeThemeTranslator.translate(model(body), options).spec.views.systems!!.primary.art,
        )
    }

    @Test
    fun `per-system decoration keeps the theme's own files, not system art`() {
        val body = """
            <view name="system">
              <carousel name="systems"><staticImage>./logos/${'$'}{system.theme}.svg</staticImage></carousel>
              <image name="system-controllers-outline"><pos>0.9 0.8</pos><maxSize>0.3 0.25</maxSize>
                <path>./outlines/${'$'}{system.theme}.svg</path></image>
              <image name="handheld"><pos>0.4 0.3</pos><maxSize>0.05 0.1</maxSize>
                <path>./handhelds/${'$'}{system.theme}.png</path><default>./handhelds/default.png</default></image>
              <image name="promo"><pos>0.1 0.1</pos><size>0.2 0.2</size><path>./promo/${'$'}{system.theme}.png</path></image>
            </view>
        """
        val translation = EsdeThemeTranslator.translate(model(body), options)
        val layers = translation.spec.views.systems!!.layers.associateBy { it.id }

        val outline = layers.getValue("image-system-controllers-outline") as ThemeLayer.Picture
        assertEquals(mapOf("n64" to "outlines/n64.svg", "snes" to "outlines/snes.svg"), outline.perSystem)
        val handheld = layers.getValue("image-handheld") as ThemeLayer.Picture
        assertEquals(listOf(ThemePicture.File("handhelds/default.png")), handheld.sources())
        assertEquals(ThemePicture.File("handhelds/n64.png"), handheld.sourcesFor("n64").first())
        assertEquals(ThemePicture.File("handhelds/default.png"), handheld.sourcesFor("gba").first())
        val promo = layers.getValue("image-promo") as ThemeLayer.Picture
        assertEquals(ThemePicture.SystemArt(SystemArtKind.Art), promo.source)
        assertEquals("promo/snes.png", promo.perSystem["snes"])
    }

    @Test
    fun `a per-system logo or background stays Jarn's system art with no files of its own`() {
        val body = """
            <view name="system">
              <carousel name="systems"><staticImage>./logos/${'$'}{system.theme}.svg</staticImage></carousel>
              <image name="system-logo"><pos>0.5 0.1</pos><maxSize>0.3 0.1</maxSize><path>./logos/${'$'}{system.theme}.svg</path></image>
              <image name="system-background"><size>1 1</size><path>./bg/${'$'}{system.theme}.jpg</path></image>
            </view>
        """
        val layers = EsdeThemeTranslator.translate(model(body), options).spec.views.systems!!.layers.filterIsInstance<ThemeLayer.Picture>()

        assertTrue(layers.isNotEmpty())
        assertTrue(layers.all { it.perSystem.isEmpty() })
    }

    /** Cathode's shape: a per-system console room picture under the whole games view. */
    @Test
    fun `a full-screen picture under everything is the background even with a console path`() {
        val body = """
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.3</pos><size>0.4 0.6</size></textlist>
              <image name="bg"><pos>0 0</pos><size>1 1</size><path>./cabinets/images/${'$'}{system.theme}/console-bg.webp</path><zIndex>1</zIndex></image>
              <image name="logo"><pos>0.05 0.05</pos><maxSize>0.2 0.1</maxSize><path>./logos/${'$'}{system.theme}.svg</path></image>
            </view>
        """
        val layers = EsdeThemeTranslator.translate(model(body), options).spec.views.games!!.layers.associateBy { it.id }

        assertEquals(ThemePicture.SystemArt(SystemArtKind.Background), (layers.getValue("image-bg") as ThemeLayer.Picture).source)
    }

    private fun ThemeLayer.Picture.sources() = listOf(source) + fallbacks
}
