package jr.brian.jarnfe.spotlight

import jr.brian.jarnfe.input.JarnScreen
import jr.brian.jarnfe.session.JarnSessionState
import jr.brian.jarnfe.session.StageRoute
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

/** Focus has to rest this long before Spotlight follows it, so D-pad scrolling never flashes. */
internal const val SPOTLIGHT_SETTLE_MS = 120L

/** Empty space keeps the last item this long before Spotlight fades back to Stage. */
internal const val SPOTLIGHT_EMPTY_HOLD_MS = 1_500L

/** Routes whose Stage content always wins over Spotlight. */
private val SpotlightBlockingRoutes = setOf(StageRoute.Settings, StageRoute.Search, StageRoute.ThemeEditor)

/**
 * Everything that decides whether Spotlight may cover Stage. [jarnInFront] is false while another
 * app holds input, [gameInFront] while a game covers a Jarn window, [arranging] while the Canvas
 * arrange card is up, and [covered] while a tour or prompt needs the player.
 */
internal data class SpotlightGate(
    val enabled: Boolean,
    val state: JarnSessionState,
    val source: DeckFocusSource?,
    val jarnInFront: Boolean = state.osFocusedScreen != null,
    val gameInFront: Boolean = false,
    val arranging: Boolean = false,
    val covered: Boolean = false,
)

internal fun SpotlightGate.shows(): Boolean =
    enabled &&
        state.deckDisplayAvailable &&
        state.activeScreen == JarnScreen.Deck &&
        source != null &&
        source.tab == state.deckTab &&
        state.stageRoute !in SpotlightBlockingRoutes &&
        jarnInFront &&
        !gameInFront &&
        !arranging &&
        !covered

/**
 * The item Spotlight shows for each raw focus: a new item once it rests for [settleMs], and
 * [SpotlightItem.None] only after [emptyHoldMs] of nothing, so the last item lingers.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<SpotlightItem>.settledSpotlight(
    settleMs: Long = SPOTLIGHT_SETTLE_MS,
    emptyHoldMs: Long = SPOTLIGHT_EMPTY_HOLD_MS,
): Flow<SpotlightItem> = distinctUntilChanged()
    .transformLatest { item ->
        delay(if (item == SpotlightItem.None) emptyHoldMs else settleMs)
        emit(item)
    }
    .distinctUntilChanged()
