package jr.brian.jarnfe.spotlight

import androidx.annotation.StringRes
import jr.brian.core.ui.components.JarnKey
import jr.brian.jarnfe.R
import jr.brian.jarnfe.input.JarnAction
import jr.brian.jarnfe.input.JarnBindingsBuilder
import jr.brian.jarnfe.input.JarnInputHint

/**
 * Select on a Deck item Spotlight previews: a tap opens Options as always. While Spotlight shows,
 * holding it switches between the details and the art alone. A null [label] binds nothing until
 * Spotlight shows.
 */
internal fun JarnBindingsBuilder.optionsOrSpotlightView(@StringRes label: Int?, onOptions: () -> Unit) {
    val board = SpotlightBoard
    if (!board.showing) {
        if (label != null) on(JarnAction.Context, label, onPress = onOptions)
        return
    }
    on(
        action = JarnAction.Context,
        label = label,
        onLongPress = board::toggleArtView,
        longPressLabel = spotlightHoldLabel(board.artView),
        onPress = onOptions,
    )
}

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

/** The hints Spotlight draws itself, in both views: what A does, then what holding Select does. */
internal fun spotlightHints(item: SpotlightItem, artView: Boolean): List<JarnInputHint> {
    val confirm = spotlightConfirmLabel(item) ?: return emptyList()
    return listOf(
        JarnInputHint(JarnKey.A, confirm),
        JarnInputHint(JarnKey.Select, spotlightHoldLabel(artView)),
    )
}
