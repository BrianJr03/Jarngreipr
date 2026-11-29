package jr.brian.jarnfe.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import jr.brian.core.model.theme.ThemeSystemArt
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.library.stillImageBuilder
import jr.brian.jarnfe.themekit.themeFile
import jr.brian.jarnfe.themes.JarnThemeEntry
import java.io.File

internal const val ESDE_THUMBNAIL_TAG = "esde_theme_thumbnail_"
private const val BACKGROUND_DECODE_PX = 480
private const val LOGO_DECODE_PX = 320

/** One system as an imported theme draws it: its background and its logo, from the theme's own files. */
internal data class EsdeThumbnailArt(val background: String?, val logo: String?)

/**
 * The system an imported theme's card shows: the first of [preferred] (the player's systems) the
 * theme has both a background and a logo for, then any of the theme's systems with both, then
 * whatever the theme has. Null when it has no per-system files.
 */
internal fun esdeThumbnailArt(art: Map<String, ThemeSystemArt>, themeDir: File?, preferred: List<String>): EsdeThumbnailArt? {
    val files = art.mapValues { (_, system) ->
        EsdeThumbnailArt(system.background?.let { themeFile(themeDir, it) }, system.logo?.let { themeFile(themeDir, it) })
    }.filterValues { it.background != null || it.logo != null }
    val complete = files.filterValues { it.background != null && it.logo != null }
    return preferred.firstNotNullOfOrNull { complete[it] }
        ?: complete.values.firstOrNull()
        ?: preferred.firstNotNullOfOrNull { files[it] }
        ?: files.values.firstOrNull()
}

/**
 * An imported ES-DE theme's card picture: one of its systems as the theme draws it. The layout
 * sketch stays underneath, so a theme without per-system files, or one whose files fail, still
 * shows something.
 */
@Composable
internal fun JarnEsdeThemeThumbnail(entry: JarnThemeEntry, modifier: Modifier = Modifier) {
    val systems = JarnLibrary.state.systems.items
    val art = remember(entry.theme.spec.systemArt, entry.themeDir, systems) {
        esdeThumbnailArt(entry.theme.spec.systemArt, entry.themeDir, systems.map { it.id })
    }
    val tag = if (art != null) Modifier.testTag(ESDE_THUMBNAIL_TAG + entry.id) else Modifier
    Box(modifier.fillMaxSize().clip(JarnTheme.radius.smShape).then(tag)) {
        JarnThemeSketch(entry)
        art?.background?.let { ThumbnailPicture(it, BACKGROUND_DECODE_PX, ContentScale.Crop, Modifier.fillMaxSize()) }
        art?.logo?.let { logo ->
            ThumbnailPicture(
                path = logo,
                decodePx = LOGO_DECODE_PX,
                scale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(JarnTheme.space.lg).align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun ThumbnailPicture(path: String, decodePx: Int, scale: ContentScale, modifier: Modifier) {
    val context = LocalContext.current
    val request = remember(context, path) { stillImageBuilder(context, path).size(decodePx).build() }
    AsyncImage(model = request, contentDescription = null, contentScale = scale, modifier = modifier)
}
