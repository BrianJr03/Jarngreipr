package jr.brian.jarnfe.spotlight

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.apps.jarnAppsDataOrNull
import jr.brian.jarnfe.canvas.CanvasStageBoard
import jr.brian.jarnfe.canvas.tour.JarnCanvasTour
import jr.brian.jarnfe.deck.JarnNowPlaying
import jr.brian.jarnfe.deck.isGameInFront
import jr.brian.jarnfe.look.rememberJarnDisplay
import jr.brian.jarnfe.session.JarnSessionState

/**
 * The top screen previewing the item focused on the bottom one, while the Deck has input. It sits
 * over Stage's content and never changes Stage's section or focus.
 */
@Composable
internal fun SpotlightLayer(state: JarnSessionState) {
    val gate = SpotlightGate(
        enabled = rememberJarnDisplay().spotlightVisible,
        state = state,
        source = DeckFocusBoard.focus?.source,
        gameInFront = JarnNowPlaying.session.isGameInFront,
        arranging = CanvasStageBoard.status != null,
        covered = SpotlightBoard.covered || JarnCanvasTour.controller?.state != null,
    )
    val settled = rememberSettledSpotlightItem()
    val visible = gate.shows() && settled != SpotlightItem.None
    SideEffect { SpotlightBoard.showing = visible }
    DisposableEffect(Unit) { onDispose { SpotlightBoard.showing = false } }
    val lastShown = remember { arrayOfNulls<SpotlightItem>(1) }
    if (settled != SpotlightItem.None) lastShown[0] = settled
    val motion = JarnTheme.motion
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.panel.spec()),
        exit = fadeOut(motion.markLeave.spec()),
    ) {
        lastShown[0]?.let { SpotlightScene(it) }
    }
}

@Composable
private fun rememberSettledSpotlightItem(): SpotlightItem {
    val context = LocalContext.current
    val apps = remember(context) { context.jarnAppsDataOrNull() }
    val settled = remember(apps) {
        snapshotFlow {
            val item = DeckFocusBoard.focus?.item ?: SpotlightItem.None
            item.withoutHidden { apps?.appOptions(it)?.hidden == true }
        }.settledSpotlight()
    }
    return settled.collectAsState(SpotlightItem.None).value
}

@Composable
private fun SpotlightScene(item: SpotlightItem) {
    val palette = rememberSpotlightPalette()
    val motion = JarnTheme.motion
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(item, Modifier.fillMaxSize(), motion.art.spec(), label = "spotlightBackdrop") { shown ->
            Box(Modifier.fillMaxSize()) { SpotlightBackdrop(shown, palette) }
        }
        SpotlightShade()
        Crossfade(item, Modifier.fillMaxSize(), motion.spotlight.spec(), label = "spotlightForeground") { shown ->
            Box(Modifier.fillMaxSize()) { SpotlightItemForeground(shown, palette) }
        }
    }
}

@Composable
private fun rememberSpotlightPalette(): SpotlightPalette {
    val colors = JarnTheme.colors
    return remember(colors) { SpotlightPalette(colors.focus, colors.textHigh, colors.raised, colors.artScrim) }
}

@Composable
private fun BoxScope.SpotlightBackdrop(item: SpotlightItem, palette: SpotlightPalette) {
    when (item) {
        is SpotlightItem.App -> SpotlightAppBackdrop(item, palette)
        is SpotlightItem.Game -> rememberSpotlightGame(item)?.let { SpotlightGameBackdrop(it) }
        SpotlightItem.None -> Unit
    }
}

@Composable
private fun BoxScope.SpotlightItemForeground(
    item: SpotlightItem,
    palette: SpotlightPalette,
) {
    when (item) {
        is SpotlightItem.App -> SpotlightAppForeground(item, palette)
        is SpotlightItem.Game -> rememberSpotlightGame(item)?.let { SpotlightGameForeground(it, palette) }
        SpotlightItem.None -> Unit
    }
}
