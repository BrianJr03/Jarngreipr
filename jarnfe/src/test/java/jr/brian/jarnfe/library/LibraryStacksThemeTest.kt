package jr.brian.jarnfe.library

import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeShelfSpine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val Box = ThemeRect(0.03f, 0.26f, 0.94f, 0.64f)
private const val EPS = 0.01f

class LibraryStacksThemeTest {
    @Test
    fun `a spine shelf draws as stacks with the theme's shape`() {
        val geometry = libraryShelfGeometry(ThemePrimary.Shelf(Box, spine = ThemeShelfSpine(restWidth = 0.2f, lean = 3f)), LibraryShelfKind.Games)
        val look = geometry.stacks!!
        assertEquals(0.2f * STACKS_COVER, look.shape.spine, EPS)
        assertEquals(3f, look.shape.leanDegrees, EPS)
        assertTrue(look.letterTabs)
    }

    @Test
    fun `a plain shelf stays a carousel`() {
        assertNull(libraryShelfGeometry(ThemePrimary.Shelf(Box), LibraryShelfKind.Games).stacks)
    }

    @Test
    fun `the default spine matches the mockup`() {
        val look = libraryStacksLook(ThemeShelfSpine(letterTabs = false))
        assertEquals(0.15f * STACKS_COVER, look.shape.spine, 0.5f)
        assertEquals(STACKS_LEAN_DEGREES, look.shape.leanDegrees, EPS)
        assertFalse(look.letterTabs)
    }

    @Test
    fun `the big letter drifts with the scroll and is capped`() {
        assertEquals(0f, stacksLetterDrift(0f), EPS)
        assertEquals(25f, stacksLetterDrift(10f), EPS)
        assertEquals(-40f, stacksLetterDrift(-100f), EPS)
    }
}
