package jr.brian.core.model.theme

import kotlinx.serialization.Serializable

/**
 * A color a picture is multiplied by, channel by channel and alpha too, the way ES-DE colors its
 * images: white leaves a pixel as it is, black darkens it, a see-through tint fades it. With [end]
 * the tint runs from [color] to [end] along [axis], left to right or top to bottom. [systems] holds
 * other colors for some systems, by the ids [ThemeVisibleWhen.systems] uses; any other system
 * takes [color] and [end].
 */
@Serializable
data class ThemeTint(
    val color: ThemeColor,
    val end: ThemeColor? = null,
    val axis: ThemeAxis = ThemeAxis.Horizontal,
    val systems: Map<String, ThemeTintColors> = emptyMap(),
) {
    /** The tint for [systemId], or the shared one when that system has none of its own. */
    fun forSystem(systemId: String?): ThemeTintColors =
        systemId?.let(systems::get) ?: ThemeTintColors(color, end)
}

/** One system's start and end tint colors. */
@Serializable
data class ThemeTintColors(
    val color: ThemeColor,
    val end: ThemeColor? = null,
)

/**
 * Colors a theme's text list states for itself. [surface] is what the theme puts behind the rows,
 * so the list can pick text that reads on it; [text] is the theme's own row text, [focusFill] the
 * filled bar behind the focused row and [focusText] the text on that bar. Any of them may be missing.
 */
@Serializable
data class ThemeListColors(
    val surface: ThemeColor? = null,
    val text: ThemeColor? = null,
    val focusFill: ThemeColor? = null,
    val focusText: ThemeColor? = null,
)
