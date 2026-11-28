package jr.brian.jarnfe.themes

import android.app.Application
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import jr.brian.jarnfe.R
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

private const val EM_DASH = '\u2014'

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeCopyScriptTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val script get() = JarnThemeCopyScript.read(context)

    @Test
    fun `every script line has exactly one explanation`() {
        val lines = JarnThemeCopyScript.lines(script)
        val explanations = context.resources.getStringArray(R.array.jarnfe_esde_script_lines)
        assertEquals(6, lines.size)
        assertEquals(lines.size, explanations.size)
        assertTrue(explanations.all { it.isNotBlank() })
    }

    @Test
    fun `the script is plain LF text that the Thor's sh runner accepts`() {
        val text = script
        assertFalse(text.contains('\r'))
        assertTrue(text.startsWith("#!/system/bin/sh\n"))
        assertTrue(text.endsWith("\n"))
        assertTrue(text.all { it.code in 0x0A..0x7E })
    }

    @Test
    fun `the script copies only, with no deletes, moves or network`() {
        val words = script.split(Regex("[\\s;|&()]+")).toSet()
        listOf("rm", "mv", "rmdir", "curl", "wget", "nc", "dd", "chmod", "chown").forEach {
            assertFalse("script uses $it", it in words)
        }
        assertFalse("set -e means nothing when each line runs alone", script.contains("set -e"))
    }

    @Test
    fun `the explanations have no em dashes`() {
        val explanations = context.resources.getStringArray(R.array.jarnfe_esde_script_lines)
        assertTrue(explanations.none { it.contains(EM_DASH) })
    }

    @Test
    fun `the script passes a shell syntax check`() {
        val sh = File("/bin/sh")
        assumeTrue(sh.canExecute())
        val file = File.createTempFile("jarn-copy", ".sh").apply { writeText(script) }
        val process = ProcessBuilder(sh.path, "-n", file.path).redirectErrorStream(true).start()
        assumeTrue(process.waitFor(10, TimeUnit.SECONDS))
        assertEquals(process.inputStream.bufferedReader().readText(), 0, process.exitValue())
        file.delete()
    }

    @Test
    fun `save writes the asset bytes to Downloads and overwrites its own copy`() = runTest {
        val provider = Robolectric.setupContentProvider(FakeDownloads::class.java, MediaStore.AUTHORITY)
        val saver = JarnScriptSaver(context.contentResolver)

        val first = saver.save(script)
        val second = saver.save(script)

        assertEquals(ScriptSaveResult.Saved(JarnThemeCopyScript.FILE_NAME, replaced = false), first)
        assertEquals(ScriptSaveResult.Saved(JarnThemeCopyScript.FILE_NAME, replaced = true), second)
        assertEquals(1, provider.rows.size)
        val row = provider.rows.values.single()
        assertEquals("Download/", row.relativePath)
        assertEquals(0, row.pending)
        assertEquals(script, row.file.readText())
    }

    @Test
    fun `save reports a failure when Downloads refuses the file`() = runTest {
        val provider = Robolectric.setupContentProvider(FakeDownloads::class.java, MediaStore.AUTHORITY)
        provider.refuseInserts = true
        assertEquals(ScriptSaveResult.Failed, JarnScriptSaver(context.contentResolver).save(script))
    }

    /** Just enough of MediaStore's Downloads collection for the saver's insert, query and write. */
    class FakeDownloads : ContentProvider() {
        class Row(val name: String, val relativePath: String, var pending: Int, val file: File)

        val rows = linkedMapOf<Long, Row>()
        var refuseInserts = false
        private var nextId = 1L

        override fun onCreate() = true

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            if (refuseInserts || values == null) return null
            val id = nextId++
            rows[id] = Row(
                name = values.getAsString(MediaStore.MediaColumns.DISPLAY_NAME),
                relativePath = values.getAsString(MediaStore.MediaColumns.RELATIVE_PATH),
                pending = values.getAsInteger(MediaStore.MediaColumns.IS_PENDING) ?: 0,
                file = File.createTempFile("download", ".bin"),
            )
            return ContentUris.withAppendedId(uri, id)
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            val columns = projection ?: arrayOf(MediaStore.MediaColumns._ID)
            val cursor = MatrixCursor(columns)
            matching(uri, selectionArgs).forEach { (id, row) ->
                cursor.addRow(columns.map { if (it == MediaStore.MediaColumns._ID) id else row.name })
            }
            return cursor
        }

        private fun matching(uri: Uri, args: Array<out String>?): List<Pair<Long, Row>> {
            val id = uri.lastPathSegment?.toLongOrNull()
            return rows.entries
                .filter { (key, row) -> if (id != null) key == id else row.name == args?.get(0) && row.relativePath == args[1] }
                .map { it.key to it.value }
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            val row = rows[ContentUris.parseId(uri)] ?: return 0
            values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING)?.let { row.pending = it }
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
            if (rows.remove(ContentUris.parseId(uri)) != null) 1 else 0

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val row = rows.getValue(ContentUris.parseId(uri))
            return ParcelFileDescriptor.open(row.file, ParcelFileDescriptor.parseMode(mode))
        }
    }
}
