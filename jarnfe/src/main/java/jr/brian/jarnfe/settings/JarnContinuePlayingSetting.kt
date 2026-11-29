package jr.brian.jarnfe.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnValueRow
import jr.brian.frontend.look.JarnContinuePlaying
import jr.brian.frontend.look.JarnLookStore
import jr.brian.jarnfe.R
import jr.brian.core.ui.R as CoreR

@Composable
internal fun JarnContinuePlayingSetting(store: JarnLookStore) {
    val display by store.displayState.collectAsState()
    JarnContinuePlayingRow(display.continuePlaying) {
        store.updateDisplay { it.copy(continuePlaying = it.continuePlaying.next()) }
    }
}

/** A cycles Large, Compact and Off, as other Jarn value rows do. */
@Composable
internal fun JarnContinuePlayingRow(choice: JarnContinuePlaying, onClick: () -> Unit) {
    JarnValueRow(
        label = stringResource(R.string.jarnfe_library_continue_playing),
        value = stringResource(choice.labelRes),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        supporting = stringResource(choice.hintRes),
    )
}

@get:StringRes
private val JarnContinuePlaying.labelRes: Int
    get() = when (this) {
        JarnContinuePlaying.Large -> R.string.jarnfe_continue_playing_large
        JarnContinuePlaying.Compact -> R.string.jarnfe_continue_playing_compact
        JarnContinuePlaying.Off -> CoreR.string.jarn_state_off
    }

@get:StringRes
private val JarnContinuePlaying.hintRes: Int
    get() = when (this) {
        JarnContinuePlaying.Large -> R.string.jarnfe_continue_playing_large_hint
        JarnContinuePlaying.Compact -> R.string.jarnfe_continue_playing_compact_hint
        JarnContinuePlaying.Off -> R.string.jarnfe_continue_playing_off_hint
    }

internal fun JarnContinuePlaying.next(): JarnContinuePlaying =
    JarnContinuePlaying.entries[(ordinal + 1) % JarnContinuePlaying.entries.size]
