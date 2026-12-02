package jr.brian.home.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PatchNotesUtilTest {

    private val releaseNotes = "# What's New\n\n- Faster library\n\n4.5.0\n"
    private val rcNotes = "# What's New\n\n- Faster library\n\n4.5.0-rc\n"

    @Test
    fun `standard build matches release notes`() {
        assertTrue(PatchNotesUtil.notesMatchVersion(releaseNotes, "4.5.0"))
    }

    @Test
    fun `hidden build matches release notes`() {
        assertTrue(PatchNotesUtil.notesMatchVersion(releaseNotes, "4.5.0h"))
    }

    @Test
    fun `rc build matches rc notes`() {
        assertTrue(PatchNotesUtil.notesMatchVersion(rcNotes, "4.5.0-rc"))
    }

    @Test
    fun `hidden rc build matches rc notes`() {
        assertTrue(PatchNotesUtil.notesMatchVersion(rcNotes, "4.5.0h-rc"))
    }

    @Test
    fun `trailing newlines and spaces are ignored`() {
        assertTrue(PatchNotesUtil.notesMatchVersion("notes\n\n4.5.0-rc  \n\n", "4.5.0h-rc"))
        assertTrue(PatchNotesUtil.notesMatchVersion("notes\n\n4.5.0", "4.5.0"))
    }

    @Test
    fun `match is case insensitive`() {
        assertTrue(PatchNotesUtil.notesMatchVersion("notes\n\n4.5.0-RC\n", "4.5.0H-rc"))
    }

    @Test
    fun `different version does not match`() {
        assertFalse(PatchNotesUtil.notesMatchVersion(releaseNotes, "4.4.1"))
        assertFalse(PatchNotesUtil.notesMatchVersion(rcNotes, "4.4.1h-rc"))
    }

    @Test
    fun `rc notes do not match a release build`() {
        assertFalse(PatchNotesUtil.notesMatchVersion(rcNotes, "4.5.0"))
        assertFalse(PatchNotesUtil.notesMatchVersion(rcNotes, "4.5.0h"))
    }

    @Test
    fun `release notes do not match an rc build`() {
        assertFalse(PatchNotesUtil.notesMatchVersion(releaseNotes, "4.5.0-rc"))
        assertFalse(PatchNotesUtil.notesMatchVersion(releaseNotes, "4.5.0h-rc"))
    }
}
