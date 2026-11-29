package jr.brian.jarnfe.library

import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #607: a theme's grid shows only whole rows and fills its tiles the way the theme asks. */
class LibraryGridWholeRowsTest {

    @Test
    fun `a row cut at the top and one cut at the bottom are both hidden`() {
        val rows = listOf(GridRowSpan(-60, 40), GridRowSpan(60, 160), GridRowSpan(180, 280), GridRowSpan(300, 400))
        val band = wholeRowsBand(rows, start = -20, end = 340)
        assertEquals(60f, band.top, 0f)
        assertEquals(320f, band.bottom, 0f)
    }

    @Test
    fun `rows that all fit whole are not cut`() {
        val band = wholeRowsBand(listOf(GridRowSpan(0, 100), GridRowSpan(120, 220)), start = -20, end = 300)
        assertEquals(Float.NEGATIVE_INFINITY, band.top, 0f)
        assertEquals(Float.POSITIVE_INFINITY, band.bottom, 0f)
    }

    @Test
    fun `a theme grid's fill and whole rows reach its geometry, a pinned one keeps Jarn's`() {
        val grid = ThemePrimary.Grid(box = ThemeRect(0f, 0f, 1f, 1f), itemFit = ThemeFit.Crop, wholeRows = true)
        val geometry = libraryGridGeometry(grid, 120.dp, 800.dp)
        assertEquals(ThemeFit.Crop, geometry.artFit)
        assertTrue(geometry.wholeRows)
        val pinned = libraryGridGeometry(grid, 120.dp, 800.dp, LibraryGridPins(rowSpacing = 12.dp))
        assertNull(pinned.artFit)
        assertFalse(pinned.wholeRows)
    }
}
