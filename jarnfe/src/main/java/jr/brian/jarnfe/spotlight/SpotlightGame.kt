package jr.brian.jarnfe.spotlight

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.library.JarnLibraryGame
import jr.brian.jarnfe.library.LibraryHeldArt
import jr.brian.jarnfe.library.NowTitleArt
import jr.brian.jarnfe.library.playStats
import jr.brian.jarnfe.library.rememberJarnArtCanLoad
import jr.brian.jarnfe.library.rememberNowGameArt

/**
 * The game's full-bleed art, as the Now scene shows it: its wide art, else its pin's art. With
 * [video] its muted preview plays on top, and the art stays until the first frame draws.
 */
@Composable
internal fun BoxScope.SpotlightGameBackdrop(game: JarnLibraryGame, video: Boolean) {
    val paths = rememberSpotlightGamePaths(game)
    LibraryHeldArt(paths, item = game.id)
    SpotlightGameVideo(game, video)
}

@Composable
private fun rememberSpotlightGamePaths(game: JarnLibraryGame): List<String>? {
    val source = JarnLibrary.source
    val canLoad = rememberJarnArtCanLoad()
    val loaded by produceState<Pair<String, List<String>>?>(null, source, game.id, canLoad) {
        if (canLoad) {
            source.observeWideArt(game.id).collect { wide ->
                value = game.id to listOfNotNull(wide, game.artPath).filter(String::isNotBlank).distinct()
            }
        }
    }
    return loaded?.takeIf { it.first == game.id }?.second
}

@Composable
internal fun BoxScope.SpotlightGameForeground(game: JarnLibraryGame, palette: SpotlightPalette) {
    val art = rememberNowGameArt(game)
    val text = SpotlightText(
        title = game.title,
        eyebrow = spotlightSystemName(game.systemId),
        accent = remember(palette) { spotlightAccent(palette) },
        hint = stringResource(R.string.jarnfe_hint_play),
        meta = playStats(game.metadata),
        showsTitle = false,
    )
    SpotlightForeground(text) {
        NowTitleArt(game.title, JarnTheme.type.title, art, SpotlightArtHeight)
    }
}

private fun spotlightSystemName(systemId: String): String =
    JarnLibrary.state.systems.items.firstOrNull { it.id.equals(systemId, ignoreCase = true) }?.title ?: systemId
