package jr.brian.jarnfe.settings

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import jr.brian.jarnfe.R
import jr.brian.jarnfe.themes.EsdeThemeFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JarnEsdeThemeFitTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun EsdeThemeFit.text(): String {
        val level = requireNotNull(level)
        return context.resources.getQuantityString(level.text, cameOver, cameOver, total)
    }

    @Test
    fun `the cutoffs sit at 85 and 60 percent`() {
        assertEquals(EsdeFitLevel.Good, EsdeThemeFit(100, 100).level)
        assertEquals(EsdeFitLevel.Good, EsdeThemeFit(85, 100).level)
        assertEquals(EsdeFitLevel.Partial, EsdeThemeFit(84, 100).level)
        assertEquals(EsdeFitLevel.Partial, EsdeThemeFit(60, 100).level)
        assertEquals(EsdeFitLevel.Poor, EsdeThemeFit(59, 100).level)
        assertEquals(EsdeFitLevel.Poor, EsdeThemeFit(0, 100).level)
    }

    @Test
    fun `the share is exact, so just under a cutoff stays below it`() {
        assertEquals(EsdeFitLevel.Partial, EsdeThemeFit(33, 39).level)
        assertEquals(EsdeFitLevel.Poor, EsdeThemeFit(13, 22).level)
        assertEquals(EsdeFitLevel.Partial, EsdeThemeFit(26, 37).level)
    }

    @Test
    fun `a theme with no parts to count shows no fit`() {
        assertNull(EsdeThemeFit(0, 0).level)
    }

    @Test
    fun `the row says how many came over and how much needs a fix`() {
        assertEquals("37 of 37 came over", EsdeThemeFit(37, 37).text())
        assertEquals("26 of 37 came over, some need a fix", EsdeThemeFit(26, 37).text())
        assertEquals("13 of 22 came over, many need a fix", EsdeThemeFit(13, 22).text())
        assertEquals("1 of 1 came over", EsdeThemeFit(1, 1).text())
    }

    @Test
    fun `each level has its own word by the icon`() {
        assertEquals(listOf("Good fit", "Partial", "Rough"), EsdeFitLevel.entries.map { context.getString(it.word) })
    }

    @Test
    fun `the icon is never the only signal`() {
        val levels = EsdeFitLevel.entries
        assertEquals(levels.size, levels.map { it.text }.toSet().size)
        assertEquals(levels.size, levels.map { context.getString(it.word) }.toSet().size)
        assertEquals(levels.size, levels.map { context.getString(it.description) }.toSet().size)
        assertNotEquals(EsdeFitLevel.Good.icon, EsdeFitLevel.Partial.icon)
        assertEquals(R.drawable.ic_jarn_info, EsdeFitLevel.Poor.icon)
        levels.forEach { level ->
            val text = context.resources.getQuantityString(level.text, 2, 2, 3)
            assertTrue(text, text.isNotBlank() && '—' !in text)
        }
    }
}
