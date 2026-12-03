package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import jr.brian.core.ui.theme.JarnLooks
import jr.brian.core.ui.theme.jarnContrastRatio
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryStacksCoverColorTest {
    private class CountingSampler(var color: Color? = Color(0xFF2266CC)) : StacksCoverSampler {
        var calls = 0
        override fun sample(path: String): Color? {
            calls++
            return color
        }
    }

    private class MemoryStore : StacksCoverColorStore {
        var saved: Map<String, StacksCoverSample> = emptyMap()
        override fun load() = saved
        override fun save(samples: Map<String, StacksCoverSample>) {
            saved = samples
        }
    }

    @Test
    fun `cover spines keep the title readable for black, white and saturated covers on every Look`() {
        val covers = listOf(Color.Black, Color.White, Color(0xFFFF0000), Color(0xFFFFEE00), Color(0xFF00FF66), Color(0xFF1133FF))
        JarnLooks.All.forEach { look ->
            val colors = look.colors
            covers.forEach { cover ->
                val body = stacksCoverBody(cover, colors.raised, colors.textHigh)
                assertTrue(
                    "${look.id} cover $cover: ${jarnContrastRatio(colors.textHigh, body)}",
                    jarnContrastRatio(colors.textHigh, body) >= STACKS_SPINE_TITLE_CONTRAST ||
                        body == colors.raised,
                )
            }
        }
    }

    @Test
    fun `a cover colour that already reads keeps the full cover mix`() {
        val raised = Color(0xFF212D37)
        val body = stacksCoverBody(Color(0xFF1133FF), raised, Color(0xFFEAF3F8))
        assertEquals(lerp(raised, Color(0xFF1133FF), STACKS_COVER_MIX), body)
    }

    @Test
    fun `a bright cover steps down from the full mix only as far as the title needs`() {
        val raised = Color(0xFF212D37)
        val title = Color(0xFFEAF3F8)
        val yellow = Color(0xFFFFEE00)
        val body = stacksCoverBody(yellow, raised, title)
        assertTrue(body != lerp(raised, yellow, STACKS_COVER_MIX))
        assertTrue(jarnContrastRatio(title, body) >= STACKS_SPINE_TITLE_CONTRAST)
        assertTrue(jarnContrastRatio(title, lerp(raised, yellow, STACKS_COVER_MIX)) < STACKS_SPINE_TITLE_CONTRAST)
    }

    @Test
    fun `a cover is sampled once per file date and again when the file changes`() {
        val sampler = CountingSampler()
        var mtime = 100L
        val colors = StacksCoverColors(sampler, MemoryStore(), mtimeOf = { mtime })
        colors.resolve(listOf("a.png", "a.png"))
        colors.resolve(listOf("a.png"))
        assertEquals(1, sampler.calls)
        mtime = 200L
        colors.resolve(listOf("a.png"))
        assertEquals(2, sampler.calls)
    }

    @Test
    fun `colours sampled before come back from the store without sampling`() {
        val store = MemoryStore()
        StacksCoverColors(CountingSampler(), store, mtimeOf = { 7L }).resolve(listOf("a.png", "b.png"))
        val sampler = CountingSampler()
        val found = StacksCoverColors(sampler, store, mtimeOf = { 7L }).resolve(listOf("a.png", "b.png"))
        assertEquals(0, sampler.calls)
        assertEquals(Color(0xFF2266CC), found["a.png"])
    }

    @Test
    fun `missing files are skipped and covers with no usable colour are not sampled again`() {
        val sampler = CountingSampler(color = null)
        val colors = StacksCoverColors(sampler, null, mtimeOf = { if (it == "gone.png") 0L else 5L })
        val found = colors.resolve(listOf("gone.png", "clear.png"))
        assertTrue("gone.png" !in found)
        assertNull(found["clear.png"])
        colors.resolve(listOf("clear.png"))
        assertEquals(1, sampler.calls)
    }

    @Test
    fun `the memory cache forgets the least recently used cover past its size`() {
        val sampler = CountingSampler()
        val colors = StacksCoverColors(sampler, null, mtimeOf = { 1L }, capacity = 2)
        colors.resolve(listOf("a", "b", "c"))
        colors.resolve(listOf("a"))
        assertEquals(4, sampler.calls)
    }

    @Test
    fun `the store file round trips`() {
        val dir = Files.createTempDirectory("stacks-colors").toFile()
        val file = StacksCoverColorFile(File(dir, "colors.tsv"))
        val samples = mapOf("/roms/a b.png" to StacksCoverSample(42L, 0xFF112233.toInt()), "/roms/c.png" to StacksCoverSample(7L, 0))
        file.save(samples)
        assertEquals(samples, file.load())
        dir.deleteRecursively()
    }
}
