package jr.brian.jarnfe.deck

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalFocusManager

/**
 * The control the Deck lands on when it takes control with nothing of its own focused yet: Now's
 * Play, or a layout companion's entry. The newest registration wins and a withdrawn one falls back
 * to the one before, so a crossfade between two panels never leaves a stale target.
 */
internal object JarnDeckEntry {
    private val targets = ArrayList<FocusRequester>()

    var current by mutableStateOf<FocusRequester?>(null)
        private set

    fun register(requester: FocusRequester) {
        targets.remove(requester)
        targets += requester
        current = requester
    }

    fun withdraw(requester: FocusRequester) {
        targets.remove(requester)
        current = targets.lastOrNull()
    }
}

/** Makes [requester] the Deck's entry while this is composed (see [JarnDeckEntry]). */
@Composable
internal fun JarnDeckEntryTarget(requester: FocusRequester) {
    DisposableEffect(requester) {
        JarnDeckEntry.register(requester)
        onDispose { JarnDeckEntry.withdraw(requester) }
    }
}

/**
 * Whether a screen taking control keeps the focus it already holds: only when it still holds it
 * ([holdsFocus]) and that focus was the player's own, given while the screen had control before
 * ([hadControlFocus]). Focus the window picked up on its own at launch doesn't count.
 */
internal fun jarnEntryKeepsFocus(holdsFocus: Boolean, hadControlFocus: Boolean): Boolean = holdsFocus && hadControlFocus

/**
 * Gives a screen that just took control ([isActive]) a focused item, so its ring has somewhere to
 * land. The Deck keeps the player's last focus when it comes back to the Deck; otherwise it lands on
 * [entry] (Now's Play, or a companion's entry) when one is registered, and on the first focusable
 * item when not. [requestViewFocus] gives the window's content its Android view focus first, which
 * can drop focus on the first focusable item by itself, so whether to keep focus is decided from
 * what the screen held before. Focus counts as the player's when the screen still holds it as it
 * hands control back, after its entry had settled; moves between items inside the screen don't
 * report focus changes up here, so leaving is the one moment that is sure to be seen.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun JarnScreenEntryFocus(
    isActive: Boolean,
    entry: () -> FocusRequester?,
    requestViewFocus: () -> Unit,
    content: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var holdsFocus by remember { mutableStateOf(false) }
    var hadControlFocus by remember { mutableStateOf(false) }
    var entrySettled by remember { mutableStateOf(false) }
    val latestEntry by rememberUpdatedState(entry)
    LaunchedEffect(isActive) {
        if (!isActive) {
            if (entrySettled && holdsFocus) hadControlFocus = true
            entrySettled = false
            return@LaunchedEffect
        }
        entrySettled = false
        withFrameNanos { }
        withFrameNanos { }
        val keep = jarnEntryKeepsFocus(holdsFocus, hadControlFocus)
        requestViewFocus()
        withFrameNanos { }
        if (!keep) {
            val target = latestEntry()
            val landed = target != null && runCatching { target.requestFocus() }.getOrDefault(false)
            if (!landed) focusManager.moveFocus(FocusDirection.Enter)
            withFrameNanos { }
        }
        entrySettled = true
    }
    Box(
        Modifier.onFocusEvent { state -> holdsFocus = state.hasFocus },
    ) { content() }
}
