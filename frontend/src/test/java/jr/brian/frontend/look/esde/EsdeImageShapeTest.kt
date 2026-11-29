package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeTextRole
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.ui.theme.JarnLooks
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

private const val EPSILON = 0.002f

/**
 * #608: a side ES-DE leaves at zero takes the picture's own shape, a part the narrow block leaves
 * alone follows its moved frame, narrow videos stay on screen, and thin lists step their text down.
 * Synthetic themes only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeImageShapeTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var fixture: EsdeThemeFixture
    private val nes = EsdeSystemRef(name = "nes", fullName = "Nintendo Entertainment System")
    private val options = EsdeTranslateOptions(JarnLooks.Default.colors.toThemeColors(), "Fixture", 0.2f)

    /** Every picture in these themes is a 16:9 frame, a 2:1 strip or a square badge. */
    private val shapes = object : EsdePlainImageCheck {
        override fun isPlain(path: String): Boolean? = null
        override fun aspect(path: String): Float? = when {
            "frame" in path -> 16f / 9f
            "strip" in path -> 2f
            "badge" in path -> 1f
            else -> null
        }
    }

    @Before
    fun setUp() {
        fixture = EsdeThemeFixture(temp.newFolder("theme"))
    }

    private fun translate(body: String, aspectRatios: List<String> = listOf("16:9", "4:3")): ViewSpec {
        fixture.capabilities(aspectRatios = aspectRatios)
        fixture.theme(body = body)
        return EsdeThemeParser().translate(fixture.root, listOf(nes), EsdeThemeSelection(), options, shapes).spec.views.games!!
    }

    private val list = """<textlist name="games"><pos>0.6 0.1</pos><size>0.35 0.7</size></textlist>"""

    @Test
    fun `a zero width or height comes from the picture's own shape`() {
        val games = translate(
            """
            <view name="gamelist">
              $list
              <image name="tall"><pos>0 0</pos><size>0 0.5</size><path>./art/strip.png</path></image>
              <image name="wide"><pos>0 0.4</pos><size>0.4 0</size><path>./art/strip.png</path></image>
              <image name="unknown"><pos>0.3 0.6</pos><size>0 0.2</size><path>./art/other.png</path></image>
            </view>
            """,
            aspectRatios = listOf("16:9"),
        )
        val layers = games.layers.associateBy { it.id }
        val screen = 16f / 9f
        assertEquals(0.5f * 2f / screen, layers.getValue("image-tall").rect.width, EPSILON)
        assertEquals(0.4f / (2f / screen), layers.getValue("image-wide").rect.height, EPSILON)
        assertEquals(0.2f, layers.getValue("image-unknown").rect.height, EPSILON)
    }

    /** CoinOPS's shape: a cabinet `size 0 1` in the 4:3 block, a handheld video only placed for 16:9. */
    @Test
    fun `on a narrow screen a frame sized from its picture keeps the video in its hole`() {
        val games = translate(
            """
            <view name="gamelist">
              $list
              <video name="screen"><pos>0.3 0.5</pos><maxSize>0.36 0.4</maxSize><origin>0.5 0.5</origin><imageType>screenshot</imageType><zIndex>30</zIndex></video>
              <image name="cabinet"><pos>0 0</pos><size>1 1</size><path>./art/frame.png</path><zIndex>35</zIndex></image>
            </view>
            <aspectRatio name="4:3">
              <view name="gamelist"><image name="cabinet"><pos>-0.07 0</pos><size>0 1</size></image></view>
            </aspectRatio>
            """,
        )
        val narrow = games.narrow!!.layers.associateBy { it.id }
        val cabinet = narrow.getValue("image-cabinet").rect
        val wideScreen = games.layers.single { it.id == "video-screen" }.rect
        val screen = narrow.getValue("video-screen").rect

        assertEquals(4f / 3f, cabinet.width, EPSILON)
        assertEquals(-0.07f, cabinet.left(), EPSILON)
        assertEquals(-0.07f + wideScreen.left() * cabinet.width, screen.left(), EPSILON)
        assertEquals(wideScreen.width * cabinet.width, screen.width, EPSILON)
        assertEquals(wideScreen.top(), screen.top(), EPSILON)
    }

    /** Cathode's shape: the 4:3 block places the video past the right edge. */
    @Test
    fun `a narrow video past the edge is cut to the screen`() {
        val games = translate(
            """
            <view name="gamelist">
              $list
              <video name="clip"><pos>0.77 0.34</pos><maxSize>0.4 0.36</maxSize><origin>0.5 0.5</origin><imageType>screenshot</imageType></video>
            </view>
            <aspectRatio name="4:3">
              <view name="gamelist"><video name="clip"><pos>0.765 0.34</pos><maxSize>0.56 0.38</maxSize></video></view>
            </aspectRatio>
            """,
        )
        val clip = games.narrow!!.layers.single { it.id == "video-clip" }.rect

        assertEquals(1f, clip.left() + clip.width, EPSILON)
        assertEquals(0.765f - 0.28f, clip.left(), EPSILON)
        assertTrue(games.layers.single { it.id == "video-clip" }.rect.let { it.left() + it.width <= 1f })
    }

    /** Escape's shape: a 0.2 wide list in a small font. */
    @Test
    fun `a thin list in a small font steps its row text down`() {
        val thin = translate(
            """<view name="gamelist"><textlist name="games"><pos>0.05 0.1</pos><size>0.2 0.7</size><fontSize>0.03</fontSize></textlist></view>""",
            aspectRatios = listOf("16:9"),
        )
        assertEquals(ThemeTextRole.CaptionStrong, (thin.primary as ThemePrimary.List).rowStyle)

        val roomy = translate(
            """<view name="gamelist"><textlist name="games"><pos>0.05 0.1</pos><size>0.45 0.7</size><fontSize>0.03</fontSize></textlist></view>""",
            aspectRatios = listOf("16:9"),
        )
        assertNull((roomy.primary as ThemePrimary.List).rowStyle)
    }

    @Test
    fun `an svg's shape comes from its view box or its size`() {
        val box = fixture.file("a.svg", """<?xml version="1.0"?><svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 100"></svg>""")
        val sized = fixture.file("b.svg", """<svg width="50" height="200" xmlns="http://www.w3.org/2000/svg"></svg>""")
        val none = fixture.file("c.svg", """<svg xmlns="http://www.w3.org/2000/svg"></svg>""")

        assertEquals(3f, svgAspect(box)!!, EPSILON)
        assertEquals(0.25f, svgAspect(sized)!!, EPSILON)
        assertNull(svgAspect(none))
    }
}
