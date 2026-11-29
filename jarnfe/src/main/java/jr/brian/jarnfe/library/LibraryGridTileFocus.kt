package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.themekit.LocalThemeArtFocus
import jr.brian.jarnfe.themekit.LocalThemeArtLook
import jr.brian.jarnfe.themekit.ThemeArtLook
import jr.brian.jarnfe.themekit.hasLevels
import jr.brian.jarnfe.themekit.themeLevels
import jr.brian.jarnfe.themekit.tintOnly

/** How far past its edges a dimmed tile's layer reaches, so a fading focus border isn't cut. */
private const val TILE_LAYER_OVERFLOW = 0.25f

/**
 * One grid tile's focus look, easing with the shelf's motion while [selected] changes. A theme's
 * grid that greys or dims its other tiles does that to the whole tile; otherwise, with
 * [dimNeighbors], the other tiles dim as a shelf's neighbors do. Either way the theme's tint follows
 * the same focus. [content] gets the modifier that draws the tile that way.
 */
@Composable
internal fun LibraryGridTileFocus(selected: Boolean, dimNeighbors: Boolean, content: @Composable (Modifier) -> Unit) {
    val look = LocalThemeArtLook.current
    if (!dimNeighbors && look == null) {
        content(Modifier)
        return
    }
    val focus = rememberGridTileFocus(selected)
    val artFocus = remember(focus) { { focus.value } }
    val tile = gridTileModifier(look, dimNeighbors) { focus.value }
    CompositionLocalProvider(LocalThemeArtFocus provides artFocus, LocalThemeArtLook provides look?.tintOnly()) {
        content(tile)
    }
}

@Composable
private fun rememberGridTileFocus(selected: Boolean): Animatable<Float, *> {
    val target = if (selected) 1f else 0f
    val focus = remember { Animatable(target) }
    val motion by rememberUpdatedState(JarnTheme.motion)
    LaunchedEffect(target) {
        if (motion.reduced) focus.snapTo(target) else focus.animateTo(target, motion.glide(SHELF_SETTLED_FRACTION))
    }
    return focus
}

private fun gridTileModifier(look: ThemeArtLook?, dimNeighbors: Boolean, focus: () -> Float): Modifier = when {
    look?.hasLevels == true -> Modifier.themeLevels(TILE_LAYER_OVERFLOW) { look.levelsAt(focus()) }
    dimNeighbors -> Modifier.graphicsLayer { alpha = gridTileAlpha(focus()) }
    else -> Modifier
}

/** A grid tile's alpha at [focus], 0 to 1: a shelf neighbor's dim around the focused tile's full art. */
internal fun gridTileAlpha(focus: Float): Float =
    SHELF_NEIGHBOR_ALPHA + (1f - SHELF_NEIGHBOR_ALPHA) * focus.coerceIn(0f, 1f)
