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
 * line to the next, and it closes its output early. These tests run the script exactly that way,
 * against temp folders, and wait for the detached copy to finish through its log.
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
    private val log get() = File(root, "jarn-copy-log.txt")
    private val bin get() = File(root, "bin")

    /** A run's two outputs: what the Thor's runner shows, and the detached copy's log. */
    private class Run(val runner: String, val log: String)

    @Before
    fun setUp() {
        assumeTrue(sh.canExecute())
        root = Files.createTempDirectory("jarn-lines").toFile()
        setsidShim()
    }

    @After
    fun tearDown() {
        if (::root.isInitialized) root.deleteRecursively()
    }

    @Test
    fun `run line by line it copies every theme and skips the theme list`() {
        downloads()
        val run = runLineByLine(script)
        assertEquals(ALL, to.list().orEmpty().toSet())
        assertEquals("one", File(to, "alpha/theme.xml").readText())
        assertEquals("art", File(to, "beta-es-de/art/logo.svg").readText())
        ALL.forEach { assertTrue(run.log.contains("Copied $it")) }
        assertFalse(run.log.contains("themes-list"))
        assertTrue(run.runner.contains("keeps going in the background"))
    }

    @Test
    fun `the copy writes nothing to the runner, only to its log`() {
        downloads()
        listOf(script, JarnThemeOnlyName.fill(script, "gamma")).forEach { text ->
            val run = runLineByLine(text)
            assertFalse(run.runner.contains("Copied"))
            assertFalse(run.runner.contains("Done"))
            assertEquals("Done", run.log.lines().last { it.isNotBlank() })
        }
    }

    @Test
    fun `the copy finishes even when the runner closes its output at once`() {
        downloads()
        listOf(script to ALL, JarnThemeOnlyName.fill(script, "gamma") to setOf("gamma")).forEach { (text, expected) ->
            to.deleteRecursively()
            runLineByLine(text, closeOutputEarly = true)
            assertEquals(expected, to.list().orEmpty().toSet())
            assertEquals("big", File(to, "gamma/big.bin").readText())
        }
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
        val run = runLineByLine(JarnThemeOnlyName.fill(script, "beta-es-de"))
        assertEquals(setOf("beta-es-de"), to.list().orEmpty().toSet())
        assertTrue(run.log.contains("Copied beta-es-de"))
        File(from, "beta-es-de/art/logo.svg").writeText("new art")
        runLineByLine(JarnThemeOnlyName.fill(script, "beta-es-de"))
        assertEquals("new art", File(to, "beta-es-de/art/logo.svg").readText())
        assertFalse(File(to, "beta-es-de/beta-es-de").exists())
    }

    @Test
    fun `a missing named theme copies nothing and says so`() {
        downloads()
        val run = runLineByLine(JarnThemeOnlyName.fill(script, "horizon-es-de"), copies = false)
        assertTrue(to.list().orEmpty().isEmpty())
        assertTrue(run.runner.contains("No theme called horizon-es-de in ES-DE's downloads. Nothing to copy."))
        val themesList = runLineByLine(JarnThemeOnlyName.fill(script, "themes-list"), copies = false)
        assertTrue(to.list().orEmpty().isEmpty())
        assertTrue(themesList.runner.contains("No theme called themes-list"))
    }

    @Test
    fun `no ES-DE downloads copies nothing and says so`() {
        val run = runLineByLine(script)
        assertTrue(to.list().orEmpty().isEmpty())
        assertTrue(run.runner.contains("No ES-DE downloads found. Nothing to copy."))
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
        theme("gamma", "big.bin" to "big")
        File(from, "themes-list").mkdirs()
        File(from, "themes-list/list.json").writeText("{}")
        File(from, "stray.txt").writeText("not a theme")
    }

    private fun theme(name: String, vararg files: Pair<String, String>) {
        File(from, "$name/capabilities.xml").apply { parentFile?.mkdirs() }.writeText("<themeCapabilities/>")
        files.forEach { (path, text) -> File(from, "$name/$path").apply { parentFile?.mkdirs() }.writeText(text) }
    }

    /** The Thor has setsid; a host without it (macOS) gets a stand-in that just runs the command. */
    private fun setsidShim() {
        val found = ProcessBuilder(sh.path, "-c", "command -v setsid").start().waitFor() == 0
        if (found) return
        bin.mkdirs()
        File(bin, "setsid").apply { writeText("#!/bin/sh\nexec \"\$@\"\n") }.setExecutable(true)
    }

    /**
     * Each line in its own sh, the way the Thor runs it, with the device paths pointed at [root].
     * [closeOutputEarly] drops the runner's end of the pipe before reading, as the Thor does. When
     * the script [copies], waits for the detached copy's log to say Done.
     */
    private fun runLineByLine(text: String, copies: Boolean = true, closeOutputEarly: Boolean = false): Run {
        log.delete()
        val runner = JarnThemeCopyScript.lines(text).joinToString("") { line ->
            val local = line.replace(JarnThemeOnlyName.LOG, log.path)
                .replace(JarnThemeOnlyName.FROM, from.path)
                .replace(JarnThemeOnlyName.TO, to.path)
            assertFalse("path left unrewritten: $local", "/sdcard" in local)
            val builder = ProcessBuilder(sh.path, "-c", local).redirectErrorStream(true)
            if (bin.isDirectory) builder.environment()["PATH"] = "${bin.path}:${System.getenv("PATH")}"
            val process = builder.start()
            val output = if (closeOutputEarly) {
                process.inputStream.close()
                ""
            } else {
                process.inputStream.bufferedReader().readText()
            }
            assertTrue(process.waitFor(30, TimeUnit.SECONDS))
            output
        }
        return Run(runner, if (copies) awaitDone() else "")
    }

    private fun awaitDone(): String {
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline) {
            val text = if (log.isFile) log.readText() else ""
            if (text.lines().any { it == "Done" }) return text
            Thread.sleep(50)
        }
        throw AssertionError("the detached copy never wrote Done to its log")
    }

    private companion object {
        val ALL = setOf("alpha", "beta-es-de", "gamma")
    }
}
