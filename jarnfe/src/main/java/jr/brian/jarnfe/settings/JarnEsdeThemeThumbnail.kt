package jr.brian.jarnfe.settings

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.library.JarnLibrary
import jr.brian.jarnfe.library.stillImageBuilder
import jr.brian.jarnfe.themes.JarnThemeEntry
import jr.brian.jarnfe.themes.JarnThemeOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal const val ESDE_THUMBNAIL_TAG = "esde_theme_thumbnail_"
private const val BACKGROUND_DECODE_PX = 480
private const val LOGO_DECODE_PX = 320

/**
 * Every ES-DE card's picture by theme id, all showing the same system. Files a theme uses for every
 * system alike are left out, which takes reading them, so the cards show their sketch until then.
 */
@Composable
internal fun rememberEsdeCardArts(options: List<JarnThemeOption>): State<Map<String, EsdeThumbnailArt>> {
    val entries = options.map { it.entry }
    val library = JarnLibrary.state.systems.items
    return produceState(emptyMap(), entries, library) {
        value = withContext(Dispatchers.IO) {
            val themes = entries.map { entry ->
                val art = entry.esdeThemeArt()
                art.withoutFiles(genericFiles(art.files, { File(it).length() }, { runCatching { File(it).readBytes() }.getOrNull() }))
            }
            esdeCardArts(themes, library, ::isTileFile)
        }
    }
}

private fun isTileFile(path: String): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeFile(path, bounds) }
    return isTileShape(bounds.outWidth, bounds.outHeight)
}

/**
 * An imported ES-DE theme's card picture: [art] as the theme draws it. The layout sketch shows while
 * it loads, and stays for a theme with no art or one whose files all fail.
 */
@Composable
internal fun JarnEsdeThemeThumbnail(entry: JarnThemeEntry, art: EsdeThumbnailArt?, modifier: Modifier = Modifier) {
    val tag = if (art != null) Modifier.testTag(ESDE_THUMBNAIL_TAG + entry.id) else Modifier
    var shown by remember(art) { mutableStateOf(false) }
    Box(modifier.fillMaxSize().clip(JarnTheme.radius.smShape).then(tag)) {
        if (shown) ThumbnailBackdrop(entry) else JarnThemeSketch(entry)
        art?.background?.let {
            ThumbnailPicture(it, BACKGROUND_DECODE_PX, ContentScale.Crop, Modifier.fillMaxSize()) { shown = true }
        }
        art?.logo?.let { logo ->
            ThumbnailPicture(
                path = logo,
                decodePx = LOGO_DECODE_PX,
                scale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(JarnTheme.space.lg).align(Alignment.Center),
            ) { shown = true }
        }
    }
}

@Composable
private fun ThumbnailBackdrop(entry: JarnThemeEntry) {
    Box(Modifier.fillMaxSize().background(entry.sketchColors().bg))
}

@Composable
private fun ThumbnailPicture(path: String, decodePx: Int, scale: ContentScale, modifier: Modifier, onShown: () -> Unit) {
    val context = LocalContext.current
    val request = remember(context, path) { stillImageBuilder(context, path).size(decodePx).build() }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = scale,
        modifier = modifier,
        onSuccess = { onShown() },
    )
}
