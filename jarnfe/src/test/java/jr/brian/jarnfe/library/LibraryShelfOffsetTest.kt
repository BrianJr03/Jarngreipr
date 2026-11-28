package jr.brian.jarnfe.library

import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeSize
import jr.brian.core.ui.focus.jarnFocusBorderReach
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val EPSILON = 0.01f

/** #606 and #607: a theme's row with its focus moved off the middle, and its cards' fill and plate. */
class LibraryShelfOffsetTest {

    private val row = ThemePrimary.Shelf(
        box = ThemeRect(0f, 0.3f, 1f, 0.4f),
        itemsBefore = 3,
        itemsAfter = 3,
        focusedScale = 1.5f,
        showTitle = false,
        itemSize = ThemeSize(0.15f, 0.3f),
    )

    @Test
    fun `a theme's focus point and fill reach the shelf geometry`() {
        val geometry = libraryShelfGeometry(
            row.copy(focusX = 0.25f, focusY = 0.3f, itemFit = ThemeFit.Crop, itemPlate = false),
            LibraryShelfKind.Systems,
        )
        assertEquals(0.25f, geometry.focusX!!, EPSILON)
        assertEquals(0.3f, geometry.centerY, EPSILON)
        assertEquals(ThemeFit.Crop, geometry.artFit)
        assertFalse(geometry.plate)
    }

    @Test
    fun `a shelf with no focus point keeps Jarn's centered card and plate`() {
        val geometry = libraryShelfGeometry(row, LibraryShelfKind.Systems)
        assertNull(geometry.focusX)
        assertEquals(LibraryShelfKind.Systems.geometry.centerY, geometry.centerY, EPSILON)
        assertNull(geometry.artFit)
        assertTrue(geometry.plate)
        val fit = shelfFit(1000f, 300f, geometry, narrow = false, topMargin = 20f, captionReserve = 20f)
        assertEquals(500f, fit.centerX, EPSILON)
    }

    @Test
    fun `the centered card sits at the focus point across the row`() {
        val geometry = libraryShelfGeometry(row.copy(focusX = 0.3f), LibraryShelfKind.Systems)
        val fit = shelfFit(1000f, 300f, geometry, narrow = false, topMargin = 20f, captionReserve = 20f)
        assertEquals(300f, fit.centerX, EPSILON)
    }

    @Test
    fun `a focus point at the edge keeps the card and its focus border inside the row`() {
        val geometry = libraryShelfGeometry(row.copy(focusX = 0f), LibraryShelfKind.Systems)
        val fit = shelfFit(1000f, 300f, geometry, narrow = false, topMargin = 20f, captionReserve = 20f)
        val reach = jarnFocusBorderReach(fit.cardWidth, fit.cardHeight).sides
        assertEquals(fit.cardWidth / 2 + reach, fit.centerX, EPSILON)
    }

    @Test
    fun `a row moved left fills both sides out to its edges and cuts there`() {
        val geometry = libraryShelfGeometry(row.copy(focusX = 0.2f), LibraryShelfKind.Systems)
        val fit = shelfFit(1000f, 300f, geometry, narrow = false, topMargin = 20f, captionReserve = 20f)
        val gap = shelfMinGap(fit.cardWidth, fit.cardHeight)
        val shown = geometry.withNeighborsThatFit(1000f, fit.cardWidth, gap, fit.centerX)
        val half = fit.cardWidth * shown.neighborScale / 2
        assertTrue(shown.shelfClipsSides)
        assertTrue(shown.neighborsBefore >= 1)
        assertTrue(shown.neighborsBefore < shown.neighborsAfter)
        val first = fit.centerX + shelfSlotX(-shown.neighborsBefore, 1000f, shown, fit.cardWidth, gap)
        val last = fit.centerX + shelfSlotX(shown.neighborsAfter, 1000f, shown, fit.cardWidth, gap)
        assertTrue(first + half > 0f && last - half < 1000f)
        val pastFirst = fit.centerX + shelfSlotX(-(shown.neighborsBefore + 1), 1000f, shown, fit.cardWidth, gap)
        val pastLast = fit.centerX + shelfSlotX(shown.neighborsAfter + 1, 1000f, shown, fit.cardWidth, gap)
        assertTrue(pastFirst + half <= 0f && pastLast - half >= 1000f)
    }

    @Test
    fun `a centered row keeps its neighbor counts, its ends running off the screen`() {
        val geometry = libraryShelfGeometry(row, LibraryShelfKind.Systems)
        val shown = geometry.withNeighborsThatFit(1000f, 150f, 10f, 500f)
        assertEquals(3, shown.neighborsBefore)
        assertEquals(3, shown.neighborsAfter)
    }

    @Test
    fun `a vertical theme shelf ignores a focus point across`() {
        val wheel = row.copy(axis = ThemeAxis.Vertical, focusX = 0.2f, focusY = 0.1f)
        val geometry = libraryShelfGeometry(wheel, LibraryShelfKind.Games)
        assertNull(geometry.focusX)
        assertEquals(LibraryShelfKind.Games.geometry.centerY, geometry.centerY, EPSILON)
    }
}
