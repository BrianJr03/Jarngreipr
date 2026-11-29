package jr.brian.jarnfe.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import jr.brian.core.model.theme.ThemeColor
import jr.brian.core.model.theme.ThemeListColors
import jr.brian.core.ui.theme.JARN_READABLE_CONTRAST
import jr.brian.core.ui.theme.JarnColors
import jr.brian.core.ui.theme.jarnContrastRatio
import jr.brian.core.ui.theme.jarnOnColor
import jr.brian.core.ui.theme.readableContentOn

private const val CONTRAST_STEPS = 10

/**
 * A theme list row's colors. [focusFill] is the filled bar behind the focused row, null for
 * Jarn's ring alone, and [focusTitle] / [focusSecondary] the text on it.
 */
internal data class LibraryListRowColors(
    val title: Color,
    val secondary: Color,
    val focusFill: Color? = null,
    val focusTitle: Color = title,
    val focusSecondary: Color = secondary,
)

/** The theme's bar, or Jarn's accent behind the focused row when the theme has none. */
internal fun LibraryListRowColors.withFocusFill(jarn: JarnColors): LibraryListRowColors =
    if (focusFill != null) this else copy(focusFill = jarn.accent, focusTitle = jarn.onAccent, focusSecondary = jarn.onAccent)

/**
 * Jarn's text, unless the theme's [ThemeListColors.surface] behind the rows would swallow it: then
 * the first of Jarn's text and the theme's own that reads there, or the theme's own moved toward
 * black or white until it does. A theme selector bar keeps the theme's text on it, deepening
 * the bar instead when the two are too close.
 */
internal fun libraryListRowColors(theme: ThemeListColors?, jarn: JarnColors): LibraryListRowColors {
    val surface = theme?.surface?.color()
    val themeText = theme?.text?.color()
    val title = surface?.let { readableOn(it, listOfNotNull(jarn.textHigh, themeText)) } ?: jarn.textHigh
    val secondary = surface?.let { readableOn(it, listOfNotNull(jarn.textMid, themeText, title)) } ?: jarn.textMid
    val fill = theme?.focusFill?.color() ?: return LibraryListRowColors(title, secondary)
    val focusTitle = theme.focusText?.color() ?: title
    val readableFill = fill.deepenedFor(focusTitle)
    return LibraryListRowColors(
        title = title,
        secondary = secondary,
        focusFill = readableFill,
        focusTitle = focusTitle,
        focusSecondary = readableOn(readableFill, listOf(focusTitle)),
    )
}

private fun ThemeColor.color() = Color(argb)

private fun Color.readsOn(background: Color) = jarnContrastRatio(this, background) >= JARN_READABLE_CONTRAST

/** The first of [preferred] readable on [surface], else the first moved step by step away from it. */
internal fun readableOn(surface: Color, preferred: List<Color>): Color {
    preferred.firstOrNull { it.readsOn(surface) }?.let { return it }
    val start = preferred.firstOrNull() ?: return readableContentOn(surface)
    val target = jarnOnColor(surface)
    return (1..CONTRAST_STEPS).asSequence()
        .map { step -> lerp(start, target, step / CONTRAST_STEPS.toFloat()) }
        .firstOrNull { it.readsOn(surface) }
        ?: readableContentOn(surface)
}

/** This bar, moved away from [text] until the text reads on it. */
private fun Color.deepenedFor(text: Color): Color {
    if (text.readsOn(this)) return this
    val away = jarnOnColor(text)
    return (1..CONTRAST_STEPS).asSequence()
        .map { step -> lerp(this, away, step / CONTRAST_STEPS.toFloat()) }
        .firstOrNull { text.readsOn(it) }
        ?: away
}
