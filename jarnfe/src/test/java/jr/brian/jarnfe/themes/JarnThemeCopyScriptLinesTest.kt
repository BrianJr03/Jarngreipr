package jr.brian.jarnfe.themes

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * The Thor's Run script as Root hands each line to its own root sh, so nothing carries from one
 * line to the next. These tests run the script exactly that way, against temp folders.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnThemeCopyScriptLinesTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val script get() = JarnThemeCopyScript.read(context)
    private val sh = File("/bin/sh")
    private lateinit var root: File
    private val from get() = File(root, "from")
    private val to get() = File(root, "to")

    @Before
    fun setUp() {
        assumeTrue(sh.canExecute())
        root = Files.createTempDirectory("jarn-lines").toFile()
    }

    @After
    fun tearDown() {
        if (::root.isInitialized) root.deleteRecursively()
    }

    @Test
    fun `run line by line it copies every theme and skips the theme list`() {
        downloads()
        val output = runLineByLine(script)
        assertEquals(setOf("alpha", "beta-es-de"), to.list().orEmpty().toSet())
        assertEquals("one", File(to, "alpha/theme.xml").readText())
        assertEquals("art", File(to, "beta-es-de/art/logo.svg").readText())
        assertTrue(output.contains("Copied alpha"))
        assertTrue(output.contains("Copied beta-es-de"))
        assertFalse(output.contains("themes-list"))
        assertTrue(output.contains("Done."))
    }

    @Test
    fun `running it again refreshes files in place without nesting a copy`() {
        downloads()
        runLineByLine(script)
        File(from, "alpha/theme.xml").writeText("two")
        runLineByLine(script)
        assertEquals("two", File(to, "alpha/theme.xml").readText())
        assertFalse(File(to, "alpha/alpha").exists())
        assertFalse(File(to, "beta-es-de/beta-es-de").exists())
    }

    @Test
    fun `a filled script run line by line copies only the named theme`() {
        downloads()
        val output = runLineByLine(JarnThemeOnlyName.fill(script, "beta-es-de"))
        assertEquals(setOf("beta-es-de"), to.list().orEmpty().toSet())
        assertTrue(output.contains("Copied beta-es-de"))
        File(from, "beta-es-de/art/logo.svg").writeText("new art")
        runLineByLine(JarnThemeOnlyName.fill(script, "beta-es-de"))
        assertEquals("new art", File(to, "beta-es-de/art/logo.svg").readText())
        assertFalse(File(to, "beta-es-de/beta-es-de").exists())
    }

    @Test
    fun `a missing named theme copies nothing and says so`() {
        downloads()
        val output = runLineByLine(JarnThemeOnlyName.fill(script, "horizon-es-de"))
        assertTrue(to.list().orEmpty().isEmpty())
        assertTrue(output.contains("No theme called horizon-es-de in ES-DE's downloads. Nothing to copy."))
        val themesList = runLineByLine(JarnThemeOnlyName.fill(script, "themes-list"))
        assertTrue(to.list().orEmpty().isEmpty())
        assertTrue(themesList.contains("No theme called themes-list"))
    }

    @Test
    fun `no ES-DE downloads copies nothing and says so`() {
        val output = runLineByLine(script)
        assertTrue(to.list().orEmpty().isEmpty())
        assertTrue(output.contains("No ES-DE downloads found. Nothing to copy."))
    }

    @Test
    fun `no line uses a variable set on an earlier line`() {
        listOf(script, JarnThemeOnlyName.fill(script, "horizon-es-de")).forEach { text ->
            JarnThemeCopyScript.lines(text).filterNot { it.startsWith("#") }.forEach { line ->
                val used = Regex("\\$\\{?([A-Za-z_][A-Za-z0-9_]*)").findAll(line).map { it.groupValues[1] }.toSet()
                val set = Regex("(?:\\bfor\\s+([A-Za-z_][A-Za-z0-9_]*)\\s+in\\b)|(?:\\b([A-Za-z_][A-Za-z0-9_]*)=)")
                    .findAll(line).map { it.groupValues[1].ifEmpty { it.groupValues[2] } }.toSet()
                assertTrue("line uses ${used - set} from elsewhere: $line", set.containsAll(used))
            }
        }
    }

    @Test
    fun `every line is a complete command on its own`() {
        listOf(script, JarnThemeOnlyName.fill(script, "horizon-es-de")).forEach { text ->
            JarnThemeCopyScript.lines(text).forEach { line ->
                val process = ProcessBuilder(sh.path, "-n", "-c", line).redirectErrorStream(true).start()
                assumeTrue(process.waitFor(10, TimeUnit.SECONDS))
                assertEquals(line + process.inputStream.bufferedReader().readText(), 0, process.exitValue())
            }
        }
    }

    private fun downloads() {
        theme("alpha", "theme.xml" to "one")
        theme("beta-es-de", "art/logo.svg" to "art")
        File(from, "themes-list").mkdirs()
        File(from, "themes-list/list.json").writeText("{}")
        File(from, "stray.txt").writeText("not a theme")
    }

    private fun theme(name: String, vararg files: Pair<String, String>) {
        File(from, "$name/capabilities.xml").apply { parentFile?.mkdirs() }.writeText("<themeCapabilities/>")
        files.forEach { (path, text) -> File(from, "$name/$path").apply { parentFile?.mkdirs() }.writeText(text) }
    }

    /** Each line in its own sh, the way the Thor runs it, with the device paths pointed at [root]. */
    private fun runLineByLine(text: String): String =
        JarnThemeCopyScript.lines(text).joinToString("") { line ->
            val local = line.replace(JarnThemeOnlyName.FROM, from.path).replace(JarnThemeOnlyName.TO, to.path)
            assertFalse("path left unrewritten: $local", "/sdcard" in local)
            val process = ProcessBuilder(sh.path, "-c", local).redirectErrorStream(true).start()
            assertTrue(process.waitFor(30, TimeUnit.SECONDS))
            process.inputStream.bufferedReader().readText()
        }
}
