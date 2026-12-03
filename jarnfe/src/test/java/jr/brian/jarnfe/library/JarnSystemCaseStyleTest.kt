package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import jr.brian.core.ui.theme.jarnContrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnSystemCaseStyleTest {
    /** Every system id in Jarn's ES-DE library list. */
    private val libraryIds = listOf(
        "arcade", "gb", "gba", "gbc", "3ds", "n3ds", "n64", "nds", "nes", "gc", "switch", "switch2", "wii", "wiiu",
        "segacd", "dreamcast", "megadrive", "saturn", "psx", "ps2", "ps3", "psp", "psvita", "snes", "3do",
        "androidgames", "atari2600", "atarijaguar", "atarilynx", "wonderswan", "c64", "amiga", "dos", "xbox360",
        "pcengine", "pokemini", "virtualboy", "scummvm", "gamegear", "mastersystem", "neogeo", "steam",
    )

    @Test
    fun `every system in the library has a case`() {
        val missing = libraryIds.filterNot { it in jarnKnownCaseIds }
        assertTrue("no case for $missing", missing.isEmpty())
    }

    @Test
    fun `the spec's rows come through as written`() {
        assertEquals(JarnSystemCase(Color(0xFF0B0B0D), JarnCaseLight, "PS2"), jarnSystemCase("ps2"))
        assertEquals(JarnSystemCase(Color(0xFF101418), JarnCaseLight, "PS3", prefersShort = true), jarnSystemCase("ps3"))
        assertEquals(JarnSystemCase(Color(0xFF5DC21E), JarnCaseDark, "360"), jarnSystemCase("xbox360"))
        assertEquals(JarnSystemCase(Color(0xFFF0F0F0), Color(0xFFC8102E), "3DS"), jarnSystemCase("3ds"))
        assertEquals(JarnSystemCase(Color(0xFF171A21), Color(0xFF66C0F4), "STEAM"), jarnSystemCase("steam"))
        assertEquals(JarnSystemCase(Color(0xFFE60012), JarnCaseLight, "Switch"), jarnSystemCase("switch"))
    }

    @Test
    fun `aliases share a case and ids ignore case`() {
        assertEquals(jarnSystemCase("genesis"), jarnSystemCase("megadrive"))
        assertEquals(jarnSystemCase("android"), jarnSystemCase("androidgames"))
        assertEquals(jarnSystemCase("3ds"), jarnSystemCase("n3ds"))
        assertEquals(jarnSystemCase("psx"), jarnSystemCase("ps1"))
        assertEquals(jarnSystemCase("gc"), jarnSystemCase("gamecube"))
        assertEquals(jarnSystemCase("ps2"), jarnSystemCase("PS2"))
    }

    @Test
    fun `every case's text reads on its band and its name fits`() {
        (jarnKnownCaseIds + listOf("vectrex", "msx2", "x")).forEach { id ->
            val case = jarnSystemCase(id)
            assertTrue("$id: ${jarnContrastRatio(case.text, case.band)}", jarnContrastRatio(case.text, case.band) >= JARN_CASE_TEXT_CONTRAST)
            assertTrue("$id: ${case.short}", case.short.length in 1..JARN_CASE_SHORT_MAX)
        }
    }

    @Test
    fun `a red name that would not read on black falls back to light`() {
        assertEquals(JarnCaseLight, jarnSystemCase("nes").text)
        assertEquals(JarnCaseLight, jarnCaseText(Color(0xFF141414), Color(0xFFE1251B)))
        assertEquals(JarnCaseDark, jarnCaseText(Color(0xFFF2F2F2), Color(0xFFFFFF00)))
    }

    @Test
    fun `an unknown system gets a steady hashed band and its id as its name`() {
        val case = jarnSystemCase("colecovision")
        assertEquals(case, jarnSystemCase("colecovision"))
        assertEquals("COLECO", case.short)
        assertTrue(case.band != jarnSystemCase("intellivision").band)
    }
}
