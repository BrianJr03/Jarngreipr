package jr.brian.jarnfe.spotlight

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import jr.brian.jarnfe.session.DeckTab

/** The Deck tab that wrote a focus. Spotlight only trusts the tab the Deck is showing. */
enum class DeckFocusSource(val tab: DeckTab) { Canvas(DeckTab.Canvas), Apps(DeckTab.Apps) }

data class DeckFocus(val source: DeckFocusSource, val item: SpotlightItem)

/**
 * What the Deck has focused, written by a Deck tab and read by Stage. Shared by both windows, like
 * [jr.brian.jarnfe.canvas.JarnCanvas]. Main thread only.
 */
object DeckFocusBoard {
    var focus by mutableStateOf<DeckFocus?>(null)
        private set

    fun publish(source: DeckFocusSource, item: SpotlightItem) {
        val next = DeckFocus(source, item)
        if (focus != next) focus = next
    }

    /** Only clears [source]'s own focus, so a tab arriving first keeps its. */
    fun clear(source: DeckFocusSource) {
        if (focus?.source == source) focus = null
    }
}

/** Publishes [item] for [source] while this is composed. A Deck tab calls it with its focused item. */
@Composable
fun PublishDeckFocus(source: DeckFocusSource, item: SpotlightItem) {
    SideEffect { DeckFocusBoard.publish(source, item) }
    DisposableEffect(source) { onDispose { DeckFocusBoard.clear(source) } }
}

/**
 * Stage's side: whether Spotlight is up, the prompts that keep it down, and whether it shows only
 * the art. [artView] mirrors the saved choice so the Deck's hold hint can read it.
 */
object SpotlightBoard {
    var showing by mutableStateOf(false)
        internal set

    /** Whether the shown item is a game. Apps have no art view, so the hold leaves them alone. */
    var showingGame by mutableStateOf(false)
        internal set

    var artView by mutableStateOf(false)
        internal set

    /** Saves the view. Set by Spotlight while it is composed. */
    internal var saveArtView: ((Boolean) -> Unit)? = null

    /** Only while Spotlight shows a game, so a hold never changes a view nobody can see. */
    internal fun toggleArtView() {
        if (!showing || !showingGame) return
        artView = !artView
        saveArtView?.invoke(artView)
    }

    private val covers = mutableStateListOf<Any>()

    val covered: Boolean get() = covers.isNotEmpty()

    internal fun cover(token: Any) {
        covers += token
    }

    internal fun uncover(token: Any) {
        covers -= token
    }
}

/** Keeps Spotlight down while composed, for a prompt that needs the player's attention. */
@Composable
internal fun HoldSpotlightCover() {
    val token = remember { Any() }
    DisposableEffect(token) {
        SpotlightBoard.cover(token)
        onDispose { SpotlightBoard.uncover(token) }
    }
}
