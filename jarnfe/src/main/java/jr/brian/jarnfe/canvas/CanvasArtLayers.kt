package jr.brian.jarnfe.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import jr.brian.core.ui.theme.JarnTheme

/** Where the newest image is in its swap. */
internal enum class CanvasArtFront { Loading, FadingIn, Shown, Failed }

/**
 * An art tile's images, bottom to top. [back] is the last image fully drawn. It stays under [front]
 * until [front] has loaded and faded in, then it is dropped, so no other art flashes before the new
 * image and a transparent image never keeps an old one showing through it.
 */
internal data class CanvasArtLayers(
    val back: String? = null,
    val front: String? = null,
    val frontState: CanvasArtFront = CanvasArtFront.Loading,
) {
    val paths: List<String> get() = listOfNotNull(back, front)

    fun showing(path: String?): CanvasArtLayers = when {
        path == front -> this
        path == null -> CanvasArtLayers()
        path == back -> CanvasArtLayers(front = path, frontState = CanvasArtFront.Shown)
        else -> CanvasArtLayers(back = drawnBelow(), front = path)
    }

    fun loaded(path: String): CanvasArtLayers =
        if (path == front && frontState == CanvasArtFront.Loading) copy(frontState = CanvasArtFront.FadingIn) else this

    fun faded(): CanvasArtLayers =
        if (frontState == CanvasArtFront.FadingIn) copy(back = null, frontState = CanvasArtFront.Shown) else this

    fun failed(path: String): CanvasArtLayers =
        if (path == front) CanvasArtLayers(front = path, frontState = CanvasArtFront.Failed) else this

    /** [progress] is the fade, 0 to 1. */
    fun alphaOf(path: String, progress: Float): Float = when {
        path == front -> when (frontState) {
            CanvasArtFront.Loading, CanvasArtFront.Failed -> 0f
            CanvasArtFront.FadingIn -> progress
            CanvasArtFront.Shown -> 1f
        }
        frontState == CanvasArtFront.FadingIn -> 1f - progress
        else -> 1f
    }

    private fun drawnBelow(): String? = when (frontState) {
        CanvasArtFront.Loading -> back
        CanvasArtFront.Failed -> null
        CanvasArtFront.FadingIn, CanvasArtFront.Shown -> front
    }
}

/** Draws one image of the art tile, reporting when it has loaded or failed. */
internal typealias CanvasArtImageSlot = @Composable BoxScope.(
    path: String,
    modifier: Modifier,
    onLoaded: () -> Unit,
    onFailed: () -> Unit,
) -> Unit

/**
 * Shows [path], keeping the image shown before it in place until [path] has loaded, then fades
 * between them, or swaps at once with reduced motion. Only [path] is left once the fade ends.
 */
@Composable
internal fun BoxScope.CanvasLayeredArt(
    path: String?,
    title: String,
    scale: ContentScale,
    imageModifier: Modifier,
    placeholder: @Composable BoxScope.(String) -> Unit,
    image: CanvasArtImageSlot = { artPath, modifier, onLoaded, onFailed ->
        CanvasArtImage(artPath, scale, modifier, onLoaded, onFailed)
    },
) {
    val state = remember { mutableStateOf(CanvasArtLayers()) }
    val layers = state.value.showing(path).also { if (it != state.value) state.value = it }
    if (layers.front == null || layers.frontState == CanvasArtFront.Failed) {
        placeholder(title)
        return
    }
    val progress = remember(layers.front) { Animatable(0f) }
    val fade = JarnTheme.motion.small
    LaunchedEffect(layers.front, layers.frontState) {
        if (layers.frontState != CanvasArtFront.FadingIn) return@LaunchedEffect
        if (fade.durationMillis > 0) progress.animateTo(1f, fade.spec()) else progress.snapTo(1f)
        state.value = state.value.faded()
    }
    layers.paths.forEach { artPath ->
        key(artPath) {
            image(
                artPath,
                imageModifier.graphicsLayer { alpha = layers.alphaOf(artPath, progress.value) },
                { state.value = state.value.loaded(artPath) },
                { state.value = state.value.failed(artPath) },
            )
        }
    }
}

@Composable
private fun BoxScope.CanvasArtImage(
    path: String,
    scale: ContentScale,
    modifier: Modifier,
    onLoaded: () -> Unit,
    onFailed: () -> Unit,
) {
    AsyncImage(
        model = rememberCanvasArtModel(path),
        contentDescription = null,
        modifier = Modifier.matchParentSize().then(modifier),
        contentScale = scale,
        onSuccess = { onLoaded() },
        onError = { onFailed() },
    )
}
