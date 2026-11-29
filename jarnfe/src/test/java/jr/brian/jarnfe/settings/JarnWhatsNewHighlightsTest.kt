package jr.brian.jarnfe.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnWhatsNewHighlightsTest {

    @Test
    fun `every build of the release gets the highlights`() {
        listOf("4.4.0", "4.4.1", "4.4.0h", "4.4.0-rc", "4.4.0h-rc", "4.4.0-debug").forEach {
            assertTrue(it, isHighlightsRelease(it, "4.4"))
        }
    }

    @Test
    fun `other releases leave them out`() {
        listOf("4.3.0", "4.5.0", "4.40.0", "5.4.0", "", "Unknown").forEach {
            assertFalse(it, isHighlightsRelease(it, "4.4"))
        }
    }

    @Test
    fun `a blank release shows nothing`() {
        assertFalse(isHighlightsRelease("4.4.0", ""))
    }

    @Test
    fun `highlights are a bold title over one bullet per feature`() {
        assertEquals(
            "**New in Jarn**\n- One\n- Two",
            jarnWhatsNewHighlightsMarkdown("New in Jarn", listOf("One", "Two")),
        )
    }

    @Test
    fun `no features means no block`() {
        assertEquals("", jarnWhatsNewHighlightsMarkdown("New in Jarn", emptyList()))
    }

    @Test
    fun `the reader shows highlights as plain bullets`() {
        assertEquals(
            "New in Jarn\n• One",
            jarnPlainPatchNotes(jarnWhatsNewHighlightsMarkdown("New in Jarn", listOf("One"))),
        )
    }
}
