package jr.brian.frontend.library.migrate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EsdeCollectionFileTest {
    private val systems = mapOf("snes" to "snes", "sfc" to "snes", "gba" to "gba")
    private fun systemFor(folder: String): String? = systems[folder.lowercase()]

    @Test
    fun `the name comes from the file name`() {
        assertEquals("RPGs", esdeCollectionName("custom-RPGs.cfg"))
        assertEquals("Couch co-op", esdeCollectionName("custom-Couch co-op.cfg"))
        assertNull(esdeCollectionName("custom-.cfg"))
        assertNull(esdeCollectionName("custom-   .cfg"))
        assertNull(esdeCollectionName("RPGs.cfg"))
        assertNull(esdeCollectionName("custom-RPGs.txt"))
    }

    @Test
    fun `a long name is cut to the longest Jarn saves`() {
        val name = esdeCollectionName("custom-${"a".repeat(60)}.cfg")!!

        assertEquals(40, name.length)
    }

    @Test
    fun `rompath lines name the system folder and the relative path`() {
        val entries = parseEsdeCollection("%ROMPATH%/snes/Chrono Trigger.sfc\n%ROMPATH%/gba/sub/Golden Sun.gba\n")

        assertEquals(
            listOf(
                EsdeCollectionEntry.RomPath("snes", "Chrono Trigger.sfc"),
                EsdeCollectionEntry.RomPath("gba", "sub/Golden Sun.gba"),
            ),
            entries,
        )
    }

    @Test
    fun `a doubled slash after rompath and backslashes are accepted`() {
        val entries = parseEsdeCollection("%ROMPATH%//snes//Mario.sfc\n%ROMPATH%\\gba\\Zelda.gba")

        assertEquals(
            listOf(EsdeCollectionEntry.RomPath("snes", "Mario.sfc"), EsdeCollectionEntry.RomPath("gba", "Zelda.gba")),
            entries,
        )
    }

    @Test
    fun `absolute lines keep the full path, with sdcard as internal storage`() {
        val entries = parseEsdeCollection("/storage/ABCD-1234/Games/snes/Mario.sfc\n/sdcard/ROMs/gba/Zelda.gba")

        assertEquals(
            listOf(
                EsdeCollectionEntry.Absolute("/storage/ABCD-1234/Games/snes/Mario.sfc"),
                EsdeCollectionEntry.Absolute("/storage/emulated/0/ROMs/gba/Zelda.gba"),
            ),
            entries,
        )
    }

    @Test
    fun `CRLF, a BOM and blank lines are ignored`() {
        val entries = parseEsdeCollection("﻿%ROMPATH%/snes/A.sfc\r\n\r\n   \r\n%ROMPATH%/snes/B.sfc\r\n")

        assertEquals(listOf(EsdeCollectionEntry.RomPath("snes", "A.sfc"), EsdeCollectionEntry.RomPath("snes", "B.sfc")), entries)
    }

    @Test
    fun `a duplicate line is read once`() {
        val entries = parseEsdeCollection("%ROMPATH%/snes/A.sfc\n%ROMPATH%/snes/A.sfc\r\n")

        assertEquals(listOf(EsdeCollectionEntry.RomPath("snes", "A.sfc")), entries)
    }

    @Test
    fun `a line in neither form is unknown`() {
        val entries = parseEsdeCollection("Mario.sfc\n%ROMPATH%/Mario.sfc")

        assertEquals(
            listOf(EsdeCollectionEntry.Unknown("Mario.sfc"), EsdeCollectionEntry.Unknown("%ROMPATH%/Mario.sfc")),
            entries,
        )
    }

    @Test
    fun `a rompath folder maps through its aliases`() {
        val keys = esdeCollectionCandidates(EsdeCollectionEntry.RomPath("SFC", "Mario.sfc"), emptyList(), ::systemFor)

        assertEquals(listOf(EsdeCollectionKey("snes", "Mario.sfc")), keys)
    }

    @Test
    fun `an unknown system has no candidate`() {
        assertEquals(emptyList<EsdeCollectionKey>(), esdeCollectionCandidates(EsdeCollectionEntry.RomPath("mystery", "X.bin"), emptyList(), ::systemFor))
        assertEquals(emptyList<EsdeCollectionKey>(), esdeCollectionCandidates(EsdeCollectionEntry.Unknown("X"), emptyList(), ::systemFor))
    }

    @Test
    fun `an absolute path is matched against folders of systems and system folders`() {
        val roots = listOf(
            EsdeRomRoot("/storage/emulated/0/ROMs"),
            EsdeRomRoot("/storage/ABCD-1234/SuperNintendo/", systemId = "snes"),
        )

        assertEquals(
            listOf(EsdeCollectionKey("gba", "sub/Zelda.gba")),
            esdeCollectionCandidates(EsdeCollectionEntry.Absolute("/storage/emulated/0/ROMs/gba/sub/Zelda.gba"), roots, ::systemFor),
        )
        assertEquals(
            listOf(EsdeCollectionKey("snes", "Mario.sfc")),
            esdeCollectionCandidates(EsdeCollectionEntry.Absolute("/storage/ABCD-1234/SuperNintendo/Mario.sfc"), roots, ::systemFor),
        )
    }

    @Test
    fun `an absolute path outside every root, or a sibling sharing a prefix, has no candidate`() {
        val roots = listOf(EsdeRomRoot("/storage/emulated/0/ROMs"))

        assertEquals(emptyList<EsdeCollectionKey>(), esdeCollectionCandidates(EsdeCollectionEntry.Absolute("/storage/emulated/0/ROMs2/gba/Zelda.gba"), roots, ::systemFor))
        assertEquals(emptyList<EsdeCollectionKey>(), esdeCollectionCandidates(EsdeCollectionEntry.Absolute("/elsewhere/gba/Zelda.gba"), roots, ::systemFor))
    }

    @Test
    fun `the entry path joins rompath lines to the ROMs folder`() {
        assertEquals(
            "/storage/emulated/0/ROMs/snes/Mario.sfc",
            esdeEntryPath(EsdeCollectionEntry.RomPath("snes", "Mario.sfc"), "/storage/emulated/0/ROMs/"),
        )
        assertNull(esdeEntryPath(EsdeCollectionEntry.RomPath("snes", "Mario.sfc"), null))
        assertEquals("/x/y.sfc", esdeEntryPath(EsdeCollectionEntry.Absolute("/x/y.sfc"), null))
    }
}
