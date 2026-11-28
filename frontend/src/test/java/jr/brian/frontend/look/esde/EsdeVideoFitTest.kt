package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.ui.theme.JarnLooks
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
 * #605: imported videos fit their frames. Written from scratch (no theme XML is copied): video
 * fit modes, theme loops that aren't the game's video, and a cabinet frame squeezed with the
 * video showing through its screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeVideoFitTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val nes = EsdeSystemRef(name = "nes", fullName = "Nintendo Entertainment System")
    private val options = EsdeTranslateOptions(JarnLooks.Default.colors.toThemeColors(), "Fixture", 0.2f)

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
        fixture.capabilities()
    }

    private fun translate(body: String): EsdeTranslation {
        fixture.theme(body = body)
        return EsdeThemeTranslator.translate(EsdeThemeParser().parse(fixture.root, listOf(nes)), options)
    }

    private fun EsdeTranslation.games() = spec.views.games!!.layers.associateBy { it.id }
    private fun EsdeTranslation.left(note: EsdeTranslationNote) = report.notUsed.filter { it.note == note }.mapNotNull { it.element?.name }
    private fun EsdeTranslation.changed(note: EsdeTranslationNote) = report.adjusted.filter { it.note == note }.mapNotNull { it.element?.name }

    @Test
    fun `max size fits the video, crop size crops it and size fills it`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="list"><pos>0.5 0.1</pos><size>0.45 0.7</size></textlist>
              <video name="fitted"><pos>0.05 0.1</pos><maxSize>0.4 0.5</maxSize><imageType>screenshot</imageType></video>
              <video name="cropped"><pos>0.05 0.6</pos><cropSize>0.2 0.2</cropSize><imageType>screenshot</imageType></video>
              <video name="filled"><pos>0.25 0.6</pos><size>0.2 0.2</size><imageType>screenshot</imageType></video>
            </view>
            """,
        )
        val games = result.games()
        assertEquals(ThemeFit.Fit, (games.getValue("video-fitted") as ThemeLayer.Video).fit)
        assertEquals(ThemeFit.Crop, (games.getValue("video-cropped") as ThemeLayer.Video).fit)
        assertEquals(ThemeFit.Fill, (games.getValue("video-filled") as ThemeLayer.Video).fit)
        assertEquals(0.5f, games.getValue("video-fitted").rect.height, EPSILON)
    }

    @Test
    fun `a theme's own loop is never the game's video`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="list"><pos>0.5 0.1</pos><size>0.45 0.7</size></textlist>
              <image name="still"><pos>0 0</pos><size>1 1</size><path>./art/still.png</path><zIndex>2</zIndex></image>
              <video name="loop"><pos>0 0</pos><cropSize>1 1</cropSize><path>./art/loop.mp4</path><zIndex>3</zIndex></video>
              <video name="strip"><pos>0 0.1</pos><size>1 0.01</size><path>./art/strip.mp4</path><defaultImage>./art/strip.png</defaultImage></video>
              <video name="clip"><pos>0.05 0.2</pos><maxSize>0.4 0.4</maxSize><imageType>screenshot</imageType><zIndex>5</zIndex></video>
            </view>
            """,
        )
        val games = result.games()
        assertTrue("video-loop" !in games)
        assertEquals(listOf("loop"), result.left(EsdeTranslationNote.ThemeVideoNotPlayed))
        val strip = games.getValue("video-strip") as ThemeLayer.Picture
        assertEquals(ThemePicture.File("art/strip.png"), strip.source)
        assertEquals(ThemeFit.Fill, strip.fit)
        assertEquals(listOf("strip"), result.changed(EsdeTranslationNote.ThemeVideoAsStill))
        assertEquals(listOf("video-clip"), games.values.filterIsInstance<ThemeLayer.Video>().map { it.id })
        assertTrue("art/loop.mp4" !in result.assets)
    }

    /** CoinOPS's shape: a full-screen cabinet over the video, details reaching under the hint bar. */
    @Test
    fun `a squeezed cabinet keeps the video inside its screen`() {
        val result = translate(
            """
            <view name="gamelist">
              <carousel name="wheel"><pos>0.66 0</pos><size>0.3 1</size><type>vertical</type><imageType>marquee</imageType></carousel>
              <image name="backdrop"><pos>0 0</pos><size>1 1</size><path>./art/backdrop.png</path><zIndex>10</zIndex></image>
              <video name="screen"><pos>0.3 0.54</pos><maxSize>0.36 0.52</maxSize><origin>0.5 0.5</origin><imageType>screenshot</imageType><zIndex>30</zIndex></video>
              <image name="cabinet"><pos>0 0</pos><size>1 1</size><path>./art/cabinet.png</path><zIndex>35</zIndex></image>
              <text name="title"><pos>0.01 0.95</pos><size>0.43 0.05</size><metadata>name</metadata><zIndex>65</zIndex></text>
            </view>
            """,
        )
        val games = result.games()
        val screen = games.getValue("video-screen") as ThemeLayer.Video
        val cabinet = games.getValue("image-cabinet").rect
        val hole = ThemeRect(0.3f, 0.54f, 0.36f, 0.52f, originX = 0.5f, originY = 0.5f)

        assertTrue(EsdeTranslationNote.FittedAboveHints in result.report.adjusted.mapNotNull { it.note })
        assertTrue(cabinet.height < 1f)
        assertEquals(ThemeFit.Fit, screen.fit)
        assertEquals(hole.top() * cabinet.height, screen.rect.top() - cabinet.top(), EPSILON)
        assertEquals(hole.height * cabinet.height, screen.rect.height, EPSILON)
        assertEquals(hole.left(), screen.rect.left(), EPSILON)
        assertTrue(screen.rect.top() + screen.rect.height <= cabinet.top() + cabinet.height)
        assertEquals(1f, games.getValue("image-backdrop").rect.height, EPSILON)
    }

    @Test
    fun `a full-width band with nothing under it stays put when the layout is squeezed`() {
        val result = translate(
            """
            <view name="gamelist">
              <textlist name="list"><pos>0.5 0.1</pos><size>0.45 0.7</size></textlist>
              <image name="bar"><pos>0 0.9</pos><size>1 0.1</size><path>./art/bar.png</path><zIndex>60</zIndex></image>
              <text name="title"><pos>0.01 0.95</pos><size>0.43 0.05</size><metadata>name</metadata><zIndex>65</zIndex></text>
            </view>
            """,
        )
        assertEquals(0.9f, result.games().getValue("image-bar").rect.top(), EPSILON)
    }
}
