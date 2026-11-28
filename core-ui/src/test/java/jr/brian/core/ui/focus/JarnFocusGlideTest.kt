package jr.brian.core.ui.focus

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import jr.brian.core.ui.theme.JARN_KEY_REPEAT_MILLIS
import jr.brian.core.ui.theme.JarnGlideOmega
import jr.brian.core.ui.theme.JarnMotion
import jr.brian.core.ui.theme.jarnGlideOmega
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnFocusGlideTest {

    private val frame = 1f / 60f
    private val row = Rect(0f, 0f, 400f, 60f)

    private fun rowAt(index: Int) = row.translate(0f, index * 64f)

    @Test
    fun `the glide trails a held direction by a step and a quarter`() {
        assertEquals(32f, jarnGlideOmega(50, 1.25f), 0.001f)
        assertEquals(jarnGlideOmega(JARN_KEY_REPEAT_MILLIS, 1.25f), JarnGlideOmega, 0f)
    }

    @Test
    fun `a single step settles without overshooting`() {
        var axis = JarnGlideAxis(100f, 0f)
        var elapsed = 0f
        while (!axis.isSettled) {
            axis = jarnGlideStep(axis, frame, JarnGlideOmega)
            elapsed += frame
            assertTrue(axis.offset >= -JARN_TEST_TOLERANCE)
        }
        assertTrue("settled in $elapsed s", elapsed in 0.15f..0.35f)
    }

    @Test
    fun `steps of any length follow the same curve`() {
        val start = JarnGlideAxis(80f, -300f)
        val twice = jarnGlideStep(jarnGlideStep(start, frame, JarnGlideOmega), frame, JarnGlideOmega)
        val once = jarnGlideStep(start, 2 * frame, JarnGlideOmega)
        assertEquals(once.offset, twice.offset, 0.01f)
        assertEquals(once.velocity, twice.velocity, 0.1f)
    }

    @Test
    fun `a held direction moves steadily instead of in jerks`() {
        val pitch = 64f
        val repeat = JARN_KEY_REPEAT_MILLIS / 1000f
        var axis = JarnGlideAxis(0f, 0f)
        var time = 0f
        var nextRepeat = 0f
        val speeds = mutableListOf<Float>()
        val lags = mutableListOf<Float>()
        while (time < 2f) {
            if (time >= nextRepeat) {
                axis = axis.copy(offset = axis.offset + pitch)
                nextRepeat += repeat
            }
            axis = jarnGlideStep(axis, frame, JarnGlideOmega)
            time += frame
            if (time > 1f) {
                speeds += -axis.velocity
                lags += axis.offset
            }
        }
        val mean = pitch / repeat
        assertTrue(speeds.all { it in mean * 0.75f..mean * 1.25f })
        assertEquals(1.25f * pitch, lags.average().toFloat(), pitch * 0.25f)
    }

    @Test
    fun `only near steps glide`() {
        assertTrue(jarnGlideReaches(rowAt(0), rowAt(1)))
        assertTrue(jarnGlideReaches(rowAt(3), rowAt(2)))
        assertFalse(jarnGlideReaches(rowAt(0), rowAt(9)))
    }

    @Test
    fun `the ring fades at focus pace, and at once under reduced motion`() {
        val motion = JarnMotion()
        assertEquals(frame * 1000f / motion.focusIn.durationMillis, jarnGlidePresence(0f, true, frame, motion), 0.0001f)
        assertEquals(1f, jarnGlidePresence(0.95f, true, frame, motion), 0f)
        assertEquals(0f, jarnGlidePresence(0.1f, false, frame, motion), 0f)
        assertEquals(1f, jarnGlidePresence(0f, true, frame, JarnMotion(reduced = true)), 0f)
    }

    @Test
    fun `focus moving one row slides the ring from where it was`() {
        val glide = landedOn(rowAt(0))
        glide.focus(ITEM_B, rowAt(1), JarnMotion())
        assertEquals(rowAt(1), glide.target)
        assertEquals(-64f, glide.drift.top, 0.001f)
        repeat(30) { glide.advance(frame, JarnMotion()) }
        assertEquals(Rect.Zero, glide.drift)
    }

    @Test
    fun `a jump, a first focus, or reduced motion lands at once`() {
        val far = landedOn(rowAt(0))
        far.focus(ITEM_B, rowAt(12), JarnMotion())
        assertEquals(Rect.Zero, far.drift)

        val fresh = JarnFocusGlide(RectangleShape)
        fresh.focus(ITEM_A, rowAt(3), JarnMotion())
        assertEquals(Rect.Zero, fresh.drift)

        val reduced = landedOn(rowAt(0))
        reduced.focus(ITEM_B, rowAt(1), JarnMotion(reduced = true))
        assertEquals(Rect.Zero, reduced.drift)
    }

    @Test
    fun `scrolling moves the ring with its item`() {
        val glide = landedOn(rowAt(4))
        glide.place(ITEM_A, rowAt(3), JarnMotion())
        assertEquals(rowAt(3), glide.target)
        assertEquals(Rect.Zero, glide.drift)
        glide.place(ITEM_B, rowAt(9), JarnMotion())
        assertEquals(rowAt(3), glide.target)
    }

    @Test
    fun `an item focused before it is placed lands on its first position`() {
        val glide = landedOn(rowAt(0))
        glide.focus(ITEM_B, null, JarnMotion())
        glide.place(ITEM_B, rowAt(1), JarnMotion())
        assertEquals(rowAt(1), glide.target)
        assertNotEquals(Rect.Zero, glide.drift)
    }

    @Test
    fun `losing focus fades the ring where it stands`() {
        val glide = landedOn(rowAt(2))
        glide.blur(ITEM_B)
        assertTrue(glide.showing)
        glide.blur(ITEM_A)
        assertFalse(glide.showing)
        repeat(10) { glide.advance(frame, JarnMotion()) }
        assertEquals(0f, glide.presence, 0f)
        assertEquals(rowAt(2), glide.target)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Suppress("DEPRECATION")
    @Test
    fun `scrolling uses the glide, and snaps under reduced motion`() {
        val base = object : BringIntoViewSpec {}
        assertTrue(JarnBringIntoViewSpec(0f, base, JarnMotion().glide()).scrollAnimationSpec is SpringSpec)
        assertTrue(JarnBringIntoViewSpec(0f, base, JarnMotion(reduced = true).glide()).scrollAnimationSpec is SnapSpec)
        assertEquals(base.scrollAnimationSpec, JarnBringIntoViewSpec(0f, base).scrollAnimationSpec)
    }

    private fun landedOn(bounds: Rect): JarnFocusGlide = JarnFocusGlide(RectangleShape).apply {
        focus(ITEM_A, bounds, JarnMotion())
        repeat(10) { advance(frame, JarnMotion()) }
    }

    private companion object {
        const val JARN_TEST_TOLERANCE = 0.001f
        val ITEM_A = Any()
        val ITEM_B = Any()
    }
}
