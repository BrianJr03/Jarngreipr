package jr.brian.jarnfe.library

import androidx.compose.ui.input.key.Key
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val EPSILON = 0.01f

/** #593: a theme's vertical shelf (an ES-DE wheel) runs down its column instead of across the screen. */
class LibraryShelfVerticalTest {

    private val wheel = ThemePrimary.Shelf(
        box = ThemeRect(0.66f, 0f, 0.28f, 0.9f),
        axis = ThemeAxis.Vertical,
        itemsBefore = 6,
        itemsAfter = 6,
        focusedScale = 1.5f,
        showTitle = true,
        itemSize = ThemeSize(0.225f, 0.1875f),
    )

    @Test
    fun `a vertical theme shelf gives a vertical geometry with no captions`() {
        val geometry = libraryShelfGeometry(wheel, LibraryShelfKind.Games)
        assertTrue(geometry.vertical)
        assertFalse(geometry.showsCaption)
        assertEquals(6, geometry.neighborsBefore)
        assertFalse(libraryShelfGeometry(wheel.copy(axis = ThemeAxis.Horizontal), LibraryShelfKind.Games).vertical)
    }

    @Test
    fun `a vertical shelf centers its card in the column and keeps it inside`() {
        val geometry = libraryShelfGeometry(wheel, LibraryShelfKind.Games)
        val fit = shelfFit(width = 230f, height = 310f, geometry = geometry, narrow = true, topMargin = 20f, captionReserve = 0f)
        assertEquals(155f, fit.centerY, EPSILON)
        assertTrue(fit.cardWidth <= 230f + EPSILON)
        assertTrue(fit.cardHeight <= 310f - 40f + EPSILON)
        assertEquals(230f * 0.225f / 0.28f, fit.cardWidth, 0.5f)
    }

    @Test
    fun `up and down move a vertical shelf, left and right stay on it`() {
        assertEquals(-1, shelfKeyDelta(Key.DirectionUp, vertical = true))
        assertEquals(1, shelfKeyDelta(Key.DirectionDown, vertical = true))
        assertEquals(0, shelfKeyDelta(Key.DirectionLeft, vertical = true))
        assertEquals(0, shelfKeyDelta(Key.DirectionRight, vertical = true))
    }

    @Test
    fun `a row still moves with left and right and leaves up alone`() {
        assertEquals(-1, shelfKeyDelta(Key.DirectionLeft, vertical = false))
        assertEquals(1, shelfKeyDelta(Key.DirectionRight, vertical = false))
        assertEquals(0, shelfKeyDelta(Key.DirectionDown, vertical = false))
        assertNull(shelfKeyDelta(Key.DirectionUp, vertical = false))
        assertNull(shelfKeyDelta(Key.Enter, vertical = true))
    }
}
