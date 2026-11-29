package jr.brian.jarnfe.themekit

import jr.brian.core.model.theme.ThemePicture
import jr.brian.jarnfe.library.JarnLibraryGame

/**
 * The picture sources a layer may draw right now. Pictures follow the settled focus, which trails
 * the live one while scrolling, so a source tied to an item focus has already left is dropped:
 * the previous game's media never shows under the new game's text. Game media also waits until
 * [ThemeDecorFocus.media] answers for the settled game, so no stand-in shows before the right file.
 * Theme files stay, so the theme's own empty state shows meanwhile. [sourcesFor] gives a layer's
 * sources for a system id.
 */
internal fun ThemeDecorFocus.currentSources(sourcesFor: (String?) -> List<ThemePicture>): List<ThemePicture> {
    val sources = sourcesFor(settled.systemId)
    val sameSystem = live.systemId == settled.systemId
    if (!sameSystem && sourcesFor(live.systemId) != sources) return emptyList()
    val gameReady = live.game?.id == settled.game?.id && settled.game?.id.let { it == null || it == media.gameId }
    return sources.filter { source ->
        when (source) {
            is ThemePicture.GameMedia -> gameReady
            is ThemePicture.SystemArt -> sameSystem
            is ThemePicture.File -> true
        }
    }
}

/** The settled game while focus is still on it, so a video never starts or keeps playing for a game focus has left. */
internal val ThemeDecorFocus.currentGame: JarnLibraryGame?
    get() = settled.game?.takeIf { it.id == live.game?.id }
