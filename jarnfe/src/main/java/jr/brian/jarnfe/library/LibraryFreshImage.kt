package jr.brian.jarnfe.library

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import jr.brian.core.ui.theme.JarnTheme

/**
 * [model] for [path], starting empty and fading in once it has loaded, or at once with reduced
 * motion. Each path gets its own image, so the one shown before never lingers while this one loads.
 */
@Composable
internal fun LibraryFreshImage(
    path: String,
    model: Any?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    onLoaded: (AsyncImagePainter.State.Success) -> Unit = {},
    onFailed: () -> Unit = {},
) {
    key(path) {
        val reveal = remember { Animatable(0f) }
        var loaded by remember { mutableStateOf(false) }
        val fade = JarnTheme.motion.small
        LaunchedEffect(loaded) {
            if (!loaded) return@LaunchedEffect
            if (fade.durationMillis > 0) reveal.animateTo(1f, fade.spec()) else reveal.snapTo(1f)
        }
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = modifier.graphicsLayer { alpha = reveal.value },
            alignment = alignment,
            contentScale = contentScale,
            onSuccess = {
                loaded = true
                onLoaded(it)
            },
            onError = { onFailed() },
        )
    }
}
