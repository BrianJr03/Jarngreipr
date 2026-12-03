package jr.brian.jarnfe.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme

internal const val SPINE_HUE_MIX = 0.42f
private const val SPINE_SATURATION = 0.55f
private const val SPINE_LIGHTNESS = 0.38f
private const val BAND_SATURATION = 0.7f
private const val BAND_LIGHTNESS = 0.55f
private const val BAND_HUE_TURN = 150
private const val SPINE_RADIUS = 6f
private const val SPINE_BAND = 26f
private const val SPINE_TITLE_TOP = 34f
private const val SPINE_TITLE_BOTTOM = 30f
private const val SPINE_TITLE_SIZE = 15f
private const val SPINE_LABEL_HEIGHT = 16f
private const val SPINE_LABEL_SIZE = 8f
private const val SPINE_LABEL_INSET = 3f
private const val SPINE_LABEL_BOTTOM = 6f
private const val SPINE_LABEL_RADIUS = 4f
private const val SPINE_LABEL_ALPHA = 0.7f
private const val SPINE_EDGE_ALPHA = 0.7f
private const val SPINE_LIGHT = 0.10f
private const val SPINE_LIGHT_STOP = 0.35f
private const val SPINE_DARK = 0.28f
private const val TAB_CORNER_DP = 6f
private const val SHADE_NEAR = 0.65f
private const val SHADE_FAR = 0.15f

/** A steady hue in degrees for an item, so its spine keeps its colour from visit to visit. */
internal fun stacksSpineHue(key: String): Float = Math.floorMod(key.hashCode(), 360).toFloat()

/** The second hue a spine's top band takes, far enough round the wheel to stand apart. */
internal fun stacksBandHue(hue: Float): Float = (hue + BAND_HUE_TURN) % 360f

@Immutable
internal data class StacksSpineColors(val body: Color, val band: Color, val title: Color)

/**
 * A spine's colours. With its system's [case] the body is the real case's (see
 * [jarnCaseBodyColor]): the plastic, or the cover's sampled [tint] for a clear case or a printed
 * box, and the title is white or near-black, whichever reads on it. A game's box falls back to its
 * steady [hue] until the cover is sampled; a system's spine ([forGame] false), which has no cover,
 * falls back to its band. Without a case the body mixes the [tint] or [hue] into the theme's
 * [raised] colour as before, under the theme's [title] colour.
 */
internal fun stacksSpineColors(
    hue: Float,
    tint: Color?,
    raised: Color,
    title: Color,
    case: JarnSystemCase? = null,
    forGame: Boolean = true,
): StacksSpineColors {
    val hashed = lerp(raised, Color.hsl(hue, SPINE_SATURATION, SPINE_LIGHTNESS), SPINE_HUE_MIX)
    val band = Color.hsl(stacksBandHue(hue), BAND_SATURATION, BAND_LIGHTNESS)
    if (case == null) return StacksSpineColors(tint?.let { stacksCoverBody(it, raised, title) } ?: hashed, band, title)
    val body = jarnCaseBodyColor(case, tint, fallback = if (forGame) hashed else case.band)
    return StacksSpineColors(body, band, jarnLightOrDarkOn(body))
}

@Composable
private fun unitStyle(base: TextStyle, metrics: StacksMetrics, units: Float, minSp: Float = 0f): TextStyle {
    val size = with(LocalDensity.current) { metrics.dp(units).toSp() }.value.coerceAtLeast(minSp).sp
    return base.copy(fontSize = size, lineHeight = size)
}

@Composable
internal fun StacksSpine(
    title: String,
    label: String?,
    colors: StacksSpineColors,
    pull: () -> Float,
    metrics: StacksMetrics,
    caseBand: StacksCaseBand? = null,
    size: StacksItemSize = metrics.shape.uniformSize(),
) {
    val shape = RoundedCornerShape(metrics.dp(SPINE_RADIUS))
    val body by animateColorAsState(colors.body, JarnTheme.motion.small.spec(), label = "spineBody")
    Box(
        Modifier
            .size(metrics.dp(size.spine), metrics.dp(size.height))
            .graphicsLayer { alpha = stacksSpineAlpha(pull()) }
            .clip(shape)
            .background(body)
            .then(
                if (caseBand != null) {
                    Modifier.stacksCaseFinish(caseBand.case)
                } else {
                    Modifier
                        .background(spineSheen())
                        .border(1.dp, JarnTheme.colors.line.copy(alpha = SPINE_EDGE_ALPHA), shape)
                },
            ),
    ) {
        val titleTop = if (caseBand != null) {
            val bandDp = jarnCaseBandDp(size.height, caseBand.case.bandScale)
            StacksCaseBandStrip(caseBand, bandDp)
            bandDp.dp + metrics.dp(SPINE_TITLE_TOP - SPINE_BAND)
        } else {
            Box(Modifier.fillMaxWidth().height(metrics.dp(SPINE_BAND)).background(colors.band))
            metrics.dp(SPINE_TITLE_TOP)
        }
        StacksSpineTitle(jarnSpineTitle(title, caseBand?.case, caseBand?.forGame ?: true), metrics, titleTop, colors.title)
        label?.let { StacksSpineLabel(it, metrics) }
    }
}

