package jr.brian.jarnfe.spotlight

import androidx.annotation.StringRes
import jr.brian.core.ui.components.JarnKey
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnBindingsBuilder
import jr.brian.jarnfe.input.JarnInputHint

/**
 * Select on a Deck item Spotlight previews: a tap opens Options as always. While Spotlight shows a
 * game, holding it switches between the details and the art alone; over an app a hold does
 * nothing. A null [label] binds nothing until Spotlight shows.
 */
internal fun JarnBindingsBuilder.optionsOrSpotlightView(@StringRes label: Int?, onOptions: () -> Unit) {
    val board = SpotlightBoard
    if (!board.showing) {
        if (label != null) on(JarnAction.Context, label, onPress = onOptions)
        return
    }
    val game = board.showingGame
    on(
        action = JarnAction.Context,
        label = label,
        onLongPress = if (game) board::toggleArtView else IgnoreHold,
        longPressLabel = if (game) spotlightHoldLabel(board.artView) else null,
        onPress = onOptions,
    )
}

private val IgnoreHold: () -> Unit = {}

@StringRes
internal fun spotlightHoldLabel(artView: Boolean): Int =
    if (artView) R.string.jarnfe_spotlight_hint_hold_show_details else R.string.jarnfe_spotlight_hint_hold_hide_details

/** What A does on [item], or null when there is nothing to preview. */
@StringRes
internal fun spotlightConfirmLabel(item: SpotlightItem): Int? = when (item) {
    is SpotlightItem.App -> R.string.jarnfe_hint_open
    is SpotlightItem.Game -> R.string.jarnfe_hint_play
    SpotlightItem.None -> null
}

/** What the art view's bottom band shows: the game's name, then its hints. */
internal data class SpotlightArtBand(val title: String, val hints: List<JarnInputHint>)

/** Only games have an art view, so anything else has no band. */
internal fun spotlightArtBand(item: SpotlightItem): SpotlightArtBand? =
    (item as? SpotlightItem.Game)?.let { SpotlightArtBand(it.title, spotlightHints(it, artView = true)) }

/** The hints Spotlight draws itself: what A does, then, for a game, what holding Select does. */
internal fun spotlightHints(item: SpotlightItem, artView: Boolean): List<JarnInputHint> {
    val confirm = JarnInputHint(JarnKey.A, spotlightConfirmLabel(item) ?: return emptyList())
    if (item !is SpotlightItem.Game) return listOf(confirm)
    return listOf(confirm, JarnInputHint(JarnKey.Select, spotlightHoldLabel(artView)))
}
