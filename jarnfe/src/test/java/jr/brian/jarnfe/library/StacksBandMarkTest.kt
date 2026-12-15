package jr.brian.jarnfe.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StacksBandMarkTest {
    private val marks = "file:///android_asset/stacks_band_logos"

    private fun bundled(name: String) = "$BUNDLED_SYSTEM_LOGOS_PREFIX$name.svg"

    @Test
    fun `DS, 3DS and N64 swap their bundled logo for the compact mark`() {
        assertEquals("$marks/nds.svg", stacksBandMark("nds", bundled("nds"))?.path)
        assertEquals("$marks/n3ds.svg", stacksBandMark("n3ds", bundled("n3ds"))?.path)
        assertEquals("$marks/n3ds.svg", stacksBandMark("3ds", bundled("3ds"))?.path)
        assertEquals("$marks/n64.svg", stacksBandMark("n64", bundled("n64"))?.path)
    }

    @Test
    fun `ids match whatever their case`() {
        assertEquals("$marks/nds.svg", stacksBandMark("NDS", bundled("nds"))?.path)
    }

    @Test
    fun `a system with no logo still gets its compact mark`() {
        assertEquals("$marks/nds.svg", stacksBandMark("nds", null)?.path)
        assertEquals("$marks/n64.svg", stacksBandMark("n64", " ")?.path)
    }

    @Test
    fun `a player's or theme's own logo stays`() {
        val custom = "/sdcard/ES-DE/downloaded_media/system_logos/nds.png"
        assertEquals(custom, stacksBandMark("nds", custom)?.path)
        assertFalse(stacksBandMark("n64", custom)!!.upright)
    }

    @Test
    fun `other systems keep their logo or none`() {
        assertEquals(bundled("ps2"), stacksBandMark("ps2", bundled("ps2"))?.path)
        assertNull(stacksBandMark("ps2", null))
        assertNull(stacksBandMark("gba", ""))
    }

    @Test
    fun `only the N64 cube stays upright`() {
        assertTrue(stacksBandMark("n64", null)!!.upright)
        assertFalse(stacksBandMark("nds", null)!!.upright)
        assertFalse(stacksBandMark("3ds", null)!!.upright)
    }

    @Test
    fun `the band carries the mark and its system's case`() {
        val band = stacksCaseBand("n64", bundled("n64"), forGame = false)
        assertEquals("$marks/n64.svg", band.logoPath)
        assertTrue(band.logoUpright)
        assertFalse(band.forGame)
        assertEquals(jarnSystemCase("n64"), band.case)
    }
}