private fun spineSheen(): Brush = Brush.horizontalGradient(
    0f to Color.White.copy(alpha = SPINE_LIGHT),
    SPINE_LIGHT_STOP to Color.Transparent,
    1f to Color.Black.copy(alpha = SPINE_DARK),
)

/** The title runs up the spine from its foot, cut short with an ellipsis when it is too long. */
@Composable
private fun BoxScope.StacksSpineTitle(title: String, metrics: StacksMetrics, top: Dp, color: Color) {
    Box(
        Modifier
            .matchParentSize()
            .padding(top = top, bottom = metrics.dp(SPINE_TITLE_BOTTOM)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        JarnText(
            text = title,
            style = unitStyle(JarnTheme.baseType.heading, metrics, SPINE_TITLE_SIZE, STACKS_MIN_TITLE_SP),
            color = color,
            modifier = Modifier.sideways(),
            maxLines = 1,
        )
    }
}

@Composable
private fun BoxScope.StacksSpineLabel(label: String, metrics: StacksMetrics) {
    JarnText(
        text = label,
        style = unitStyle(JarnTheme.baseType.captionStrong, metrics, SPINE_LABEL_SIZE),
        color = JarnTheme.colors.textMid,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = metrics.dp(SPINE_LABEL_INSET), end = metrics.dp(SPINE_LABEL_INSET), bottom = metrics.dp(SPINE_LABEL_BOTTOM))
            .fillMaxWidth()
            .height(metrics.dp(SPINE_LABEL_HEIGHT))
            .background(JarnTheme.colors.bg.copy(alpha = SPINE_LABEL_ALPHA), RoundedCornerShape(metrics.dp(SPINE_LABEL_RADIUS))),
        maxLines = 1,
        textAlign = TextAlign.Center,
    )
}

/** Lays text out along the spine's length, then turns it to read from the foot up. */
internal fun Modifier.sideways(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer((placeable.height - placeable.width) / 2, (placeable.width - placeable.height) / 2) {
            rotationZ = -90f
        }
    }
}

/**
 * The letter tab on the first item of each letter, lit for the focused item's letter. As its cover
 * turns out, the tab rises with it to sit just over the focus ring, in from the cover's left edge.
 */
@Composable
internal fun StacksTab(mark: StacksTabMark, pull: () -> Float, metrics: StacksMetrics, spine: Float = metrics.shape.spine) {
    val colors = JarnTheme.colors
    val corner = TAB_CORNER_DP.dp
    Box(
        Modifier
            .size(metrics.dp(spine), STACKS_TAB_HEIGHT_DP.dp)
            .graphicsLayer {
                val shown = pull()
                translationX = STACKS_FOCUS_TAB_INSET_DP.dp.toPx() * shown
                translationY = (metrics.tabRoom - STACKS_FOCUS_TAB_RISE_DP.dp).toPx() * shown
            }
            .background(if (mark.on) colors.accent else colors.raised, RoundedCornerShape(topStart = corner, topEnd = corner)),
        contentAlignment = Alignment.Center,
    ) {
        JarnText(
            text = mark.letter,
            style = JarnTheme.baseType.captionStrong,
            color = if (mark.on) colors.onAccent else colors.textMid,
            maxLines = 1,
        )
    }
}

/** Darkens a cover still turning out, so it reads as the side of a box until it faces the player. */
@Composable
internal fun BoxScope.StacksCoverShade(pull: () -> Float) {
    Box(
        Modifier
            .matchParentSize()
            .clip(JarnTheme.tileShape)
            .drawBehind {
                val shade = stacksShadeAlpha(pull())
                if (shade > 0f) {
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Black.copy(alpha = SHADE_NEAR), Color.Black.copy(alpha = SHADE_FAR))),
                        alpha = shade,
                    )
                }
            },
    )
}

/** The focused item's title and caption under the covers, lined up with its cover. */
@Composable
internal fun <T> StacksCaption(item: T, content: LibraryShelfContent<T>, metrics: StacksMetrics) {
    val colors = JarnTheme.colors
    Column(
        modifier = Modifier
            .offset(x = metrics.captionStart, y = metrics.captionTop)
            .width(captionWidth(metrics))
            .padding(end = JarnTheme.space.stageMargin),
        verticalArrangement = Arrangement.spacedBy(JarnTheme.space.xs),
    ) {
        JarnText(content.headline(item), JarnTheme.baseType.heading, colors.textHigh, maxLines = 1)
        content.caption(item)?.let { meta -> JarnText(meta, JarnTheme.baseType.label, colors.textMid, maxLines = 1) }
    }
}

private fun captionWidth(metrics: StacksMetrics): Dp = metrics.captionWidth.coerceAtLeast(0.dp)
