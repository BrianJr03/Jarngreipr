package jr.brian.jarnfe.input

import android.view.KeyEvent
import jr.brian.core.ui.focus.JarnFocusStyle
import jr.brian.jarnfe.canvas.CanvasFocusStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarnTouchModeTest {
    @Test
    fun `canvas items use the plain border, with no scale or float`() {
        assertEquals(JarnFocusStyle.Border, CanvasFocusStyle)
    }

    @Test
    fun `a touch hides the border until the next key press`() {
        val mode = JarnTouchMode()
        assertFalse(mode.stateFor(JarnScreen.Stage).value)
        mode.onTouched(JarnScreen.Stage)
        assertTrue(mode.stateFor(JarnScreen.Stage).value)
        mode.onControllerInput(JarnScreen.Stage)
        assertFalse(mode.stateFor(JarnScreen.Stage).value)
    }

    @Test
    fun `each screen keeps its own touch mode`() {
        val mode = JarnTouchMode()
        mode.onTouched(JarnScreen.Deck)
        assertTrue(mode.stateFor(JarnScreen.Deck).value)
        assertFalse(mode.stateFor(JarnScreen.Stage).value)
        mode.onControllerInput(JarnScreen.Stage)
        assertTrue(mode.stateFor(JarnScreen.Deck).value)
    }

    @Test
    fun `d-pad, buttons and keyboard keys end touch mode on press only`() {
        assertTrue(jarnKeyEndsTouchMode(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_DOWN))
        assertTrue(jarnKeyEndsTouchMode(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_DOWN))
        assertTrue(jarnKeyEndsTouchMode(KeyEvent.KEYCODE_TAB, KeyEvent.ACTION_DOWN))
        assertFalse(jarnKeyEndsTouchMode(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.ACTION_UP))
    }

    @Test
    fun `volume and power keys leave touch mode alone`() {
        assertFalse(jarnKeyEndsTouchMode(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN))
        assertFalse(jarnKeyEndsTouchMode(KeyEvent.KEYCODE_POWER, KeyEvent.ACTION_DOWN))
    }

    @Test
    fun `a stick past its dead zone or the hat ends touch mode, stick noise does not`() {
        assertTrue(JarnStickRaw(0.6f, 0f, 0f, 0f, 0L).endsTouchMode())
        assertTrue(JarnStickRaw(0f, 0f, 0f, -0.5f, 0L).endsTouchMode())
        assertTrue(JarnStickRaw(0f, 0f, 0f, 0f, 0L, hatPressed = true).endsTouchMode())
        assertFalse(JarnStickRaw(0.05f, -0.1f, 0.02f, 0f, 0L).endsTouchMode())
    }
}
