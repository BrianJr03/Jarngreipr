package jr.brian.jarnfe.library

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val EPSILON = 0.01f

/** #606 and #607 follow-ups: a theme row's spacing and fill, and what its cards show. */
class LibraryShelfFillTest {

    private val row = ThemePrimary.Shelf(
        box = ThemeRect(0f, 0.3f, 1f, 0.4f),
        focusedScale = 1.6f,
        showTitle = false,
        itemSize = ThemeSize(0.384f, 0.384f),
    )

    private val system = JarnLibrarySystem("n64", "Nintendo 64", 4, artPath = "art.jpg", logoPath = "logo.svg")

    @Test
    fun `a theme's item count spaces the row by the box width over it`() {
        val geometry = libraryShelfGeometry(row.copy(maxItemCount = 8f), LibraryShelfKind.Games)
        assertEquals(0.125f, geometry.pitchFraction!!, EPSILON)
        assertEquals(125f, shelfSlotX(1, 1000f, geometry, 384f), EPSILON)
        assertEquals(-375f, shelfSlotX(-3, 1000f, geometry, 384f), EPSILON)
    }

    @Test
    fun `a row with its focus at the left fills the rest of the screen with covers`() {
        val geometry = libraryShelfGeometry(row.copy(maxItemCount = 8f, focusX = 0.115f), LibraryShelfKind.Games)
        val shown = geometry.withNeighborsThatFit(1000f, 384f, 10f, 115f)
        assertTrue(shown.neighborsAfter >= 7)
        assertTrue(shown.neighborsBefore <= 1)
    }

    @Test
    fun `built-in shelves and themes with no item count keep Jarn's spacing`() {
        assertNull(LibraryShelfKind.Systems.geometry.pitchFraction)
        assertNull(LibraryShelfKind.Games.geometry.pitchFraction)
        assertNull(libraryShelfGeometry(row, LibraryShelfKind.Games).pitchFraction)
        val vertical = libraryShelfGeometry(row.copy(maxItemCount = 8f), LibraryShelfKind.Games).copy(vertical = true)
        assertTrue(shelfSlotX(1, 1000f, vertical, 384f) != 125f)
    }

    @Test
    fun `a short list on a row with its focus off the middle shows on both sides`() {
        val ahead = (0 until 5).map { shelfDistance(it, 0, 5, before = 1, after = 3) }
        assertEquals(listOf(0, 1, 2, 3, -1), ahead)
        val leftAnchored = (0 until 4).map { shelfDistance(it, 0, 4, before = 1, after = 7) }
        assertEquals(listOf(0, 1, 2, 3), leftAnchored)
    }

    @Test
    fun `a short wrapping row with its focus off the middle shows each item at most once`() {
        val sides = listOf(1 to 4, 1 to 7, 0 to 5, 2 to 9, 3 to 3)
        (SHELF_WRAP_MIN_ITEMS..8).forEach { count ->
            sides.forEach { (before, after) ->
                (0 until count).forEach { center ->
                    val composed = shelfComposedIndices(center, count, before, after)
                    assertEquals(composed.distinct(), composed)
                    val onScreen = (0 until count).map { shelfDistance(it, center, count, before, after) }
                        .filter { shelfSlotAlpha(it, before, after) > 0f }
                    assertEquals("count $count, $before/$after, center $center", onScreen.distinct(), onScreen)
                    val composedSlots = composed.map { shelfDistance(it, center, count, before, after) }
                    assertTrue(composedSlots.containsAll(onScreen))
                }
            }
        }
    }

    @Test
    fun `even sides take the short way round, as a centered row does`() {
        (0 until 9).forEach { index ->
            assertEquals(shelfDistance(index, 4, 9), shelfDistance(index, 4, 9, before = 2, after = 2))
        }
    }

    @Test
    fun `an artwork carousel draws the system's artwork with the theme's fill`() {
        val picture = themedSystemPicture(system, ThemeFit.Crop, SystemArtKind.Art)!!
        assertEquals("art.jpg", picture.path)
        assertEquals(ContentScale.Crop, picture.contentScale)
    }

    @Test
    fun `an artwork carousel with no artwork shows the whole logo`() {
        val picture = themedSystemPicture(system.copy(artPath = null), ThemeFit.Crop, SystemArtKind.Art)!!
        assertEquals("logo.svg", picture.path)
        assertEquals(ContentScale.Fit, picture.contentScale)
    }

    @Test
    fun `a logo carousel draws the logo alone with the theme's fill`() {
        listOf(SystemArtKind.Logo, null).forEach { kind ->
            val picture = themedSystemPicture(system, ThemeFit.Fit, kind)!!
            assertEquals("logo.svg", picture.path)
            assertEquals(ContentScale.Fit, picture.contentScale)
        }
        assertNull(themedSystemPicture(system.copy(logoPath = null), ThemeFit.Fit, SystemArtKind.Logo))
    }

    @Test
    fun `a theme's picture kind reaches shelf and grid geometry`() {
        val art = ThemePicture.SystemArt(SystemArtKind.Art)
        assertEquals(SystemArtKind.Art, libraryShelfGeometry(row.copy(art = art), LibraryShelfKind.Systems).artKind)
        val grid = ThemePrimary.Grid(box = ThemeRect(0f, 0f, 1f, 1f), art = ThemePicture.SystemArt(SystemArtKind.Logo))
        assertEquals(SystemArtKind.Logo, libraryGridGeometry(grid, 100.dp, 600.dp).artKind)
    }

    @Test
    fun `a tight theme grid insets its tiles so a focused one clears its neighbors`() {
        val tight = LibraryGridGeometry(cellMinSize = 100.dp, columnSpacing = 4.dp)
        assertEquals(4f, tight.tileInset.value, EPSILON)
        assertEquals(0f, LibraryGridGeometry(cellMinSize = 100.dp).tileInset.value, EPSILON)
    }
}
