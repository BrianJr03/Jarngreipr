package jr.brian.frontend.look.esde

import android.app.Application
import androidx.compose.ui.graphics.Color
import jr.brian.core.model.theme.JarnThemeDecodeResult
import jr.brian.core.model.theme.JarnThemeFormat
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeColorRole
import jr.brian.core.model.theme.ThemeColors
import jr.brian.core.model.theme.ThemeEdge
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.ui.theme.JARN_READABLE_CONTRAST
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.systems.SystemDef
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

private const val EPSILON = 0.001f
private const val SAMPLE = 64 * 36

/**
 * #587: the shapes CoinOPS, Elegance and Horizon use, written from scratch (no theme XML is
 * copied): a plain white PNG tinted into a background or band, tints on real art, a byte-order
 * mark, and text the layout leaves too little room for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeTintedFillTest {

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

    /** Elegance's shape: one white file tinted black for the page and gold for its bands. */
    private val bandedTheme = """
        <view name="system">
          <carousel name="systems"><pos>0.5 0.65</pos><origin>0.5 0.5</origin><size>1 0.6</size></carousel>
          ${image("background", "pos" to "0 0", "size" to "1 1", "path" to "./img/fill.png", "color" to "000000", "zIndex" to "0")}
          ${image("fadeIn", "pos" to "0 0.15", "size" to "1 0.3", "path" to "./img/fill.png", "color" to "d4af3700", "colorEnd" to "d4af37", "gradientType" to "vertical", "zIndex" to "15")}
          ${image("band", "pos" to "0 0.45", "size" to "1 0.1", "path" to "./img/fill.png", "color" to "d4af37", "zIndex" to "15")}
          ${image("fadeOut", "pos" to "0 0.55", "size" to "1 0.3", "path" to "./img/fill.png", "color" to "d4af37", "colorEnd" to "d4af3700", "gradientType" to "vertical", "zIndex" to "15")}
        </view>
    """

    @Test
    fun `a plain file tinted in several colors becomes panels in the nearest roles`() {
        val result = translate(bandedTheme)
        val layers = result.spec.views.systems!!.layers.associateBy { it.id }

        val page = layers.getValue("image-background") as ThemeLayer.Panel
        assertEquals(ThemeColorRole.Bg, page.color)
        assertNull(page.fade)
        assertEquals(ThemeColorRole.Accent, (layers.getValue("image-band") as ThemeLayer.Panel).color)
        assertEquals(ThemeEdge.Top, (layers.getValue("image-fadeIn") as ThemeLayer.Panel).fade?.edge)
        assertEquals(ThemeEdge.Bottom, (layers.getValue("image-fadeOut") as ThemeLayer.Panel).fade?.edge)
        assertTrue(result.spec.views.systems!!.layers.none { it is ThemeLayer.Picture })
        assertTrue("img/fill.png" !in result.assets)
        assertTrue(EsdeTranslationNote.TintedFillAsPanel in result.report.adjusted.mapNotNull { it.note })
    }

    /** Horizon's shape: a tiled white file tinted red to faint red, and a half black overlay. */
    @Test
    fun `pixels that read as one flat color make a fill, with its alpha and fade`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.75 0.5</pos><origin>0.5 0.5</origin><size>0.35 0.7</size></textlist>
              ${image("page", "pos" to "0 0", "size" to "1 1", "path" to "./img/tile.png", "tile" to "true", "color" to "c43d41", "colorEnd" to "c43d414D", "gradientType" to "vertical", "zIndex" to "1")}
              ${image("dim", "pos" to "0 0", "size" to "1 1", "path" to "./img/dim.png", "color" to "00000080", "zIndex" to "3")}
            </view>
            """,
            check = { true },
        )
        val layers = result.spec.views.games!!.layers.associateBy { it.id }

        val page = layers.getValue("image-page") as ThemeLayer.Panel
        assertEquals(ThemeColorRole.Accent, page.color)
        assertEquals(1f, page.opacity, EPSILON)
        assertEquals(ThemeEdge.Bottom, page.fade?.edge)
        val dim = layers.getValue("image-dim") as ThemeLayer.Panel
        assertEquals(ThemeColorRole.Bg, dim.color)
        assertEquals(0.5f, dim.opacity, 0.01f)
    }

    /** CoinOPS's shape: a grey tint on a real overlay picture. */
    @Test
    fun `a tint on real art keeps the art and its tint`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.4</size></carousel>
              ${image("overlay", "pos" to "0 0", "size" to "1 1", "path" to "./img/overlay.png", "color" to "959595FF", "zIndex" to "10")}
              ${image("logo", "pos" to "0.5 0.1", "size" to "0.2 0.1", "path" to "./img/logo.png", "color" to "FFFFFF")}
            </view>
            """,
            check = { false },
        )
        val overlay = result.spec.views.systems!!.layers.first { it.id == "image-overlay" } as ThemeLayer.Picture
        assertEquals(ThemePicture.File("img/overlay.png"), overlay.source)
        assertEquals(ThemeTint(ThemeColor(0xFF959595.toInt())), overlay.tint)
        val logo = result.spec.views.systems!!.layers.first { it.id == "image-logo" } as ThemeLayer.Picture
        assertNull(logo.tint)
        assertTrue(result.report.adjusted.none { it.note == EsdeTranslationNote.TintNotUsed })
    }

    @Test
    fun `an unreadable single tint stays a picture`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.4</size></carousel>
              ${image("photo", "pos" to "0 0", "size" to "1 1", "path" to "./img/photo.jpg", "color" to "202020")}
            </view>
            """,
        )
        assertTrue(result.spec.views.systems!!.layers.single() is ThemeLayer.Picture)
    }

    @Test
    fun `near uniform pixels are a fill and art is not`() {
        val white = 0xFFFFFFFF.toInt()
        assertTrue(isNearUniform(IntArray(SAMPLE) { white }))
        assertTrue(isNearUniform(IntArray(SAMPLE) { if (it % 50 == 0) 0xFFF0F0F0.toInt() else white }))
        assertFalse(isNearUniform(IntArray(SAMPLE) { if (it % 2 == 0) 0 else white }))
        assertFalse(isNearUniform(IntArray(SAMPLE) { i -> (0xFF shl 24) or ((i * 255 / SAMPLE) * 0x010101) }))
        assertFalse(isNearUniform(IntArray(0)))
    }

    @Test
    fun `the sampled check reads each file once and cannot tell for svg or missing files`() {
        File(fixture.root, "img").mkdirs()
        File(fixture.root, "img/fill.png").writeText("x")
        File(fixture.root, "img/logo.svg").writeText("<svg/>")
        var reads = 0
        val check = EsdePlainImageCheck.sampled(fixture.root) { reads++; IntArray(SAMPLE) { 0xFFFFFFFF.toInt() } }
        assertEquals(true, check.isPlain("img/fill.png"))
        assertEquals(true, check.isPlain("img/fill.png"))
        assertNull(check.isPlain("img/logo.svg"))
        assertNull(check.isPlain("img/gone.png"))
        assertNull(check.isPlain("../outside.png"))
        assertEquals(1, reads)
    }

    @Test
    fun `an accent fill behind the list falls back to a readable Jarn color`() {
        val translation = translate(bandedTheme)
        val colors = look.colors.toThemeColors().copy(accent = ThemeColor(0xFFD4AF37.toInt()))
        val spec = translation.spec.copy(tokens = translation.spec.tokens.copy(colors = colors))
        val (readable, changed) = spec.withReadableFills()

        assertTrue(changed)
        val view = readable.views.systems!!
        assertEquals(ThemeColorRole.Bg, (view.layers.first { it.id == "image-background" } as ThemeLayer.Panel).color)
        assertReadableBehindList(view, colors)
    }

    @Test
    fun `a dark accent fill that text reads on stays`() {
        val translation = translate(bandedTheme)
        val colors = look.colors.toThemeColors().copy(accent = ThemeColor(0xFF202A60.toInt()))
        val spec = translation.spec.copy(tokens = translation.spec.tokens.copy(colors = colors))
        val (readable, changed) = spec.withReadableFills()

        assertFalse(changed)
        assertEquals(ThemeColorRole.Accent, (readable.views.systems!!.layers.first { it.id == "image-band" } as ThemeLayer.Panel).color)
    }

    @Test
    fun `a shared tinted fill is never a system background or the sampled palette background`() {
        fixture.theme(
            body = """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.4</size></carousel>
              ${image("background", "pos" to "0 0", "size" to "1 1", "path" to "./img/fill.png", "color" to "000000")}
              ${image("art", "pos" to "0 0", "size" to "1 1", "path" to "./art/${'$'}{system.theme}.jpg")}
            </view>
            """,
        )
        val model = EsdeThemeParser().parse(fixture.root, listOf(nes, snes))
        val catalog = StubSystemCatalog(SystemDef("nes", "NES"), SystemDef("snes", "SNES"))
        val (art, _) = EsdeArtFallback.systemArt(model, catalog)

        assertEquals(listOf("./art/nes.jpg"), art.first { it.esdeName == "nes" }.background)
        assertEquals(listOf("./art/snes.jpg"), art.first { it.esdeName == "snes" }.background)
    }

    @Test
    fun `a file starting with a byte order mark parses`() {
        fixture.file("parts/meta.xml", "﻿<theme><view name=\"gamelist\"><text name=\"title\"><metadata>name</metadata></text></view></theme>")
        fixture.theme(body = "<include>./parts/meta.xml</include>")
        val model = EsdeThemeParser().parse(fixture.root, listOf(nes))

        assertTrue(model.issues.isEmpty())
        assertTrue(model.systems.values.first().views[EsdeView.Gamelist]?.elements?.keys?.any { it.name == "title" } == true)
    }

    @Test
    fun `text too short for one line grows where it can and is dropped where it would cover other text`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.3</pos><size>0.45 0.6</size></textlist>
              <text name="label"><pos>0.05 0.2</pos><size>0.3 0.015</size><text>Favorite</text></text>
              <text name="crowded"><pos>0.05 0.5</pos><size>0.3 0.015</size><metadata>genre</metadata></text>
              <text name="below"><pos>0.05 0.4</pos><size>0.3 0.2</size><metadata>developer</metadata></text>
            </view>
            """,
        )
        val ids = result.spec.views.games!!.layers.map { it.id }

        assertTrue("text-label" in ids)
        assertTrue("text-crowded" !in ids)
        val label = result.spec.views.games!!.layers.first { it.id == "text-label" }
        assertTrue(label.rect.height * ESDE_REFERENCE_STAGE_DP >= 16f - EPSILON)
        assertTrue(result.report.notUsed.any { it.element?.name == "crowded" && it.note == EsdeTranslationNote.TextTooSmall })
        assertTrue(result.report.translated.none { it.element?.name == "crowded" })
    }

    @Test
    fun `an import leaves no full screen tinted picture and keeps the list readable`() {
        fixture.theme(body = bandedTheme)
        val themes = temp.newFolder("themes")
        val catalog = StubSystemCatalog(SystemDef("nes", "NES"))
        val outcome = EsdeThemeImport(themes, EsdeImportFallback.readable(look, catalog), plainCheck = { EsdePlainImageCheck { true } })
            .run(fixture.root, listOf(nes), EsdeThemeSelection(), options) as EsdeImportOutcome.Imported

        val installed = (JarnThemeFormat.decode(File(outcome.folder, "theme.json").readText()) as JarnThemeDecodeResult.Decoded).spec
        val view = installed.views.systems!!
        assertTrue(view.layers.none { it is ThemeLayer.Picture && it.rect.width >= 1f && it.rect.height >= 1f })
        assertReadableBehindList(view, installed.tokens.colors)
    }

    private fun assertReadableBehindList(view: ViewSpec, colors: ThemeColors) {
        view.layers.filterIsInstance<ThemeLayer.Panel>().forEach { panel ->
            val fill = when (panel.color) {
                ThemeColorRole.Accent -> colors.accent
                ThemeColorRole.Surface -> colors.surface
                else -> colors.bg
            }
            val ratio = jarnContrastRatio(Color(fill.argb), Color(colors.textHigh.argb))
            assertTrue("${panel.id} reads at $ratio", ratio >= JARN_READABLE_CONTRAST || panel.color != ThemeColorRole.Accent)
        }
    }
}
