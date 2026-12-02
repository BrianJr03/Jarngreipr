package jr.brian.jarnfe.spotlight

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import jr.brian.frontend.look.JarnSpotlightPreview
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.NowGameVideo
import jr.brian.jarnfe.library.rememberJarnGameVideos
import jr.brian.jarnfe.library.rememberNowGameArt
import jr.brian.jarnfe.library.rememberNowVideoCanPlay

/**
 * Only one screen plays a game preview at a time. While Spotlight shows it owns the preview, so
 * the Deck's Now scene and theme video layers stay on their art; once it hides they take it back.
 */
internal fun jarnScreensOwnPreview(spotlightShowing: Boolean): Boolean = !spotlightShowing

/**
 * Whether Spotlight's game backdrop plays its muted preview. [settling] is true while the Deck's
 * focus has moved on but Spotlight has not followed yet, so scrolling never starts a player.
 */
internal data class SpotlightVideoGate(
    val preview: JarnSpotlightPreview,
    val showing: Boolean,
    val settling: Boolean,
    val batterySaverOn: Boolean,
    val gameInFront: Boolean,
)

internal fun SpotlightVideoGate.plays(): Boolean =
    preview == JarnSpotlightPreview.Video &&
        showing &&
        !settling &&
        !batterySaverOn &&
        !gameInFront

/** True while [raw] focus points at an item Spotlight has not settled on. Empty space only fades. */
internal fun spotlightSettling(raw: SpotlightItem, settled: SpotlightItem): Boolean =
    raw != SpotlightItem.None && raw != settled

/** The game's preview over its art, always muted and filling the screen. [plays] false releases it. */
@Composable
internal fun BoxScope.SpotlightGameVideo(game: JarnLibraryGame, plays: Boolean) {
    val videos = rememberJarnGameVideos() ?: return
    val canPlay = rememberNowVideoCanPlay() && plays
    val path = if (canPlay) rememberNowGameArt(game).videoPath else null
    NowGameVideo(game.id, path, canPlay, videos, muted = true, crop = true, reportsVisibility = false)
}
