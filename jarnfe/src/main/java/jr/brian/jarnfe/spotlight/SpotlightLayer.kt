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
import androidx.compose.runtime.derivedStateOf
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
import jr.brian.jarnfe.wallpaper.JarnWallpaperGate

/**
 * The top screen previewing the item focused on the bottom one, while the Deck has input. It sits
 * over Stage's content and never changes Stage's section or focus.
 */
@Composable
internal fun SpotlightLayer(state: JarnSessionState) {
    val display = rememberJarnDisplay()
    val gate = SpotlightGate(
        enabled = display.spotlightVisible,
        state = state,
        source = DeckFocusBoard.focus?.source,
        gameInFront = JarnNowPlaying.session.isGameInFront,
        arranging = CanvasStageBoard.status != null,
        covered = SpotlightBoard.covered || JarnCanvasTour.controller?.state != null,
    )
    val focus = rememberSpotlightFocus()
    val settled = focus.settled
    val visible = gate.shows() && settled != SpotlightItem.None
    val video = SpotlightVideoGate(
        preview = display.spotlightPreview,
        showing = visible,
        settling = spotlightSettling(focus.raw, settled),
        batterySaverOn = JarnWallpaperGate.batterySaverOn,
        gameInFront = gate.gameInFront,
    ).plays()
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
        lastShown[0]?.let { SpotlightScene(it, video) }
    }
}

/** The Deck's focus as it is now ([raw]) and as Spotlight follows it once it rests ([settled]). */
private data class SpotlightFocus(val raw: SpotlightItem, val settled: SpotlightItem)

@Composable
private fun rememberSpotlightFocus(): SpotlightFocus {
    val context = LocalContext.current
    val apps = remember(context) { context.jarnAppsDataOrNull() }
    val raw = remember(apps) {
        derivedStateOf {
            val item = DeckFocusBoard.focus?.item ?: SpotlightItem.None
            item.withoutHidden { apps?.appOptions(it)?.hidden == true }
        }
    }
    val settled = remember(raw) { snapshotFlow { raw.value }.settledSpotlight() }
    return SpotlightFocus(raw.value, settled.collectAsState(SpotlightItem.None).value)
}

@Composable
private fun SpotlightScene(item: SpotlightItem, video: Boolean) {
    val palette = rememberSpotlightPalette()
    val motion = JarnTheme.motion
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(item, Modifier.fillMaxSize(), motion.art.spec(), label = "spotlightBackdrop") { shown ->
            Box(Modifier.fillMaxSize()) { SpotlightBackdrop(shown, palette, video = video && shown == item) }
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
private fun BoxScope.SpotlightBackdrop(item: SpotlightItem, palette: SpotlightPalette, video: Boolean) {
    when (item) {
        is SpotlightItem.App -> SpotlightAppBackdrop(item, palette)
        is SpotlightItem.Game -> rememberSpotlightGame(item)?.let { SpotlightGameBackdrop(it, video) }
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
