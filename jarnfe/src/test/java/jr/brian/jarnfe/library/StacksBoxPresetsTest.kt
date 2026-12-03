package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import jr.brian.core.model.CommandPanelPalette
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.frontend.library.boxcolor.JarnBoxColor
import jr.brian.frontend.library.boxcolor.JarnBoxColors
import jr.brian.jarnfe.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private const val WHITE = 0xFFF4F4F4.toInt()

class StacksBoxPresetsTest {
    @Test
    fun `nine presets in grid order after LED, two rows of five, with their colours and text`() {
        val expected = listOf(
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
        val grid = listOf("LED") + StacksBoxPreset.entries.map { it.name }
        assertEquals(listOf(5, 5), grid.chunked(STACKS_BOX_PRESET_COLUMNS).map { it.size })
    }

    @Test
    fun `each preset's own text reads at 4_5 to 1 or better, the same rule LED uses`() {
        StacksBoxPreset.entries.forEach { preset ->
            val text = if (preset.darkText) JarnCaseDark else JarnCaseLight
            val ratio = jarnContrastRatio(text, Color(preset.argb))
            assertTrue("$preset: $ratio", ratio >= 4.5)
            assertEquals("$preset", preset.darkText, stacksDarkTextReads(preset.argb))
        }
    }

    @Test
    fun `picking a preset sets its default text colour`() {
        assertEquals(JarnBoxColor(0xFFF5C400.toInt(), darkText = true), StacksBoxPreset.Yellow.picked())
        assertEquals(JarnBoxColor(0xFF1C2B5A.toInt(), darkText = false), StacksBoxPreset.Navy.picked())
    }

    @Test
    fun `flipping the text keeps the preset chosen and changes only the text`() {
        val flipped = StacksBoxPreset.Yellow.picked().withText(dark = false)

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
    fun `black and white are gone, and the palette is every preset with its own text`() {
        listOf(0xFF141414.toInt(), WHITE).forEach { gone ->
            assertTrue(StacksBoxPreset.entries.none { it.argb == gone })
            assertNull(StacksBoxPreset.of(JarnBoxColor(gone)))
        }
        assertEquals(StacksBoxPreset.entries.map { it.picked() }, StacksBoxPreset.palette)
        assertTrue(StacksBoxPreset.palette.none { it.led })
    }

    @Test
    fun `a player's own white pick is kept and shows as custom`() {
        val white = JarnBoxColor(WHITE, darkText = true)
        val colors = JarnBoxColors(games = mapOf("snes-1" to white), systems = mapOf("snes" to white))

        assertEquals(white, colors.forItem(JarnLibraryGame("snes-1", "snes", "One")))
        assertEquals(white, colors.forItem(JarnLibrarySystem("snes", "Super Nintendo", gameCount = 1)))
        assertEquals(R.string.jarnfe_stacks_box_color_custom, StacksBoxPreset.nameResOf(white))
    }

    @Test
    fun `a system assigned white is re-rolled once to the least-used preset, then kept`() {
        val navy = StacksBoxPreset.Navy.picked()
        val others = (StacksBoxPreset.palette - navy).mapIndexed { i, color -> "s$i" to color }.toMap()
        val colors = JarnBoxColors(assigned = others + ("old" to JarnBoxColor(WHITE, darkText = true)))
        assertFalse(colors.isAssigned(emptyList(), StacksBoxPreset.palette))

        val rerolled = colors.withAssignments(emptyList(), StacksBoxPreset.palette, Random(1))

        assertEquals(navy, rerolled.assigned["old"])
        assertEquals(others, rerolled.assigned - "old")
        assertTrue(rerolled.isAssigned(listOf("old"), StacksBoxPreset.palette))
        assertEquals(rerolled, rerolled.withAssignments(listOf("old"), StacksBoxPreset.palette, Random(2)))
    }

    @Test
    fun `LED is named LED, matches no preset and shows the colour it is given`() {
        val led = JarnBoxColor.Led

        assertEquals(R.string.jarnfe_stacks_box_preset_led, StacksBoxPreset.nameResOf(led))
        assertNull(StacksBoxPreset.of(led))
        assertEquals(JarnBoxColor(0xFF1C2B5A.toInt(), darkText = false), led.resolved(0xFF1C2B5A.toInt()))
        assertEquals(JarnBoxColor(0xFFF5C400.toInt(), darkText = true), led.resolved(0xFFF5C400.toInt()))
    }

    @Test
    fun `LED text worked out from the colour reads at 4_5 to 1, and a flip pins it`() {
        listOf(0xFF000000, 0xFFFFFFFF, 0xFF6FB6FF, 0xFFD4001C, 0xFF0086C8, 0xFF808080).forEach { argb ->
            val shown = JarnBoxColor.Led.resolved(argb.toInt())
            val text = if (shown.darkText) JarnCaseDark else JarnCaseLight
            assertTrue("$argb", jarnContrastRatio(text, Color(shown.argb)) >= 4.5)
        }
        val pinned = JarnBoxColor.Led.withText(dark = false)

        assertFalse(pinned.resolved(0xFFF5C400.toInt()).darkText)
        assertTrue(pinned.led)
    }

    @Test
    fun `an LED box shows Command Panel's accent on the shelf, else the look's`() {
        val palette = CommandPanelPalette(
            isDark = true, bg = 1, rail = 2, surface = 3, surfaceHigh = 4, border = 5,
            accent = 0x006FB6FF, accentSoft = 6, accentFocused = 7, onAccent = 8,
            textPrimary = 9, textSecondary = 10, textTertiary = 11, danger = 12, success = 13,
        )
        val lookAccent = 0xFF3B7A2A.toInt()

        assertEquals(0xFF6FB6FF.toInt(), stacksLedArgb(palette, lookAccent))
        assertEquals(lookAccent, stacksLedArgb(null, lookAccent))
        assertEquals(lookAccent, stacksLedArgb(palette.copy(accent = 0), lookAccent))

        val colors = JarnBoxColors(systems = mapOf("snes" to JarnBoxColor.Led))
        val game = colors.forItem(JarnLibraryGame("snes-1", "snes", "One"))?.resolved(stacksLedArgb(palette, lookAccent))
        assertEquals(Color(0xFF6FB6FF), StacksSpineColors(Color.Black, Color.Gray, Color.Black).withBoxColor(game).body)
        assertTrue(colors.usesLed)
        assertFalse(JarnBoxColors(assigned = mapOf("snes" to StacksBoxPreset.Red.picked())).usesLed)
    }
}
