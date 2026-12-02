package jr.brian.jarnfe.themekit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import jr.brian.core.model.theme.SystemArtKind
import jr.brian.core.model.theme.ThemeLayer
import jr.brian.core.model.theme.ThemePicture
import jr.brian.core.model.theme.ThemeRect
import jr.brian.jarnfe.apps.JarnAppIcon
import jr.brian.jarnfe.dock.JarnDockApp
import java.io.File

internal const val THEME_APP_ICON_TAG = "theme_app_icon_"

private const val HALF = 0.5f

/** The system art kinds an app's own icon stands in for, as the glyph next to its name. */
private val AppIconKinds = setOf(SystemArtKind.Logo, SystemArtKind.Art)

internal val FocusedItem.app: JarnDockApp? get() = (this as? FocusedItem.App)?.app

/** True when a focused app should draw its icon where [sources] would show a system's logo or art. */
internal fun appIconStandsIn(sources: List<ThemePicture>, focus: FocusedItem): Boolean =
    focus is FocusedItem.App && sources.any { it is ThemePicture.SystemArt && it.kind in AppIconKinds }

internal fun appHasSystemArt(kind: SystemArtKind, focus: FocusedItem): Boolean =
    focus is FocusedItem.App && kind in AppIconKinds

/**
 * Panels a focused app leaves empty: no layer whose centre sits on the panel has anything to show,
 * as a players and plays plate has nothing for an app. Games and systems keep every panel.
 */
internal fun emptyThemePanels(
    layers: List<ThemeLayer>,
    focus: FocusedItem,
    media: ThemeFocusMedia,
    themeDir: File?,
): Set<String> {
    if (focus !is FocusedItem.App) return emptySet()
    val shown = layers.filter { it !is ThemeLayer.Panel && themeLayerHasContent(it, focus, media, themeDir) }
    return layers.filterIsInstance<ThemeLayer.Panel>()
        .filter { panel -> shown.none { panel.rect.holds(it.rect.centre()) } }
        .mapTo(HashSet()) { it.id }
}

private fun themeLayerHasContent(layer: ThemeLayer, focus: FocusedItem, media: ThemeFocusMedia, themeDir: File?): Boolean {
    if (!themeLayerVisible(layer.visibleWhen, focus, media)) return false
    return when (layer) {
        is ThemeLayer.Text -> resolveThemeText(layer.content, focus) != null
        is ThemeLayer.Date -> resolveThemeDate(layer.field, focus) != null
        is ThemeLayer.Rating -> resolveThemeRating(focus) != null
        is ThemeLayer.Picture -> {
            val sources = layer.sourcesFor(focus.systemId)
            appIconStandsIn(sources, focus) || resolveThemePictures(sources, focus, media, themeDir).isNotEmpty()
        }
        is ThemeLayer.Panel, is ThemeLayer.Video -> false
    }
}

private fun ThemeRect.left(): Float = x - originX * width

private fun ThemeRect.top(): Float = y - originY * height

private fun ThemeRect.centre(): Pair<Float, Float> = (left() + width * HALF) to (top() + height * HALF)

private fun ThemeRect.holds(point: Pair<Float, Float>): Boolean =
    point.first in left()..(left() + width) && point.second in top()..(top() + height)

/** A focused app's icon, fitted inside a picture layer's bounds. */
@Composable
internal fun ThemeAppIconPicture(layerId: String, app: JarnDockApp) {
    Box(Modifier.fillMaxSize().testTag(THEME_APP_ICON_TAG + layerId), contentAlignment = Alignment.Center) {
        JarnAppIcon(app.icon, app.iconPath, app.iconVersion, Modifier.fillMaxSize())
    }
}
