package jr.brian.jarnfe.themes

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import jr.brian.jarnfe.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeOnlyNameTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val script get() = JarnThemeCopyScript.read(context)

    private val injections = listOf(
        "\"; rm -rf /",
        "\$(reboot)",
        "\${HOME}",
        "`reboot`",
        "horizon\nrm -rf /",
        "horizon\r",
        "../../system",
        "../",
        "a/b",
        "horizon es-de",
        " horizon",
        "\"horizon\"",
        "'horizon'",
        "horizon;reboot",
        "horizon&&reboot",
        "horizon|sh",
        "horizon>x",
        "*",
        "~root",
        "horizon\\",
        "hélio",
        "horizon\u0000",
    )

    @Test
    fun `plain folder names pass`() {
        listOf("", "horizon-es-de", "Elegance_ES-DE", "coinops.v2", "a", "a".repeat(64), "...").forEach {
            assertEquals(it, OnlyNameCheck.Ok, JarnThemeOnlyName.check(it))
        }
    }

    @Test
    fun `shell injection attempts are all rejected`() {
        injections.forEach { assertNotEquals(it, OnlyNameCheck.Ok, JarnThemeOnlyName.check(it)) }
        injections.forEach { name -> assertThrows(IllegalArgumentException::class.java) { JarnThemeOnlyName.fill(script, name) } }
    }

    @Test
    fun `no accepted name can close the single-quoted sh -c the one-theme line runs`() {
        injections.filter { '\'' in it }.forEach { assertNotEquals(it, OnlyNameCheck.Ok, JarnThemeOnlyName.check(it)) }
        val line = JarnThemeOnlyName.oneThemeLine("horizon-es-de")
        val inner = line.substringAfter("setsid sh -c '").substringBefore("' > ${JarnThemeOnlyName.LOG} 2>&1 &")
        assertFalse(inner.contains('\''))
        assertTrue(inner.contains("cp -R ${JarnThemeOnlyName.FROM}/horizon-es-de ${JarnThemeOnlyName.TO}/"))
    }

    @Test
    fun `dot names, a leading dash and long names have their own reasons`() {
        assertEquals(OnlyNameCheck.NotAName, JarnThemeOnlyName.check("."))
        assertEquals(OnlyNameCheck.NotAName, JarnThemeOnlyName.check(".."))
        assertEquals(OnlyNameCheck.NotAName, JarnThemeOnlyName.check("-rf"))
        assertEquals(OnlyNameCheck.TooLong, JarnThemeOnlyName.check("a".repeat(65)))
        assertEquals(OnlyNameCheck.BadCharacters, JarnThemeOnlyName.check("a b"))
    }

    @Test
    fun `fill replaces only the copy line and keeps every other byte`() {
        val original = script
        val filled = JarnThemeOnlyName.fill(original, "horizon-es-de")
        val before = JarnThemeCopyScript.lines(original)
        val after = JarnThemeCopyScript.lines(filled)
        assertEquals(before.size, after.size)
        assertTrue(before[4].startsWith("setsid sh -c 'for theme in "))
        assertEquals(JarnThemeOnlyName.oneThemeLine("horizon-es-de"), after[4])
        before.indices.filter { it != 4 }.forEach { assertEquals(before[it], after[it]) }
        assertTrue(filled.endsWith("\n"))
        assertEquals(original, JarnThemeOnlyName.fill(original, ""))
    }

    @Test
    fun `the copy line is found by content, empty and filled`() {
        assertEquals(5, JarnThemeOnlyName.lineNumber(script))
        assertEquals(5, JarnThemeOnlyName.lineNumber(JarnThemeOnlyName.fill(script, "horizon-es-de")))
        assertEquals(JarnThemeCopyScript.lines(script)[4], JarnThemeOnlyName.copyLine(script, ""))
    }

    @Test
    fun `the name is read back from a one-theme line only`() {
        assertEquals("coinops.v2", JarnThemeOnlyName.nameIn(JarnThemeOnlyName.oneThemeLine("coinops.v2")))
        JarnThemeCopyScript.lines(script).forEach { assertEquals(null, JarnThemeOnlyName.nameIn(it)) }
    }

    @Test
    fun `explanations match the script line count empty and filled`() {
        val explanations = context.resources.getStringArray(R.array.jarnfe_esde_script_lines)
        assertEquals(6, explanations.size)
        assertEquals(6, JarnThemeCopyScript.lines(JarnThemeOnlyName.fill(script, "horizon-es-de")).size)
    }

    @Test
    fun `the filled script passes a shell syntax check`() {
        val sh = File("/bin/sh")
        assumeTrue(sh.canExecute())
        listOf("", "horizon-es-de", "a".repeat(64), "...").forEach { name ->
            val file = File.createTempFile("jarn-only", ".sh").apply { writeText(JarnThemeOnlyName.fill(script, name)) }
            val process = ProcessBuilder(sh.path, "-n", file.path).redirectErrorStream(true).start()
            assumeTrue(process.waitFor(10, TimeUnit.SECONDS))
            assertEquals(process.inputStream.bufferedReader().readText(), 0, process.exitValue())
            file.delete()
        }
    }

    @Test
    fun `a bad draft never reaches the shown name and cannot be finished`() {
        val editor = JarnOnlyNameEditor()
        editor.open()
        editor.type("hor")
        editor.type("hor\"; rm")
        assertEquals("hor", editor.shownName)
        assertEquals(OnlyNameCheck.BadCharacters, editor.problem)
        assertEquals(OnlyNameFinish.Rejected, editor.finish("hor\"; rm"))
        assertTrue(editor.editing)
        assertEquals("", editor.name)
        assertEquals(OnlyNameFinish.Set, editor.finish("horizon"))
        assertFalse(editor.editing)
        assertEquals("horizon", editor.name)
    }

    @Test
    fun `cancel keeps the old name and finishing empty clears it`() {
        val editor = JarnOnlyNameEditor()
        editor.open()
        editor.finish("horizon")
        editor.open()
        editor.type("other")
        editor.cancel()
        assertEquals("horizon", editor.name)
        assertEquals("horizon", editor.shownName)
        editor.open()
        assertEquals(OnlyNameFinish.Cleared, editor.finish(""))
        assertEquals("", editor.name)
    }
}
