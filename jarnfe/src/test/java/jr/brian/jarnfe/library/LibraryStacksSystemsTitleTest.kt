package jr.brian.jarnfe.library

import jr.brian.core.model.theme.ThemeAlign
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ViewSpec
import jr.brian.core.ui.theme.JarnSpacing
import jr.brian.core.ui.theme.JarnType
import jr.brian.jarnfe.themekit.PlacedThemeLayer
import jr.brian.jarnfe.themekit.PlacedThemeView
import jr.brian.jarnfe.themekit.ThemeScreen
import jr.brian.jarnfe.themekit.resolveThemeView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Thor's top screen: 1920px wide at 369 dpi. */
private const val DENSITY = 369f / 160f
private const val WIDTH = 1920

/** The systems area starts under the tabs (183px), the game list under its own header (128px); both end at the hint bar (988px). */
private const val SYSTEMS_AREA_TOP = 183
private const val GAMES_AREA_TOP = 128
private const val AREA_BOTTOM = 988
private const val ONE_PX = 1.5f
private const val HALF_DP = 0.5f

/** The count's old gap under the title's text, in px, before the title moved up. */
private const val COUNT_GAP_PX = 70.6f

/**
 * The Stacks systems title lines up with the games title while there is no Continue playing
 * strip, system covers then match game covers, and with the strip everything moves below it and
 * the covers go back to the size that fits under the count.
 */
class LibraryStacksSystemsTitleTest {
    private val space = JarnSpacing()
    private val titleTextPx = (JarnType().title.lineHeight.value + space.xs.value * 2) * DENSITY
    private val stripBottomPx = ((space.md + LibraryContinueStripHeight).value * DENSITY).toInt()

    private fun systems(view: ViewSpec = StacksSystems) =
        resolveThemeView(view, ThemeScreen(WIDTH, AREA_BOTTOM - SYSTEMS_AREA_TOP))

    private fun games() = resolveThemeView(StacksGames, ThemeScreen(WIDTH, AREA_BOTTOM - GAMES_AREA_TOP))

    private fun PlacedThemeView.layer(id: String): PlacedThemeLayer = (below + above).single { it.layer.id == id }

    /** Where a text layer's text starts on screen, from its slot and how it sits in it. */
    private fun PlacedThemeLayer.textTop(areaTop: Int): Float {
        val text = layer as ThemeLayer.Text
        val inset = if (text.verticalAlign == ThemeAlign.Start) 0f else (bounds.height - titleTextPx) / 2
        return areaTop + bounds.top + inset
    }

    private fun coverDp(view: PlacedThemeView, letterTabs: Boolean): Float {
        val fit = stacksFit(
            width = view.primary.width.toFloat(),
            height = view.primary.height.toFloat(),
            top = space.focusEdge.value * DENSITY,
            reserve = stacksReserveDp(showsCaption = false) * DENSITY,
            margin = space.stageMargin.value * DENSITY,
            minSpine = STACKS_MIN_SPINE_DP * DENSITY,
            shape = stacksShape(restWidth = 0.15f, lean = 2.4f),
            tab = stacksTabRoomDp(letterTabs) * DENSITY,
        )
        return STACKS_COVER_HEIGHT * fit.unit / DENSITY
    }

    @Test
    fun `with no strip the systems title's text starts where the game title's does`() {
        val system = systems().layer("title")
        val game = games().layer("title")
        assertEquals(game.textTop(GAMES_AREA_TOP), system.textTop(SYSTEMS_AREA_TOP), ONE_PX)
        val systemText = system.layer as ThemeLayer.Text
        val gameText = game.layer as ThemeLayer.Text
        assertEquals(gameText.style, systemText.style)
        assertEquals(gameText.maxLines, systemText.maxLines)
        assertEquals(game.bounds.height.toFloat(), system.bounds.height.toFloat(), 12f)
    }

    @Test
    fun `the count keeps its gap under the title`() {
        val placed = systems()
        val titleTop = placed.layer("title").textTop(SYSTEMS_AREA_TOP)
        val countTop = SYSTEMS_AREA_TOP + placed.layer("count").bounds.top
        assertEquals(COUNT_GAP_PX, countTop - titleTop, ONE_PX)
    }

    @Test
    fun `with no strip system covers match game covers on the Thor`() {
        val system = coverDp(systems(), letterTabs = false)
        val game = coverDp(games(), letterTabs = true)
        assertEquals(194.8f, game, HALF_DP)
        assertEquals(game, system, HALF_DP)
    }

    @Test
    fun `with the strip the title, count and shelf move below it and the covers fit under the count`() {
        val placed = systems(StacksSystems.clearingHeaderBand())
        val title = placed.layer("title")
        val count = placed.layer("count")
        assertTrue("title at ${title.bounds.top}px", title.bounds.top >= stripBottomPx)
        assertTrue("count at ${count.bounds.top}px", count.bounds.top >= stripBottomPx)
        assertTrue("shelf at ${placed.primary.top}px, count ends ${count.bounds.bottom}px", placed.primary.top >= count.bounds.bottom - 1)
        assertEquals(159.8f, coverDp(placed, letterTabs = false), HALF_DP)
    }

    @Test
    fun `a systems view with nothing in the band is left alone`() {
        assertTrue(LibraryTemplateThemes.All.filter { it.id != LibraryTemplateThemes.Stacks.id }.all { theme ->
            val view = requireNotNull(theme.spec.views.systems)
            view.clearingHeaderBand() == view
        })
    }
}
