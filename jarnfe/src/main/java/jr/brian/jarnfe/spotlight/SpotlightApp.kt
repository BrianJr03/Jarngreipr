package jr.brian.jarnfe.spotlight

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import jr.brian.core.ui.theme.JarnTheme
import jr.brian.jarnfe.R
import jr.brian.jarnfe.apps.JarnAppIcon
import jr.brian.jarnfe.apps.JarnDrawableIcon
import jr.brian.jarnfe.input.JarnInputHint

private val BlurSourceWidth = 208.dp
private val BlurSourceHeight = 117.dp
private val BlurRadius = 12.dp
private const val BLUR_SCALE = 4f
private val BannerWidth = 135.dp
private val PlatePadding = 6.dp
private val PlateBorder = 1.dp

/** Blurred at quarter size, then scaled up, so the blur stays cheap on a 1080p screen. */
@Composable
internal fun BoxScope.SpotlightAppBackdrop(app: SpotlightItem.App, palette: SpotlightPalette) {
    val art = rememberSpotlightAppArt(app) ?: return
    val wash = remember(art, palette) { spotlightWashFor(art.dominant, palette) }
    Box(
        Modifier
            .align(Alignment.Center)
            .size(BlurSourceWidth, BlurSourceHeight)
            .graphicsLayer {
                scaleX = BLUR_SCALE
                scaleY = BLUR_SCALE
            }
            .blur(BlurRadius),
    ) {
        SpotlightAppImage(app, art, Modifier.fillMaxSize())
    }
    Box(Modifier.matchParentSize().background(wash.wash))
}

@Composable
internal fun BoxScope.SpotlightAppForeground(
    app: SpotlightItem.App,
    palette: SpotlightPalette,
    hints: List<JarnInputHint>,
) {
    val art = rememberSpotlightAppArt(app)
    val wash = remember(art, palette) { spotlightWashFor(art?.dominant, palette) }
    val text = SpotlightText(
        title = app.label,
        eyebrow = stringResource(R.string.jarnfe_spotlight_app),
        accent = wash.accent,
        hints = hints,
    )
    SpotlightForeground(text) { SpotlightAppArtSlot(app, art, wash.platedIcon) }
}

@Composable
private fun SpotlightAppArtSlot(app: SpotlightItem.App, art: SpotlightAppArt?, plated: Boolean) {
    val banner = art?.banner
    when {
        banner != null -> JarnDrawableIcon(banner, Modifier.size(BannerWidth, SpotlightArtHeight))
        plated -> SpotlightIconPlate(app)
        else -> SpotlightIcon(app, Modifier.size(SpotlightArtHeight))
    }
}

@Composable
private fun SpotlightIconPlate(app: SpotlightItem.App) {
    val colors = JarnTheme.colors
    val shape = JarnTheme.tileShape
    Box(
        Modifier
            .size(SpotlightArtHeight)
            .background(colors.surface, shape)
            .border(PlateBorder, colors.line, shape)
            .padding(PlatePadding),
    ) {
        SpotlightIcon(app, Modifier.fillMaxSize())
    }
}

@Composable
private fun SpotlightIcon(app: SpotlightItem.App, modifier: Modifier) {
    JarnAppIcon(app.icon, app.iconPath, app.iconVersion, modifier.clip(JarnTheme.tileShape))
}

@Composable
private fun SpotlightAppImage(app: SpotlightItem.App, art: SpotlightAppArt, modifier: Modifier) {
    val banner = art.banner
    if (banner != null) JarnDrawableIcon(banner, modifier) else JarnAppIcon(app.icon, app.iconPath, app.iconVersion, modifier)
}
