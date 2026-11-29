package jr.brian.jarnfe.themekit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemePrimary
import jr.brian.core.model.theme.ThemeRect
import jr.brian.core.model.theme.ThemeTint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** #604: shinretro's carousel tints and greys the other logos, and leaves the focused one as it is. */
class ThemeArtLookTest {

    private val dark = ThemeTint(ThemeColor(0xFF303030.toInt()))
    private val white = ThemeTint(ThemeColor(0xFFFFFFFF.toInt()))
    private val look = ThemeArtLook(tint = dark, focusedTint = white, unfocusedSaturation = 0f, unfocusedDimming = 0.5f)

    @Test
    fun `the focused item with a white selected tint draws untinted`() {
        assertNull(look.brushAt("snes", focus = 1f))
        assertEquals(1f to 1f, look.levelsAt(1f))
    }

    @Test
    fun `an unfocused item is tinted greyed and dimmed`() {
        assertEquals(SolidColor(Color(0xFF303030)), look.brushAt("snes", focus = 0f))
        assertEquals(0f to 0.5f, look.levelsAt(0f))
    }

    @Test
    fun `the tint swap blends with the focus motion instead of flashing`() {
        assertEquals(SolidColor(lerp(Color(0xFF303030), Color.White, 0.5f)), look.brushAt("snes", focus = 0.5f))
        assertEquals(0.5f to 0.75f, look.levelsAt(0.5f))
    }

    @Test
    fun `art outside a list item keeps the item tint and its own colors`() {
        assertEquals(SolidColor(Color(0xFF303030)), look.brushAt("snes", focus = null))
        assertEquals(1f to 1f, look.levelsAt(null))
    }

    @Test
    fun `no focused tint keeps the item tint on focus`() {
        assertEquals(SolidColor(Color(0xFF303030)), ThemeArtLook(tint = dark).brushAt(null, focus = 1f))
    }

    @Test
    fun `a list with no tints or levels has no look`() {
        val box = ThemeRect(0f, 0f, 1f, 1f)
        assertNull(ThemePrimary.Shelf(box).artLook())
        assertNull(ThemePrimary.Grid(box).artLook())
        assertEquals(ThemeArtLook(unfocusedDimming = 0.5f), ThemePrimary.Grid(box, unfocusedArtDimming = 0.5f).artLook())
    }

    @Test
    fun `no saturation is grey and dimming scales every channel`() {
        val matrix = artLevelsMatrix(saturation = 0f, dimming = 0.5f)
        val greyRow = floatArrayOf(0.1065f, 0.3575f, 0.036f, 0f, 0f)

        for (row in 0 until 3) assertArrayEquals(greyRow, matrix.copyOfRange(row * 5, row * 5 + 5), 1e-4f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 1f, 0f), matrix.copyOfRange(15, 20), 0f)
    }

    @Test
    fun `full saturation and no dimming is the identity`() {
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        assertArrayEquals(identity, artLevelsMatrix(1f, 1f), 1e-6f)
    }
}
