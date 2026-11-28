package jr.brian.jarnfe.wallpaper

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TidemarkLettersTest {
    private val none = TidemarkScene.KIND_NONE
    private val a = TidemarkScene.KIND_A
    private val b = TidemarkScene.KIND_B
    private val x = TidemarkScene.KIND_X
    private val y = TidemarkScene.KIND_Y

    @Test
    fun `A bottom puts Y on top, B right, A bottom and X left around each empty middle`() {
        assertDiamonds(TidemarkLayouts.LettersABottom, top = y, right = b, bottom = a, left = x)
    }

    @Test
    fun `A right puts X on top, A right, B bottom and Y left around each empty middle`() {
        assertDiamonds(TidemarkLayouts.LettersARight, top = x, right = a, bottom = b, left = y)
    }

    @Test
    fun `every letter cell belongs to exactly one diamond and the letters mix evenly`() {
        for (layout in listOf(TidemarkLayouts.LettersABottom, TidemarkLayouts.LettersARight)) {
            val counts = HashMap<Int, Int>()
            for (row in -10 until 15) {
                for (col in -10 until 15) {
                    val kind = layout.kind(col, row)
                    counts[kind] = (counts[kind] ?: 0) + 1
                    if (kind == none) continue
                    val middles = NEIGHBOURS.count { (dc, dr) -> layout.kind(col + dc, row + dr) == none }
                    assertEquals("cell $col,$row", 1, middles)
                }
            }
            assertEquals(setOf(none, a, b, x, y), counts.keys)
            assertEquals(1, counts.values.toSet().size)
        }
    }

    @Test
    fun `the letter grid carries on across the hinge and its tile repeats exactly`() {
        for (layout in listOf(TidemarkLayouts.LettersABottom, TidemarkLayouts.LettersARight)) {
            val size = layout.size
            assertEquals(layout.kind(2, 3), layout.kind(2 + size * 7, 3 - size * 11))
            val bottomFirst = tidemarkFirstRow(tidemarkOriginY(isBottomScreen = true))
            val topLast = tidemarkLastRow(0f)
            assertEquals(TidemarkScene.HINGE_GAP / TidemarkScene.CELL, (bottomFirst - topLast - 1).toFloat(), 0f)
            assertEquals(TidemarkScene.CELL * size, layout.tileSize, 0f)
        }
    }

    @Test
    fun `empty middles never lift and enough letters do on either screen`() {
        for (layout in listOf(TidemarkLayouts.LettersABottom, TidemarkLayouts.LettersARight)) {
            for (top in listOf(0f, tidemarkOriginY(isBottomScreen = true))) {
                val halfWidth = if (top == 0f) TOP_HALF_WIDTH else BOTTOM_HALF_WIDTH
                val out = FloatArray(tidemarkCrestCapacity(halfWidth, top))
                for (step in 0 until 40) {
                    val phase = tidemarkPhase(step * TidemarkScene.SWELL_PERIOD_SECONDS / 40)
                    val count = tidemarkFillCrest(layout, phase, halfWidth, top, out)
                    assertTrue(count in 1..MAX_CREST_CELLS)
                    for (i in 0 until count) {
                        val kind = out[i * TidemarkScene.CREST_STRIDE + TidemarkScene.CREST_KIND].toInt()
                        assertTrue(kind in TidemarkScene.KIND_A..TidemarkScene.KIND_Y)
                    }
                }
            }
        }
    }

    @Test
    fun `the picker lists both letter layouts by name`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val names = mapOf(
            "tidemark_letters_a_bottom" to "Face Buttons: Letters (A bottom)",
            "tidemark_letters_a_right" to "Face Buttons: Letters (A right)",
        )
        names.forEach { (id, name) ->
            val entry = JarnLiveWallpapers.fromId(id)
            assertNotNull(id, entry)
            assertEquals(name, context.getString(entry!!.nameRes))
        }
    }

    private fun assertDiamonds(layout: TidemarkLayout, top: Int, right: Int, bottom: Int, left: Int) {
        var middles = 0
        for (row in -10 until 15) {
            for (col in -10 until 15) {
                if (layout.kind(col, row) != none) continue
                middles++
                assertEquals(top, layout.kind(col, row - 1))
                assertEquals(right, layout.kind(col + 1, row))
                assertEquals(bottom, layout.kind(col, row + 1))
                assertEquals(left, layout.kind(col - 1, row))
            }
        }
        assertTrue(middles > 0)
    }

    private companion object {
        val NEIGHBOURS = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
        const val TOP_HALF_WIDTH = 960f
        const val BOTTOM_HALF_WIDTH = 620f
        const val MAX_CREST_CELLS = 260
    }
}
