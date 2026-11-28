package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeListColors
import jr.brian.core.ui.theme.JARN_READABLE_CONTRAST
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.core.ui.theme.jarnRelativeLuminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** #604: theme list text reads on what the theme draws behind it, and a selector bar is kept readable. */
class LibraryListColorsTest {

    private val jarn = JarnLooks.Default.colors

    private fun color(argb: Long) = ThemeColor(argb.toInt())

    private fun assertReads(text: Color, on: Color) {
        val ratio = jarnContrastRatio(text, on)
        assertTrue("reads at $ratio", ratio >= JARN_READABLE_CONTRAST)
    }

    @Test
    fun `no theme colors keep Jarn's text and ring`() {
        val colors = libraryListRowColors(null, jarn)

        assertEquals(jarn.textHigh, colors.title)
        assertEquals(jarn.textMid, colors.secondary)
        assertNull(colors.focusFill)
    }

    @Test
    fun `a dark surface keeps Jarn's text`() {
        val colors = libraryListRowColors(ThemeListColors(surface = color(0xFF1D1616)), jarn)

        assertEquals(jarn.textHigh, colors.title)
    }

    @Test
    fun `a light panel turns the theme's grey text dark enough to read`() {
        val surface = Color(0xFFFBFBFB)
        val colors = libraryListRowColors(ThemeListColors(surface = color(0xFFFBFBFB), text = color(0xFFA0A0A0)), jarn)

        assertReads(colors.title, surface)
        assertReads(colors.secondary, surface)
        assertTrue(jarnRelativeLuminance(colors.title) < jarnRelativeLuminance(Color(0xFFA0A0A0)))
    }

    @Test
    fun `a theme text that already reads on a light panel is used as it is`() {
        val colors = libraryListRowColors(ThemeListColors(surface = color(0xFFFBFBFB), text = color(0xFF202020)), jarn)

        assertEquals(Color(0xFF202020).toArgb(), colors.title.toArgb())
    }

    @Test
    fun `a selector bar keeps the theme's text and deepens when they are too close`() {
        val colors = libraryListRowColors(ThemeListColors(focusFill = color(0xFFED5353), focusText = color(0xFFFFEBEB)), jarn)
        val fill = colors.focusFill!!

        assertEquals(Color(0xFFFFEBEB).toArgb(), colors.focusTitle.toArgb())
        assertReads(colors.focusTitle, fill)
        assertReads(colors.focusSecondary, fill)
        assertTrue(jarnRelativeLuminance(fill) < jarnRelativeLuminance(Color(0xFFED5353)))
    }

    @Test
    fun `a dark selector bar with white text stays as the theme drew it`() {
        val colors = libraryListRowColors(ThemeListColors(focusFill = color(0xFF404040), focusText = color(0xFFFFFFFF)), jarn)

        assertEquals(Color(0xFF404040).toArgb(), colors.focusFill?.toArgb())
        assertEquals(Color.White.toArgb(), colors.focusTitle.toArgb())
    }
}
