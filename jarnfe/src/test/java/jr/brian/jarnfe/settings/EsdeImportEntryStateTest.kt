package jr.brian.jarnfe.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EsdeImportEntryStateTest {
    private var seen = false
    private fun state(returning: Boolean = false) = EsdeImportEntryState({ seen }, { seen = true }, returning)

    @Test
    fun `the first open shows the notice and the list waits for it to leave`() {
        val entry = state()
        entry.toggle()
        assertTrue(entry.noticeOpen)
        assertNull(entry.mode)

        entry.dismissNotice()
        assertTrue(seen)
        assertFalse(entry.noticeOpen)
        assertNull(entry.mode)

        entry.noticeClosed()
        assertEquals(EsdeImportMode.Browse, entry.mode)
    }

    @Test
    fun `once seen the list opens straight away and A closes it again`() {
        seen = true
        val entry = state()
        entry.toggle()
        assertFalse(entry.noticeOpen)
        assertEquals(EsdeImportMode.Browse, entry.mode)
        entry.toggle()
        assertNull(entry.mode)
    }

    @Test
    fun `coming back from the copy script shows the notice when it was never seen`() {
        val entry = state(returning = true)
        assertTrue(entry.noticeOpen)
        assertNull(entry.mode)
        seen = true
        assertEquals(EsdeImportMode.Browse, state(returning = true).mode)
    }

    @Test
    fun `a second dismiss does nothing`() {
        var marks = 0
        val entry = EsdeImportEntryState({ marks > 0 }, { marks++ })
        entry.toggle()
        entry.dismissNotice()
        entry.dismissNotice()
        assertEquals(1, marks)
    }
}
