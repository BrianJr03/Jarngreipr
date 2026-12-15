package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
    private val cover = Color(0xFF8A3B1C)
    private val fallback = Color(0xFF445566)

    @Test
    fun `every system in the library has a case`() {
        val missing = libraryIds.filterNot { it in jarnKnownCaseIds }
        assertTrue("no case for $missing", missing.isEmpty())
    }

    @Test
    fun `the spec's rows come through as written`() {
        val ps2 = jarnSystemCase("ps2")
        assertEquals(JarnCaseBody.Opaque, ps2.body)
        assertEquals(Color(0xFF141414), ps2.plastic)
        assertEquals(Color(0xFF000000), ps2.band)
        assertEquals(JarnCaseLight, ps2.text)
        val switch = jarnSystemCase("switch")
        assertEquals(JarnCaseBody.Clear, switch.body)
        assertEquals(Color(0xFFE60012), switch.band)
        assertEquals(1.6f, jarnSystemCase("switch2").bandScale, 0f)
        assertEquals(JarnCaseBody.Translucent, jarnSystemCase("xbox360").body)
        assertEquals(JarnCaseBody.Cardboard, jarnSystemCase("snes").body)
        assertEquals(Color(0xFF111111), jarnSystemCase("psx").trayEdge)
        assertEquals(Color(0xFF1B2838), jarnSystemCase("steam").plastic)
        assertTrue(jarnSystemCase("ps3").prefersShort)
        assertEquals("PS3", jarnSystemCase("ps3").short)
    }

    @Test
    fun `aliases share a case and ids ignore case`() {
        assertEquals(jarnSystemCase("genesis"), jarnSystemCase("megadrive"))
        assertEquals(jarnSystemCase("android"), jarnSystemCase("androidgames"))
        assertEquals(jarnSystemCase("3ds"), jarnSystemCase("n3ds"))
        assertEquals(jarnSystemCase("psx"), jarnSystemCase("ps1"))
        assertEquals(jarnSystemCase("gc"), jarnSystemCase("gamecube"))
        assertEquals(jarnSystemCase("dos"), jarnSystemCase("scummvm"))
        assertEquals(jarnSystemCase("ps2"), jarnSystemCase("PS2"))
    }

    @Test
    fun `every band's text reads as a large graphic and its name fits`() {
        (jarnKnownCaseIds + listOf("vectrex", "msx2", "x")).forEach { id ->
            val case = jarnSystemCase(id)
            assertTrue("$id: ${jarnContrastRatio(case.text, case.band)}", jarnContrastRatio(case.text, case.band) >= JARN_CASE_BAND_CONTRAST)
            assertTrue("$id: ${case.short}", case.short.length in 1..JARN_CASE_SHORT_MAX)
        }
    }

    @Test
    fun `Talanah's band shades keep their own colours at the large graphic bar`() {
        assertEquals(Color(0xFF3F8F22), jarnSystemCase("xbox360").text)
        assertEquals(Color(0xFF6E6E6E), jarnSystemCase("wii").text)
        assertEquals(Color(0xFF0086C8), jarnSystemCase("wiiu").band)
        assertEquals(JarnCaseLight, jarnSystemCase("wiiu").text)
        assertEquals(Color(0xFF2A6BB0), jarnSystemCase("pokemini").text)
        assertEquals(Color(0xFFA99FF0), jarnSystemCase("c64").text)
        assertEquals(Color(0xFFF26722), jarnSystemCase("dreamcast").text)
        assertEquals(Color(0xFFE60012), jarnSystemCase("virtualboy").text)
        assertEquals(Color(0xFFE60012), jarnSystemCase("atarijaguar").text)
    }

    @Test
    fun `a band colour under the large graphic bar still falls back`() {
        assertEquals(JarnCaseDark, jarnCaseText(Color(0xFFF2F2F2), Color(0xFFFFFF00)))
    }

    @Test
    fun `solid plastic shows the plastic whatever the cover`() {
        assertEquals(Color(0xFF141414), jarnCaseBodyColor(jarnSystemCase("ps2"), cover, fallback))
        assertEquals(Color(0xFF141414), jarnCaseBodyColor(jarnSystemCase("ps2"), null, fallback))
    }

    @Test
    fun `translucent plastic is 72 percent plastic over 28 percent cover, and plastic until the cover is known`() {
        val case = jarnSystemCase("xbox360")
        assertEquals(lerp(cover, Color(0xFF4FA83D), JARN_TRANSLUCENT_PLASTIC), jarnCaseBodyColor(case, cover, fallback))
        assertEquals(Color(0xFF4FA83D), jarnCaseBodyColor(case, null, fallback))
    }

    @Test
    fun `clear cases and printed boxes show the cover`() {
        assertEquals(cover, jarnCaseBodyColor(jarnSystemCase("switch"), cover, fallback))
        assertEquals(Color(0xFFEDEFF1), jarnCaseBodyColor(jarnSystemCase("switch"), null, fallback))
        assertEquals(cover, jarnCaseBodyColor(jarnSystemCase("snes"), cover, fallback))
        assertEquals(fallback, jarnCaseBodyColor(jarnSystemCase("snes"), null, fallback))
    }

    @Test
    fun `a spine title reads on every case body`() {
        val covers = listOf(Color.Black, Color.White, Color(0xFFFF0000), Color(0xFFFFEE00), Color(0xFF777777), null)
        jarnKnownCaseIds.forEach { id ->
            val case = jarnSystemCase(id)
            covers.forEach { cover ->
                val body = jarnCaseBodyColor(case, cover, fallback)
                val title = jarnLightOrDarkOn(body)
                assertTrue("$id over $cover: ${jarnContrastRatio(title, body)}", jarnContrastRatio(title, body) >= JARN_CASE_TEXT_CONTRAST - 0.1)
            }
        }
    }

    @Test
    fun `an unknown system is a printed box with a steady hashed band and its id as its name`() {
        val case = jarnSystemCase("colecovision")
        assertEquals(case, jarnSystemCase("colecovision"))
        assertEquals(JarnCaseBody.Cardboard, case.body)
        assertEquals("COLECO", case.short)
        assertTrue(case.band != jarnSystemCase("intellivision").band)
    }

    @Test
    fun `a system's spine shows its short name and a game's spine its full title`() {
        assertEquals("PS3", jarnSpineTitle("PlayStation 3", jarnSystemCase("ps3"), forGame = false))
        assertEquals("GBA", jarnSpineTitle("Game Boy Advance", jarnSystemCase("gba"), forGame = false))
        assertEquals("360", jarnSpineTitle("Xbox 360", jarnSystemCase("xbox360"), forGame = false))
        assertEquals("NS2", jarnSpineTitle("Nintendo Switch 2", jarnSystemCase("switch2"), forGame = false))
        assertEquals("COLECO", jarnSpineTitle("ColecoVision", jarnSystemCase("colecovision"), forGame = false))
        assertEquals("Halo 3", jarnSpineTitle("Halo 3", jarnSystemCase("xbox360"), forGame = true))
        assertEquals("Anything", jarnSpineTitle("Anything", null, forGame = false))
    }
}
