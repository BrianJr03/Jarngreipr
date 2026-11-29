package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.frontend.library.scan.StubSystemCatalog
import jr.brian.frontend.library.systems.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val EPSILON = 0.001f

/**
 * #588: the layout shapes of CoinOPS, Elegance and Horizon that drifted from ES-DE, written from
 * scratch (no theme XML is copied): rotated parts, origin-anchored text, labels whose value is
 * left out, per-system overlays and a wheel wider than the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeLayoutFidelityTest {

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

    private fun translate(body: String): EsdeTranslation {
        fixture.theme(body = body)
        return EsdeThemeTranslator.translate(EsdeThemeParser().parse(fixture.root, listOf(nes, snes)), options)
    }

    private fun EsdeTranslation.left(note: EsdeTranslationNote) = report.notUsed.filter { it.note == note }.mapNotNull { it.element?.name }
    private fun EsdeTranslation.changed(note: EsdeTranslationNote) = report.adjusted.filter { it.note == note }.mapNotNull { it.element?.name }

    @Test
    fun `rotated parts are left out and said so, whole turns are not`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.3</pos><size>0.4 0.6</size></textlist>
              <text name="played"><pos>0.86 0.4</pos><size>0.25 0.08</size><rotation>90</rotation><text>Played</text></text>
              <image name="logo"><pos>0.03 0.2</pos><size>0.17 0.07</size><rotation>-90</rotation><path>./logo.svg</path></image>
              <text name="upright"><pos>0.05 0.8</pos><size>0.3 0.06</size><rotation>360</rotation><metadata>genre</metadata></text>
            </view>
            """,
        )
        assertEquals(listOf("played", "logo"), result.left(EsdeTranslationNote.Rotated))
        assertEquals(listOf("text-upright"), result.spec.views.games!!.layers.map { it.id })
    }

    @Test
    fun `text with no width keeps to the edge its origin anchors, whatever its alignment says`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.3</pos><size>0.4 0.6</size></textlist>
              <text name="right"><pos>0.6 0.1</pos><origin>1 0</origin><fontSize>0.05</fontSize><metadata>developer</metadata></text>
              <text name="middle"><pos>0.5 0.8</pos><origin>0.5 0</origin><fontSize>0.05</fontSize><metadata>genre</metadata></text>
              <text name="wild"><pos>0.6 0.9</pos><origin>6 0</origin><fontSize>0.05</fontSize><metadata>publisher</metadata></text>
              <text name="told"><pos>0.6 0.2</pos><origin>1 0</origin><fontSize>0.05</fontSize><horizontalAlignment>left</horizontalAlignment><metadata>players</metadata></text>
            </view>
            """,
        )
        val layers = result.spec.views.games!!.layers.filterIsInstance<ThemeLayer.Text>().associateBy { it.id }
        val right = layers.getValue("text-right")
        assertEquals(ThemeAlign.End, right.align)
        assertEquals(0.6f, right.rect.left() + right.rect.width, EPSILON)
        assertEquals(ThemeAlign.Center, layers.getValue("text-middle").align)
        val wild = layers.getValue("text-wild")
        assertEquals(1f, wild.rect.originX, EPSILON)
        assertTrue(wild.rect.left() >= 0f)
        assertEquals(ThemeAlign.End, layers.getValue("text-told").align)
    }

    @Test
    fun `labels go with their left out value, by name or by an empty row`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="games"><pos>0.5 0.3</pos><size>0.4 0.6</size></textlist>
              <text name="fave1"><pos>0.62 0.1</pos><size>0.2 0.05</size><metadata>favorite</metadata></text>
              <text name="fave2"><pos>0.6 0.1</pos><origin>1 0</origin><size>0.2 0.05</size><text>Favorites:</text></text>
              <text name="playTime"><pos>0.05 0.75</pos><size>0.15 0.05</size><text>Play Time:</text></text>
              <text name="playTimeNumber"><pos>0.21 0.75</pos><size>0.15 0.05</size><metadata>playtime</metadata></text>
              <text name="dev"><pos>0.05 0.85</pos><size>0.15 0.05</size><text>Developer:</text></text>
              <text name="developer"><pos>0.21 0.85</pos><size>0.2 0.05</size><metadata>developer</metadata></text>
              <text name="kid1"><pos>0.62 0.2</pos><size>0.2 0.05</size><metadata>kidgame</metadata></text>
              <text name="kid2"><pos>0.6 0.2</pos><origin>1 0</origin><size>0.2 0.05</size><text>Child Safe:</text></text>
              <text name="alone"><pos>0.6 0.5</pos><size>0.2 0.05</size><text>Status:</text></text>
              <text name="motto"><pos>0.05 0.05</pos><size>0.3 0.05</size><text>Have fun</text></text>
            </view>
            """,
        )
        val ids = result.spec.views.games!!.layers.map { it.id }
        assertEquals(listOf("fave2", "playTime", "kid2", "alone"), result.left(EsdeTranslationNote.LabelWithoutValue))
        assertTrue("text-dev" in ids && "text-developer" in ids && "text-motto" in ids)
        assertTrue(result.report.translated.none { it.element?.name == "fave2" })
    }

    /** CoinOPS's shape: a per-system cabinet frame over the video, and a per-system background under everything. */
    @Test
    fun `a per-system frame over smaller parts is an overlay, not the system background`() {
        val result = translate(
            """
            <view name="gamelist">
              <carousel name="wheel"><pos>0 0</pos><size>1 1</size><type>verticalWheel</type><imageType>marquee</imageType><zIndex>50</zIndex></carousel>
              <image name="backgroundpromo"><pos>0 0</pos><size>1 1</size><path>./fanart/${'$'}{system.theme}.jpg</path><zIndex>9</zIndex></image>
              <video name="clip"><pos>0.3 0.5</pos><maxSize>0.35 0.45</maxSize><imageType>screenshot</imageType><zIndex>30</zIndex></video>
              <image name="cabinet"><pos>0 0</pos><size>1 1</size><path>./cabinets/${'$'}{system.theme}.png</path><default>./cabinets/any.png</default><zIndex>35</zIndex></image>
              <image name="frame"><pos>0 0</pos><size>1 1</size><path>./frames/${'$'}{system.theme}.png</path><zIndex>36</zIndex></image>
            </view>
            """,
        )
        val layers = result.spec.views.games!!.layers.associateBy { it.id }
        assertEquals(ThemePicture.SystemArt(SystemArtKind.Background), (layers.getValue("image-backgroundpromo") as ThemeLayer.Picture).source)
        val cabinet = layers.getValue("image-cabinet") as ThemeLayer.Picture
        assertEquals(ThemePicture.File("cabinets/any.png"), cabinet.source)
        assertEquals(mapOf("nes" to "cabinets/nes.png", "snes" to "cabinets/snes.png"), cabinet.perSystem)
        val frame = layers.getValue("image-frame") as ThemeLayer.Picture
        assertEquals(mapOf("nes" to "frames/nes.png", "snes" to "frames/snes.png"), frame.perSystem)
        assertEquals(listOf("cabinet"), result.changed(EsdeTranslationNote.PerSystemOverlayAsDefault))
        assertEquals(emptyList<String>(), result.left(EsdeTranslationNote.DiffersPerSystem))

        val catalog = StubSystemCatalog(SystemDef("nes", "NES"), SystemDef("snes", "SNES"))
        val (art, _) = EsdeArtFallback.systemArt(EsdeThemeParser().parse(fixture.root, listOf(nes, snes)), catalog)
        assertEquals(listOf("./fanart/nes.jpg"), art.first { it.esdeName == "nes" }.background)
    }

    /** CoinOPS's shape: a vertical wheel 1.45 screens wide. */
    @Test
    fun `a wheel wider than the screen becomes a vertical shelf on its column`() {
        val result = translate(
            """
            <view name="gamelist">
              <carousel name="wheel"><pos>0 0</pos><size>1.45 1</size><type>verticalWheel</type><imageType>marquee</imageType>
                <itemSize>0.15 0.125</itemSize><itemScale>1.5</itemScale></carousel>
            </view>
            """,
        )
        val shelf = result.spec.views.games!!.primary as ThemePrimary.Shelf
        assertTrue(shelf.box.left() >= 0f)
        assertTrue(shelf.box.left() + shelf.box.width <= 1f + EPSILON)
        assertTrue(shelf.box.top() + shelf.box.height <= 1f + EPSILON)
        assertEquals(ThemeAxis.Vertical, shelf.axis)
        // Centered in the 1.45 wide box, the wheel's column is the middle of that box.
        assertEquals(0.725f, shelf.box.left() + shelf.box.width / 2f, EPSILON)
        assertEquals(listOf("wheel"), result.changed(EsdeTranslationNote.WheelAsShelf))
        assertEquals(0.225f, shelf.itemSize!!.width, EPSILON)
        assertEquals(0.1875f, shelf.itemSize!!.height, EPSILON)
    }
}
