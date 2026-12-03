package jr.brian.jarnfe.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import jr.brian.jarnfe.look.rememberJarnDisplay
import kotlinx.coroutines.flow.filterNotNull

/** The Card File's id among layout companions. */
internal const val CARD_FILE_COMPANION_ID = "card-file"

/** What the Drawer shows of the drum on the Stage: its [letters], the card it settles on ([index]) and how many there are. */
@Immutable
internal data class CardFileDrawerView(val letters: CardFileLetters, val index: Int, val count: Int) {
    val letter: String get() = letters.groups.getOrElse(index) { CardFileRailLetters.first() }
}

/** A letter the Drawer asks the drum to spin to; [id] tells two asks for one letter apart. */
@Immutable
internal data class CardFileLetterRequest(val letter: String, val id: Long)

/**
 * The drum on the Stage and the Drawer on the Deck are in separate windows of one process, so they
 * meet here rather than through composition: the drum publishes its [view] and the Drawer asks it
 * to jump with [jumpTo].
 */
internal object CardFileDrawerLink {
    var view by mutableStateOf<CardFileDrawerView?>(null)
        private set

    var request by mutableStateOf<CardFileLetterRequest?>(null)
        private set

    private var nextId = 0L

    fun publish(next: CardFileDrawerView?) {
        view = next
    }

    fun jumpTo(letter: String) {
        request = CardFileLetterRequest(letter, ++nextId)
    }
}

/**
 * Offers the Drawer to the Deck while this drum shows, keeps [CardFileDrawerLink] up to date with
 * the card the drum settles on ([settled]) and spins to the letters the Drawer asks for with
 * [onJump]. Returns whether the Drawer is showing, so the drum can hide its own rail.
 */
@Composable
internal fun CardFileDrawerHost(letters: CardFileLetters, count: Int, settled: () -> Int, onJump: (Int) -> Unit): Boolean {
    val companion = remember { JarnLayoutCompanion(CARD_FILE_COMPANION_ID) { selection -> LibraryCardFileDrawer(selection) } }
    OfferLayoutCompanion(companion)
    val latestSettled by rememberUpdatedState(settled)
    val latestJump by rememberUpdatedState(onJump)
    LaunchedEffect(letters, count) {
        snapshotFlow { CardFileDrawerView(letters, latestSettled(), count) }.collect(CardFileDrawerLink::publish)
    }
    DisposableEffect(Unit) { onDispose { CardFileDrawerLink.publish(null) } }
    val handled = remember { longArrayOf(CardFileDrawerLink.request?.id ?: 0L) }
    LaunchedEffect(letters) {
        snapshotFlow { CardFileDrawerLink.request }.filterNotNull().collect { ask ->
            if (ask.id <= handled[0]) return@collect
            handled[0] = ask.id
            cardFileLetterStart(letters, ask.letter)?.let { latestJump(it) }
        }
    }
    return jarnShownCompanion(rememberJarnDisplay().layoutCompanion, JarnCompanionSlot.current) === companion
}
