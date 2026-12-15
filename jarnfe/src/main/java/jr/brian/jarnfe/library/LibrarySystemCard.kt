package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeFit
import jr.brian.core.ui.focus.JarnFocusStyle
import jr.brian.core.ui.focus.jarnInteractive
import jr.brian.core.ui.library.JARN_SYSTEM_TILE_ASPECT
import jr.brian.core.ui.library.JarnGameTile
import jr.brian.core.ui.theme.JarnTheme

/**
 * A grid system tile with "Show system names" off: the same shape, size and focus as the named
 * tile, with no name and count caption, so the logo takes the whole card. A theme's [artFit]
 * fills the card with its [artKind] picture that way. [focusBorder] off leaves focus to the scale and float.
 */
@Composable
internal fun LibrarySystemCard(
    system: JarnLibrarySystem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    aspectRatio: Float = JARN_SYSTEM_TILE_ASPECT,
    artFit: ThemeFit? = null,
    artKind: SystemArtKind? = null,
    focusBorder: Boolean = rememberSystemFocusBorder(),
) {
    LibraryNamelessCard(system.title, onClick, modifier, aspectRatio, focusBorder) {
        LibrarySystemArt(system, logoAlignment = Alignment.Center, fit = artFit, artKind = artKind)
    }
}

/** [LibrarySystemCard]'s frame around any [art], read out as [description]. */
@Composable
internal fun LibraryNamelessCard(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
    aspectRatio: Float,
    focusBorder: Boolean,
    art: @Composable BoxScope.() -> Unit,
) {
    val focusStyle = if (focusBorder) JarnFocusStyle.FloatBorder else JarnFocusStyle.Float
    val source = remember { MutableInteractionSource() }
    val shape = JarnTheme.tileShape
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .semantics { contentDescription = description }
            .jarnInteractive(shape, source, focusStyle = focusStyle, onClick = onClick)
            .clip(shape)
            .background(JarnTheme.colors.raised),
        content = art,
    )
}

/**
 * A system on a shelf. A theme's bare card ([LibraryShelfSlotCard.plate] off) showing its art whole
 * keeps the art inset in its slot, clear of its neighbors, and the tile takes the art's own shape,
 * so the focus border wraps the art instead of empty space.
 */
@Composable
internal fun LibrarySystemShelfCard(
    system: JarnLibrarySystem,
    slot: LibraryShelfSlotCard,
    focusBorder: Boolean = rememberSystemFocusBorder(),
) {
    if (slot.plate || slot.artFit != ThemeFit.Fit) {
        LibraryShelfCard(slot, focusBorder) {
            LibrarySystemArt(system, logoAlignment = Alignment.Center, fit = slot.artFit, artKind = slot.artKind)
        }
        return
    }
    var artAspect by remember(system.id) { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxWidth().aspectRatio(slot.aspectRatio), contentAlignment = Alignment.Center) {
        JarnGameTile(
            title = slot.description,
            onClick = slot.onClick,
            modifier = slot.modifier.fillMaxSize(BARE_ART_FRACTION),
            aspectRatio = slot.aspectRatio,
            artAspectRatio = artAspect,
            focusBorder = focusBorder,
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = slot.artAlpha() }) {
                LibrarySystemArt(system, Alignment.Center, slot.artFit, slot.artKind) { artAspect = it }
            }
        }
    }
}

/** How much of its slot a bare card's art fills, so bare logos never touch edge to edge. */
private const val BARE_ART_FRACTION = 0.8f
