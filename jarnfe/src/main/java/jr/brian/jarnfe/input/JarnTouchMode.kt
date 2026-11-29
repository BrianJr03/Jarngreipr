package jr.brian.jarnfe.input

import android.view.KeyEvent
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import kotlin.math.abs

/**
 * Whether touch is driving each window, so a focus border can step aside after a tap and come
 * back on the next controller or key press. Keyed by window, since Stage and Deck are touched
 * separately.
 */
class JarnTouchMode {
    private val touched: Map<JarnScreen, MutableState<Boolean>> =
        JarnScreen.entries.associateWith { mutableStateOf(false) }

    fun stateFor(window: JarnScreen): State<Boolean> = touched.getValue(window)

    fun onTouched(window: JarnScreen) {
        touched.getValue(window).value = true
    }

    fun onControllerInput(window: JarnScreen) {
        touched.getValue(window).value = false
    }

    companion object {
        val Shared = JarnTouchMode()
    }
}

private val KeysThatKeepTouchMode = setOf(
    KeyEvent.KEYCODE_VOLUME_UP,
    KeyEvent.KEYCODE_VOLUME_DOWN,
    KeyEvent.KEYCODE_VOLUME_MUTE,
    KeyEvent.KEYCODE_POWER,
    KeyEvent.KEYCODE_HOME,
    KeyEvent.KEYCODE_APP_SWITCH,
    KeyEvent.KEYCODE_SLEEP,
    KeyEvent.KEYCODE_WAKEUP,
    KeyEvent.KEYCODE_BRIGHTNESS_UP,
    KeyEvent.KEYCODE_BRIGHTNESS_DOWN,
)

/** Any key press ends touch mode except the hardware keys that never move focus. */
internal fun jarnKeyEndsTouchMode(keyCode: Int, action: Int): Boolean =
    action == KeyEvent.ACTION_DOWN && keyCode !in KeysThatKeepTouchMode

/** A stick past its dead zone, or the D-pad hat, ends touch mode; stick noise does not. */
internal fun JarnStickRaw.endsTouchMode(): Boolean =
    hatPressed || listOf(leftX, leftY, rightX, rightY).any { abs(it) > JARN_STICK_DEAD_ZONE }
