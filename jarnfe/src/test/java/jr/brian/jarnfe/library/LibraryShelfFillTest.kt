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
