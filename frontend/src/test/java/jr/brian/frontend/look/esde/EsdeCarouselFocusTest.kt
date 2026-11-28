package jr.brian.frontend.look.esde

import android.app.Application
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemePrimary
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

private const val EPSILON = 0.001f

/**
 * #606 and #607, written from scratch (no theme XML is copied): a horizontal carousel's focus
 * moved off the middle by its offset and alignment, the theme's own selector picture left out,
 * and carousel and grid items filled the way the theme's `imageFit` asks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class EsdeCarouselFocusTest {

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

    private fun gamesCarousel(props: String) = translate(
        """
        <view name="gamelist">
          <carousel name="covers"><pos>0 0.3</pos><size>1 0.4</size><imageType>cover</imageType>
            <itemSize>0.2 0.1</itemSize><itemScale>1.5</itemScale>$props</carousel>
        </view>
        """,
    ).spec.views.games!!.primary as ThemePrimary.Shelf

    @Test
    fun `a carousel moved left by its offset puts focus a quarter across`() {
        val shelf = gamesCarousel("<horizontalOffset>-0.25</horizontalOffset>")
        assertEquals(0.25f, shelf.focusX!!, EPSILON)
        assertNull(shelf.focusY)
    }

    @Test
    fun `a carousel with items at the top and moved down puts focus there`() {
        val shelf = gamesCarousel("<itemVerticalAlignment>top</itemVerticalAlignment><verticalOffset>0.1</verticalOffset>")
        // Box top 0.3, half the focused item (0.1 x 1.5) down, then 0.1 of the 0.4 tall box.
        val screenY = 0.3f + 0.075f + 0.04f
        assertEquals((screenY - shelf.box.top()) / shelf.box.height, shelf.focusY!!, EPSILON)
        assertNull(shelf.focusX)
    }

    @Test
    fun `a centered carousel keeps Jarn's own focus spot`() {
        val shelf = gamesCarousel("<itemVerticalAlignment>center</itemVerticalAlignment><horizontalOffset>0</horizontalOffset>")
        assertNull(shelf.focusX)
        assertNull(shelf.focusY)
    }

    @Test
    fun `a carousel cut back onto the screen keeps focus on the same spot`() {
        val shelf = translate(
            """
            <view name="gamelist">
              <carousel name="covers"><pos>-0.2 0.3</pos><size>1.4 0.4</size><imageType>cover</imageType>
                <itemSize>0.2 0.1</itemSize><horizontalOffset>-0.1</horizontalOffset></carousel>
            </view>
            """,
        ).spec.views.games!!.primary as ThemePrimary.Shelf
        // The theme's box starts at -0.2 and is 1.4 wide: its focus sits at -0.2 + 1.4 x 0.4.
        assertEquals(0f, shelf.box.left(), EPSILON)
        assertEquals(0.36f, shelf.box.left() + shelf.focusX!! * shelf.box.width, EPSILON)
    }

    @Test
    fun `a vertical wheel keeps its column and takes no focus point`() {
        val shelf = gamesCarousel("<type>vertical</type><horizontalOffset>0.2</horizontalOffset>")
        assertNull(shelf.focusX)
        assertNull(shelf.focusY)
    }

    @Test
    fun `carousel art fills its card the way imageFit asks, with no plate behind it`() {
        assertEquals(ThemeFit.Crop, gamesCarousel("<imageFit>cover</imageFit>").itemFit)
        assertEquals(ThemeFit.Fill, gamesCarousel("<imageFit>fill</imageFit>").itemFit)
        val contained = gamesCarousel("")
        assertEquals(ThemeFit.Fit, contained.itemFit)
        assertFalse(contained.itemPlate)
    }

    @Test
    fun `a carousel of names keeps Jarn's own card`() {
        val shelf = gamesCarousel("<imageType>none</imageType>")
        assertNull(shelf.itemFit)
        assertTrue(shelf.itemPlate)
    }

    @Test
    fun `a grid fills its tiles the way imageFit asks and shows whole rows only`() {
        val grid = translate(
            """
            <view name="gamelist">
              <grid name="covers"><pos>0.05 0.1</pos><size>0.9 0.7</size><imageType>cover</imageType>
                <itemSize>0.15 0.25</itemSize><imageFit>cover</imageFit></grid>
            </view>
            """,
        ).spec.views.games!!.primary as ThemePrimary.Grid
        assertEquals(ThemeFit.Crop, grid.itemFit)
        assertTrue(grid.wholeRows)
    }

    @Test
    fun `the theme's selector picture is left out, since Jarn draws focus on the item`() {
        val result = translate(
            """
            <view name="system">
              <carousel name="systems"><pos>0 0.4</pos><size>1 0.3</size><horizontalOffset>-0.25</horizontalOffset></carousel>
              <image name="carousel-selector"><pos>0.25 0.4</pos><size>0.3 0.3</size><path>./art/selector.svg</path></image>
              <image name="backdrop"><pos>0 0</pos><size>1 1</size><path>./art/backdrop.png</path></image>
            </view>
            """,
        )
        val ids = result.spec.views.systems!!.layers.map { it.id }
        assertFalse("image-carousel-selector" in ids)
        assertTrue("image-backdrop" in ids)
        val dropped = result.report.notUsed.filter { it.note == EsdeTranslationNote.SelectorDrawnByJarn }
        assertEquals(listOf("carousel-selector"), dropped.mapNotNull { it.element?.name })
    }
}
