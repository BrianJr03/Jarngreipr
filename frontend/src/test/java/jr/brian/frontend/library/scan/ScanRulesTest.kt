package jr.brian.frontend.library.scan

import jr.brian.frontend.library.systems.SystemDef
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Covers the update/DLC skip in [ScanRules]. Switch and 3DS use the
 * shipped catalog files, so a change to their `skipNamePatterns` is
 * tested as it ships.
 */
class ScanRulesTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val switch = shipped("switch")
    private val n3ds = shipped("n3ds")
    private val switchWithNsz = switch.copy(extensions = switch.extensions + "nsz")
    private val ps3 = SystemDef(id = "ps3", displayName = "PlayStation 3", extensions = setOf("pkg", "iso"))
    private val wii = SystemDef(id = "wii", displayName = "Wii", extensions = setOf("wad", "iso"))
    private val snes = SystemDef(id = "snes", displayName = "SNES", extensions = setOf("sfc"))

    @Test
    fun `switch base games stay`() {
        assertTrue(ScanRules.isRom("Zelda [0100000000010000][v0].nsp", switch))
        assertTrue(ScanRules.isRom("Zelda [01007EF00011E000].xci", switch))
        assertTrue(ScanRules.isRom("Zelda [01007ef00011e000][v0].nsz", switchWithNsz))
        assertTrue(ScanRules.isRom("Zelda.nsp", switch))
    }

    @Test
    fun `a switch base title id keeps a cartridge revision with a version`() {
        assertTrue(ScanRules.isRom("Zelda [0100000000010000][v131072].xci", switch))
    }

    @Test
    fun `switch updates are skipped`() {
        assertFalse(ScanRules.isRom("Zelda [0100000000010800][v65536].nsp", switch))
        assertFalse(ScanRules.isRom("Zelda [01007ef00011e800][v196608].nsz", switchWithNsz))
        assertFalse(ScanRules.isRom("Zelda [v65536].nsp", switch))
    }

    @Test
    fun `switch dlc is skipped`() {
        assertFalse(ScanRules.isRom("Zelda [0100000000011001][v0].nsp", switch))
        assertFalse(ScanRules.isRom("Zelda [01007EF00011F00A].nsp", switch))
    }

    @Test
    fun `3ds base games stay and updates and dlc are skipped`() {
        assertTrue(ScanRules.isRom("Pokemon X (USA) [0004000000055D00].cia", n3ds))
        assertTrue(ScanRules.isRom("Pokemon X (USA).3ds", n3ds))
        assertFalse(ScanRules.isRom("Pokemon X [0004000E00055D00].cia", n3ds))
        assertFalse(ScanRules.isRom("0004000e00055d00.cia", n3ds))
        assertFalse(ScanRules.isRom("Fire Emblem Fates [0004008C0012DD00].cia", n3ds))
    }

    @Test
    fun `explicit tags are skipped on every system`() {
        assertFalse(ScanRules.isRom("Zelda (DLC).nsp", switch))
        assertFalse(ScanRules.isRom("Pokemon X (Update).cia", n3ds))
        assertFalse(ScanRules.isRom("Demon's Souls (Update v1.02).pkg", ps3))
        assertFalse(ScanRules.isRom("Gran Turismo 5 [UPD].pkg", ps3))
        assertFalse(ScanRules.isRom("Wii Sports Resort [dlc].wad", wii))
        assertFalse(ScanRules.isRom("Some Game (Patch 1.01).pkg", ps3))
    }

    @Test
    fun `untagged names and keywords outside a whole tag stay`() {
        assertTrue(ScanRules.isRom("Patch Quest.pkg", ps3))
        assertTrue(ScanRules.isRom("The Update.wad", wii))
        assertTrue(ScanRules.isRom("Super Metroid (Patched).sfc", snes))
        assertTrue(ScanRules.isRom("Mother 3 (Patch by Tomato).sfc", snes))
        assertTrue(ScanRules.isRom("Rock Band (DLC Pack).pkg", ps3))
        assertTrue(ScanRules.isRom("Wii Play [RHAE01].wad", wii))
    }

    @Test
    fun `a 16 hex id on another system is not treated as a title id`() {
        assertTrue(ScanRules.isRom("Game [0100000000010800].pkg", ps3))
    }

    @Test
    fun `an invalid catalog pattern matches nothing`() {
        val broken = snes.copy(skipNamePatterns = listOf("[unclosed"))
        assertTrue(ScanRules.isRom("Super Metroid.sfc", broken))
    }

    private fun shipped(id: String): SystemDef =
        json.decodeFromString(SystemDef.serializer(), File("src/main/assets/systems/$id.json").readText())
}
