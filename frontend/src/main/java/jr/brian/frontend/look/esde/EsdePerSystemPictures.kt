package jr.brian.frontend.look.esde

import jr.brian.core.model.theme.JarnThemeSpec
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeVisibleWhen
import jr.brian.core.model.theme.ViewSpec

/** Every per-system picture file [ThemeLayer.Picture.perSystem] names, in wide and narrow layouts. */
internal fun JarnThemeSpec.perSystemPicturePaths(): Set<String> = pictureLayers().flatMapTo(LinkedHashSet()) { it.perSystem.values }

private fun JarnThemeSpec.pictureLayers(): List<ThemeLayer.Picture> = listOfNotNull(views.systems, views.games)
    .flatMap { it.layers + it.narrow?.layers.orEmpty() }
    .filterIsInstance<ThemeLayer.Picture>()

/**
 * [ThemeLayer.Picture.perSystem] pointing at the copies in [copies] (theme path to copied path).
 * A system whose file wasn't copied falls back to the layer's own sources. A layer drawn only from
 * its per-system files shows only on the systems that kept one.
 */
internal fun JarnThemeSpec.withPerSystemCopies(copies: Map<String, String>): JarnThemeSpec {
    fun ThemeLayer.copied(): ThemeLayer {
        if (this !is ThemeLayer.Picture || perSystem.isEmpty()) return this
        val own = perSystem.values.toSet()
        val kept = perSystem.mapNotNull { (system, path) -> copies[path]?.let { system to it } }.toMap()
        val chain = (listOf(source) + fallbacks).mapNotNull { picture ->
            if (picture is ThemePicture.File && picture.path in own) copies[picture.path]?.let(ThemePicture::File) else picture
        }
        val standIn = chain.isEmpty()
        val sources = chain.ifEmpty { kept.values.take(1).map(ThemePicture::File) }
        if (sources.isEmpty()) return copy(perSystem = emptyMap())
        val shownOn = if (standIn) (visibleWhen ?: ThemeVisibleWhen()).copy(systems = kept.keys.sorted()) else visibleWhen
        return copy(source = sources.first(), fallbacks = sources.drop(1), perSystem = kept, visibleWhen = shownOn)
    }
    fun ViewSpec.copied() = copy(
        layers = layers.map { it.copied() },
        narrow = narrow?.let { patch -> patch.copy(layers = patch.layers.map { it.copied() }) },
    )
    return copy(views = views.copy(systems = views.systems?.copied(), games = views.games?.copied()))
}
