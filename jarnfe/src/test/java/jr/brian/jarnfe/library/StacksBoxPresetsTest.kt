package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import jr.brian.jarnfe.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StacksBoxPresetsTest {
    @Test
    fun `ten presets in grid order, two rows of five, with their colours and text`() {
        val expected = listOf(
            Triple("White", 0xFFF4F4F4, true),
            Triple("Silver", 0xFFB8BCC0, true),
            Triple("Navy", 0xFF1C2B5A, false),
            Triple("Indigo", 0xFF4B3F8C, false),
            Triple("Blue", 0xFF0086C8, true),
            Triple("Red", 0xFFD4001C, false),
            Triple("Pink", 0xFFC2185B, false),
            Triple("Orange", 0xFFF26722, true),
            Triple("Yellow", 0xFFF5C400, true),
            Triple("Green", 0xFF3B7A2A, false),
        )
        assertEquals(expected.map { it.first }, StacksBoxPreset.entries.map { it.name })
        assertEquals(expected.map { it.second.toInt() }, StacksBoxPreset.entries.map { it.argb })
        assertEquals(expected.map { it.third }, StacksBoxPreset.entries.map { it.darkText })
        assertEquals(listOf(5, 5), StacksBoxPreset.entries.chunked(STACKS_BOX_PRESET_COLUMNS).map { it.size })
    }

    @Test
    fun `each preset's own text reads at 4_5 to 1 or better`() {
        StacksBoxPreset.entries.forEach { preset ->
            val text = if (preset.darkText) JarnCaseDark else JarnCaseLight
            val ratio = jarnContrastRatio(text, Color(preset.argb))
            assertTrue("$preset: $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun `picking a preset sets its default text colour`() {
        assertEquals(JarnBoxColor(0xFFF5C400.toInt(), darkText = true), StacksBoxPreset.Yellow.picked())
        assertEquals(JarnBoxColor(0xFF1C2B5A.toInt(), darkText = false), StacksBoxPreset.Navy.picked())
    }

    @Test
    fun `flipping the text keeps the preset chosen and changes only the text`() {
        val flipped = StacksBoxPreset.Yellow.picked().copy(darkText = false)

        assertEquals(StacksBoxPreset.Yellow, StacksBoxPreset.of(flipped))
        assertEquals(JarnCaseLight, StacksSpineColors(Color.Black, Color.Black, Color.Black).withBoxColor(flipped).title)
        assertEquals(R.string.jarnfe_stacks_box_preset_yellow, StacksBoxPreset.nameResOf(flipped))
    }

    @Test
    fun `a colour saved before presets still renders, with no preset chosen`() {
        val old = JarnBoxColor(0xFF7A2E8C.toInt(), darkText = false)
        val colors = JarnBoxColors(games = mapOf("snes-1" to old))

        val spine = StacksSpineColors(Color.Black, Color.Gray, Color.Black).withBoxColor(colors.forItem(JarnLibraryGame("snes-1", "snes", "One")))

        assertEquals(Color(old.argb), spine.body)
        assertNull(StacksBoxPreset.of(old))
        assertEquals(R.string.jarnfe_stacks_box_color_custom, StacksBoxPreset.nameResOf(old))
        assertEquals(R.string.jarnfe_stacks_box_color_default, StacksBoxPreset.nameResOf(null))
    }

    @Test
    fun `black is gone, and the palette is every preset with its own text`() {
        assertTrue(StacksBoxPreset.entries.none { it.argb == 0xFF141414.toInt() })
        assertNull(StacksBoxPreset.of(JarnBoxColor(0xFF141414.toInt())))
        assertEquals(StacksBoxPreset.entries.map { it.picked() }, StacksBoxPreset.palette)
    }
}
