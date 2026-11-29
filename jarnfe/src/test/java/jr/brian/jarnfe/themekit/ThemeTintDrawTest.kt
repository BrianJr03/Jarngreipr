package jr.brian.jarnfe.themekit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradient
import androidx.compose.ui.graphics.SolidColor
import jr.brian.core.model.theme.ThemeAxis
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeTint
import jr.brian.core.model.theme.ThemeTintColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #604: a picture's tint resolves to the focused system's colors. */
class ThemeTintDrawTest {

    private val gold = ThemeColor(0xFFDDAA00.toInt())
    private val blue = ThemeColor(0xFF2040A0.toInt())

    @Test
    fun `one color is a solid brush`() {
        assertEquals(SolidColor(Color(0xFFDDAA00)), ThemeTint(gold).brushFor(null))
    }

    @Test
    fun `a system with its own color takes it and others take the shared one`() {
        val tint = ThemeTint(gold, systems = mapOf("snes" to ThemeTintColors(blue)))

        assertEquals(SolidColor(Color(0xFF2040A0)), tint.brushFor("snes"))
        assertEquals(SolidColor(Color(0xFFDDAA00)), tint.brushFor("nes"))
    }

    @Test
    fun `an end color is a gradient`() {
        val brush = ThemeTint(gold, end = ThemeColor(0x00DDAA00), axis = ThemeAxis.Vertical).brushFor(null)

        assertTrue(brush is LinearGradient)
    }
}
